// Shared depth-of-field gather.
//
// Circle of confusion in DIOPTRIC space (|1/here - 1/focus|) so it does not depend on
// the absolute metre scale of the depth mapping — only the ratio matters, and the
// magnitude is carried by BlurStrength / MaxRadiusFrac (tuned to feel). Exponential
// falloff, so blur never flat-maxes: it keeps building gradually with distance.
//
// Gathered with an R2 low-discrepancy disc + a per-pixel Cranley-Patterson rotation,
// so blurred foliage stays smooth (no golden-angle spokes). Reads the pre-blurred
// PreSampler so the disc spreads an already-smooth signal, not raw block texture. The
// blur fades in over the first ~2 px of radius (onset), so there is no hard line where
// it switches on.
//
// #define REALCAMERA_SHADERPACK_DEPTH before importing for shaderpack depth
// (~0 near); otherwise reversed-Z.

uniform sampler2D MainSampler;
uniform sampler2D PreSampler;
uniform sampler2D MainDepthSampler;

layout(std140) uniform DofConfig {
    float BlurStrength;    // CoC ramp rate, from focal length / aperture
    float MaxRadiusFrac;   // blur radius at full CoC, as a fraction of frame height
    vec2  FocusUV;         // screen-space focus point (ignored while locked)
    float FarBlurGain;     // extra gain on the no-depth far layer (config)
    float SoftKnee;        // dioptric knee width around the focus plane (config)
    float HlBoost;         // out-of-focus highlight bloom (config)
    float HlThreshold;     // luma above which a sample is a highlight (config)
    float OnsetMaxPx;      // reference-px blur radius at which the effect is fully on (config)
    float LockedDist;      // world-space focus distance (blocks), set when focus is locked
    float UseLocked;       // 1 = use LockedDist directly; 0 = sample FocusUV every frame
    float Quality;         // share of the blur samples taken: 1 in a photo, less in the live view
    vec4  Tilt;            // tilt lens: xy = change of the focus dioptre per uv, zw = the pivot (focus point); 0 = none
    vec4  DepthMap;        // x = A, y = B: distance = B / (term + A), from the projection the depth was drawn with
};

in vec2 texCoord;

out vec4 fragColor;

const float NEAR = 0.05;
// Far enough for LOD-terrain mods (e.g. Voxy) at their maximum render
// distance — 4096 chunks is ~65 k blocks. A low clamp collapsed everything past it onto
// a single plane, so distant terrain could not be focused on and read as fully blurred.
const float FAR_CLAMP = 131072.0;
const float COC_CAP = 0.99;          // real blur asymptotes below this; sky uses the cap
const int   MIN_TAPS = 180;
const int   MAX_TAPS = 400;
const vec2  R2 = vec2(0.75487766624669, 0.56984029099805);

float toDist(float depth) {
#ifdef REALCAMERA_SHADERPACK_DEPTH
    float term = 1.0 - depth;
#else
    float term = depth;
#endif
    // (NEAR / term alone is right only without a far plane: before 26.2, and with a pack, it read 1 % far at 4 m)
    return clamp(DepthMap.y / max(term + DepthMap.x, 1e-6), NEAR, FAR_CLAMP);
}

bool isSkyRaw(float raw) {
#ifdef REALCAMERA_SHADERPACK_DEPTH
    return raw > 0.999995;
#else
    // Reversed-Z: the sky is the exact 0.0 clear value. Real geometry keeps a small
    // positive depth even at extreme LOD ranges, so a small epsilon avoids
    // false-flagging distant terrain as sky.
    return raw < 1e-9;
#endif
}

// fd = the focus distance in dioptres (1 / metres). With a tilted lens it changes across the picture and may be
// negative: the sharp plane there lies "beyond infinity", everything is nearer than it.
float cocD(float d, float fd) {
    float diopter = abs(1.0 / d - fd);
    // Smooth knee instead of a hard sharp-band edge: ~diopter^2 right around focus, so
    // the blur eases in with zero initial slope (no visible "switch-on" line on a
    // receding surface), then ~diopter further out so blur strength is unchanged.
    diopter = (diopter * diopter) / (diopter + SoftKnee);
    return min(1.0 - exp(-diopter * BlurStrength), COC_CAP);
}

// CoC for the "no depth" layer (real sky + depthless far LOD terrain). No soft knee:
// that layer is a single far plane with no receding gradient, so there is no onset line
// to smooth — the knee would only crush legitimate background separation, which at a
// long focal length is exactly the blur the shot wants. FarBlurGain lifts it a touch
// above a strict dioptric CoC.
float cocFarD(float fd) {
    float diopter = abs(1.0 / FAR_CLAMP - fd);
    return min(1.0 - exp(-diopter * BlurStrength * FarBlurGain), COC_CAP);
}

// Tilt lens (Scheimpflug, Lens.java): the focus dioptre at a point of the picture. The sharp plane pivots about the
// focus point: 1/D(uv) = 1/Dfocus + dot(uv - pivot, gradient). Without tilt it is the plain 1 / focus everywhere.
bool tilted() {
    return Tilt.x != 0.0 || Tilt.y != 0.0;
}

float focusAt(vec2 uv, float invFocus) {
    return tilted() ? invFocus + dot(uv - Tilt.zw, Tilt.xy) : invFocus;
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float distAt(vec2 uv) {
    float raw = texture(MainDepthSampler, uv).r;
    return isSkyRaw(raw) ? FAR_CLAMP : toDist(raw);
}

// Cutout foliage (grass, leaves) writes depth in a "Swiss cheese" pattern: solid where a
// blade/leaf sits, but showing whatever sits BEHIND it through the gaps between blades.
// A single raw depth sample can land on either side of that pattern essentially at
// random, so two immediately-adjacent pixels on the same leaf can read wildly different
// distances — one correctly hits the blade, its neighbour peeks through a gap to
// distant background — and therefore compute wildly different CoC / blur radius despite
// belonging to the same surface. That is what turns into hard, blocky patches instead of
// a smooth blur. Biasing toward the NEAREST of a small neighbourhood pulls a gap-outlier
// back to the real surface, since the true near hit is almost always present a texel or
// two away; a genuinely flat/opaque surface has all samples agree already, so this is a
// no-op there.
float stableDist(vec2 uv, vec2 texel) {
    float d = distAt(uv);
    d = min(d, distAt(uv + vec2(texel.x, 0.0)));
    d = min(d, distAt(uv - vec2(texel.x, 0.0)));
    d = min(d, distAt(uv + vec2(0.0, texel.y)));
    d = min(d, distAt(uv - vec2(0.0, texel.y)));
    return d;
}

void main() {
    vec2 res = vec2(textureSize(MainSampler, 0));
    float aspect = res.x / res.y;
    float rawHere = texture(MainDepthSampler, texCoord).r;
    vec3 sharp = texture(MainSampler, texCoord).rgb;
    // Scales with resolution: a real-world gap between grass blades covers more pixels
    // at a high capture resolution than it does at a small live-preview window, so the
    // neighbourhood needs to widen to keep bridging it.
    vec2 texel = (1.0 / res) * clamp(res.y / 1080.0, 1.0, 4.0);

    // Locked: the focus distance came from a CPU-side raycast when the lock was set, so
    // it holds steady as you recompose instead of re-sampling the crosshair every frame.
    bool  focusInf;
    float focusDist;
    if (UseLocked > 0.5) {
        focusDist = LockedDist;
        focusInf = LockedDist >= FAR_CLAMP * 0.999;
    } else {
        // If the reticle is on the sky — or on far LOD terrain that a mod
        // (e.g. Voxy) never wrote depth for, which reads identically — treat it as
        // focusing at infinity: those "no depth" pixels then render sharp instead of
        // being forced to full blur.
        float focusRaw = texture(MainDepthSampler, FocusUV).r;
        focusInf = isSkyRaw(focusRaw);
        focusDist = focusInf ? FAR_CLAMP : stableDist(FocusUV, texel);
    }
    // The nearest-of-neighbours distance (stableDist) closes the gaps in cut-out leaves, but on its own it also
    // made a ring of background round a sharp subject count as the subject, so that ring stayed unblurred: a
    // thin line round characters and grass. Of the pixel's own distance and the neighbourhood's, the one that
    // blurs more is taken.
    float dRaw = isSkyRaw(rawHere) ? FAR_CLAMP : toDist(rawHere);
    float dNear = stableDist(texCoord, texel);
    // "No depth" pixels (real sky, or depthless far LOD terrain) blur as if they sit at
    // the far clamp — a graduated amount that scales with how far focus is from infinity,
    // not a hard slam to the cap. Sharp when focusing at infinity.
    // With a tilted lens the sharp plane meets infinity somewhere else than at the focus point, so the sky blurs
    // by its own place in the picture (also when focused at infinity).
    bool tilt = tilted();
    float invFocus = 1.0 / focusDist;
    float fdHere = focusAt(texCoord, invFocus);
    float skyCoc = focusInf && !tilt ? 0.0 : cocFarD(fdHere);
    float cRaw = isSkyRaw(rawHere) ? skyCoc : cocD(dRaw, fdHere);
    float cNear = cocD(dNear, fdHere);
    float here = cNear > cRaw ? dNear : dRaw;
    float cc = max(cRaw, cNear);

    float rPx = cc * MaxRadiusFrac * res.y;
    // Show Depth (Advanced Settings; live view only) rides in the tens of Quality: 10 = Depth, 20 = Focus.
    float showMode = floor(Quality / 10.0 + 1e-3);
    if (showMode > 0.5) {
        if (showMode < 1.5) {
            // near is bright, far is dark, no depth (sky) is black
            float v = isSkyRaw(rawHere) ? 0.0 : 1.0 / (1.0 + here * 0.08);
            fragColor = vec4(vec3(v), 0.0);
        } else {
            // the picture in grey, what is in focus in red
            float sharpness = 1.0 - smoothstep(0.5, max(OnsetMaxPx, 0.75), rPx * (1440.0 / res.y));
            fragColor = vec4(mix(vec3(luma(sharp)), vec3(1.0, 0.2, 0.15), 0.75 * sharpness), 0.0);
        }
        return;
    }
    // onset / srcMix thresholds are in pixels; normalise them to a fixed reference
    // height so the in-focus slab is the same at any resolution.
    float rRef = rPx * (1440.0 / res.y);
    float onset = smoothstep(0.5, max(OnsetMaxPx, 0.75), rRef);
    vec3 result = sharp;
    float aOut = 0.0;
    float quality = clamp(Quality - 10.0 * showMode, 0.05, 1.0);
    if (onset > 0.0) {

    float rFrac = cc * MaxRadiusFrac;
    // The live view takes a share of the samples (Quality); a photo takes them all.
    int taps = max(24, int(clamp(rPx * 3.5, float(MIN_TAPS), float(MAX_TAPS)) * quality));

    // Gather source: at a small blur read the sharp frame (so a lightly-mixed gather
    // can't drag pre-blur mud over near-sharp foliage — the aperture-dependent grey
    // splotch); at a big blur read the pre-blurred frame (so heavy bokeh spreads a
    // smooth signal, no block sparkle).
    float srcMix = smoothstep(2.0, 12.0, rRef);

    vec2 cp = vec2(hash12(texCoord * res + 0.5), hash12(texCoord * res + 19.7));
    vec3 sum = mix(sharp, texture(PreSampler, texCoord).rgb, srcMix);
    float wsum = 1.0;
    for (int i = 0; i < taps; i++) {
        vec2 u = fract(cp + R2 * float(i + 1));
        float r = sqrt(u.x) * rFrac;
        float a = u.y * 6.28318530718;
        vec2 suv = texCoord + vec2(cos(a) / aspect, sin(a)) * r;

        float sraw = texture(MainDepthSampler, suv).r;
        float sd = toDist(sraw);
        float fdS = focusAt(suv, invFocus);
        float sCoc = isSkyRaw(sraw) ? (tilt ? cocFarD(fdS) : skyCoc) : cocD(sd, fdS);
        // clearly-nearer sharp occluders are held back; same-plane / behind samples
        // contribute fully, with a wide relative blend so depth layers don't seam.
        float behind = smoothstep(here * 0.85, here * 1.05, sd);
        float w = mix(sCoc, 1.0, behind);

        vec3 tap = mix(texture(MainSampler, suv).rgb, texture(PreSampler, suv).rgb, srcMix);
        // A bright sample much farther than this pixel is the sky or the atmospheric
        // haze band behind it — let it barely contribute, so it can't bleed a glow
        // onto a blurred FOREGROUND element backed by sky. Only foreground pixels
        // (nearer than focus) get this — a background hill must still blur softly into
        // the sky behind it.
        float isForeground = 1.0 - smoothstep(0.9, 1.2, tilt ? here * fdHere : here / focusDist);
        float farBright = smoothstep(3.0, 8.0, sd / max(here, 0.1))
                        * smoothstep(0.50, 0.80, luma(tap));
        w *= 1.0 - 0.95 * farBright * isForeground;

        w *= 1.0 + HlBoost * smoothstep(min(HlThreshold, 0.98), 1.0, luma(tap));
        sum += tap * w;
        wsum += w;
    }

    vec3 gathered = sum / max(wsum, 1e-4);
    result = mix(sharp, gathered, onset);
    aOut = cc * onset;
    }

    // Foreground spread: something blurred that is nearer than this pixel spills over it, as through a real
    // lens (before, a blurred foreground object kept a hard outline against what lay behind). Each sample
    // that is clearly nearer, in front of the focus plane, and whose own blur disc reaches this pixel adds its
    // colour, weighted by how thinly its light is spread (1 / disc area). Samples are denser near the centre
    // (radius ~ u instead of sqrt(u)); the weight 2 R r / rs^2 makes up for that.
    // With a tilted lens the focus dioptre is lowest somewhere on the disc this pixel can be reached from; the
    // reach is bounded by the biggest blur (COC_CAP).
    float fdLow = tilt ? fdHere - length(vec2(Tilt.x / aspect, Tilt.y)) * COC_CAP * MaxRadiusFrac : fdHere;
    float maxNear = cocD(NEAR, fdLow) * MaxRadiusFrac;
    if (maxNear * res.y > 1.0) {
        int n2 = 24 + int(104.0 * quality);
        vec2 cp2 = vec2(hash12(texCoord * res + 7.3), hash12(texCoord * res + 41.1));
        vec3 fsum = vec3(0.0);
        float fw = 0.0;
        for (int i = 0; i < n2; i++) {
            vec2 u = fract(cp2 + R2 * float(i + 1));
            float r = max(u.x, 1e-3) * maxNear;
            float a = u.y * 6.28318530718;
            vec2 suv = texCoord + vec2(cos(a) / aspect, sin(a)) * r;
            float sraw = texture(MainDepthSampler, suv).r;
            if (isSkyRaw(sraw)) continue;
            float sd = toDist(sraw);
            float fdS = focusAt(suv, invFocus);
            // nearer than the sharp plane at that place (5 % margin): sd < 0.95 D, in dioptres 0.95 / sd > 1 / D
            if (sd > here * 0.85 || (tilt ? 0.95 / sd < fdS : sd > focusDist * 0.95)) continue;
            float rs = cocD(sd, fdS) * MaxRadiusFrac;
            if (rs < r || rs * res.y < 1.0) continue;
            float w = 2.0 * maxNear * r / (rs * rs);
            fsum += texture(PreSampler, suv).rgb * w;
            fw += w;
        }
        float cover = clamp(fw / float(n2), 0.0, 1.0);
        if (cover > 0.0) {
            result = mix(result, fsum / fw, cover);
            aOut = max(aOut, cover);
        }
    }
    fragColor = vec4(result, aOut);
}
