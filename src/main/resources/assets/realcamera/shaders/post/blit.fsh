#version 330

uniform sampler2D InSampler;

layout(std140) uniform FilmConfig {
    float ExposureMult;   // combined EV multiplier
    float GrainAmount;    // 0..1, from ISO
    float GrainDensity;   // grain cells across the frame height
    float WhiteBalance;   // signed R/B channel shift: + warms, - cools
};

layout(std140) uniform GradeConfig {
    vec4 G0;   // x highlight(-2..4)  y shadow(-2..4)  z color(-4..4)  w clarity(-5..5)
    vec4 G1;   // x colorChrome(0..1)  y fxBlue(0..1)  z drCompress(0..1)  w fade(0..0.3)
    vec4 G2;   // x wbShiftR(-9..9)  y wbShiftB(-9..9)  z monoToneWarm(-9..9)  w mono(0/1)
    vec4 G3;   // x baseContrast  y basePivot  z baseSat  w strength (0 = off)
    vec4 G4;   // xyz film-sim colour cast (mul)   w grain boost
    vec4 G5;   // x grain "large" flag (0/1)  y polarizer(0..1)  z mist(0..1)  w handheld smear(0..1, capture only)
    vec4 G6;   // xyz split-tone shadow push    w split amount (0 = off)
    vec4 G7;   // xyz split-tone highlight push  w split balance (reserved)
};

layout(std140) uniform AidConfig {
    float Zebras;   // 0/1 blown-highlight warning
    float Peaking;  // 0/1 focus peaking
    float AidTime;  // seconds, animates the zebra stripes
    float _aidpad;
};

uniform sampler2D EditLutSampler;

// The Editor tab and the Recipes tab's effects (vignette, bloom, chromatic aberration, grain).
// Written for this mod: the formulas are its own, not photomode's.
layout(std140) uniform EditConfig {
    vec4 E0;    // x edit mix (0 = "before")  y vignette -1..1  z bloom strength (0 = off)  w bloom size
    vec4 E1;    // x bloom threshold  y chromatic aberration (0 = off)  z grain 0..1  w grain size
    vec4 E2;    // x grain roughness  y clarity -1..1  z 1 = the full-frame colour table is in use  w 2 = Show Depth, 1 = a saved photo (editing station): no camera response, no blur clean-up
    vec4 E3;    // the photo inside this picture: x0, y0 (from the top), width, height (0..1)
    vec4 EC;    // clarity of masks 1..4
    vec4 EG;    // grain of masks 1..4
    vec4 EGS;   // grain size of masks 1..4
    vec4 EGR;   // grain roughness of masks 1..4
    vec4 M[8];  // per mask: (type 0 none / 1 radial / 2 linear / 3 subject, invert, feather, opacity)
                //           (radial: centre x y, radius x y | linear: start x y, end x y | subject: range)
};

in vec2 texCoord;

out vec4 fragColor;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);

// Film-recipe grade. A film-sim base (contrast/pivot/saturation +
// colour cast), then the camera's per-recipe knobs: Highlight/Shadow tone, Color,
// Color Chrome + FX Blue, WB Shift, Dynamic Range, split-tone and a matte "Fade".
// Clarity is a screen-space op done in main(). G3.w is the wet/dry mix; 0 skips it.
vec3 applyGrade(vec3 c) {
    float strength = G3.w;
    if (strength <= 0.001) {
        return c;
    }

    vec3 g = c;

    // film-sim base: contrast about a pivot, base saturation, colour cast
    g = max((g - G3.y) * G3.x + G3.y, 0.0);
    g = mix(vec3(dot(g, LUMA)), g, G3.z);
    g *= G4.xyz;

    // monochrome + warm/cool toning
    if (G2.w > 0.5) {
        float y = dot(g, vec3(0.30, 0.59, 0.11));
        float warm = G2.z * 0.018;
        g = vec3(y) + vec3(warm, warm * 0.10, -warm);
    }

    // Highlight / Shadow tone: extra contrast at each end, around fixed anchors
    {
        float l = dot(g, LUMA);
        float wHi = smoothstep(0.42, 0.98, l);
        float wLo = 1.0 - smoothstep(0.04, 0.55, l);
        g = mix(g, max((g - 0.72) * (1.0 + G0.x * 0.10) + 0.72, 0.0), wHi);
        g = mix(g, max((g - 0.24) * (1.0 + G0.y * 0.10) + 0.24, 0.0), wLo);
    }

    // Color (saturation offset)
    g = mix(vec3(dot(g, LUMA)), g, max(1.0 + G0.z * 0.085, 0.0));

    // Color Chrome / FX Blue: deepen colour that is already saturated
    {
        float mx = max(max(g.r, g.g), g.b);
        float mn = min(min(g.r, g.g), g.b);
        float hsvS = (mx - mn) / max(mx, 1e-4);
        float k = G1.x * smoothstep(0.30, 0.90, hsvS) * 0.28;
        if (g.b >= g.r && g.b >= g.g) {
            k += G1.y * smoothstep(0.20, 0.85, hsvS) * 0.34;
        }
        g = mix(vec3(dot(g, LUMA)), g, 1.0 + k);
        g *= 1.0 - k * 0.20;
    }

    // WB Shift (Red / Blue grid)
    g *= vec3(1.0 + G2.x * 0.013 - G2.y * 0.004,
              1.0 - G2.x * 0.004 - G2.y * 0.004,
              1.0 + G2.y * 0.013 - G2.x * 0.004);

    // Dynamic Range: pull the highlights down, lift the toe a hair
    {
        float dr = G1.z;
        float knee = mix(0.84, 0.58, dr);
        vec3 over = max(g - knee, 0.0);
        g = min(g, vec3(knee)) + over / (1.0 + over / max(1.0 - knee, 0.05));
        g += dr * 0.018 * (1.0 - smoothstep(0.0, 0.35, dot(g, LUMA)));
    }

    // Split tone: every pixel leans toward the shadow tint (G6) or the highlight tint
    // (G7) by its brightness, so midtones are graded too — not just the tonal tips.
    {
        float amt = G6.w;
        if (amt > 0.001) {
            float l = dot(g, LUMA);
            float t = clamp(l * 1.35 + 0.04, 0.0, 1.0);
            vec3 off = mix(G6.xyz, G7.xyz, t) * amt;
            off -= vec3(dot(off, LUMA));
            g = max(g + off, 0.0);
        }
    }

    // Fade (matte black lift)
    g = g * (1.0 - G1.w) + G1.w;

    return mix(c, max(g, 0.0), strength);
}

// Hash without sine (Dave Hoskins). The sin() hash bands badly on an integer
// lattice — which is exactly how grain is sampled — and reads as a pattern.
float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float grainCell(vec2 gp) {
    return hash12(floor(gp)) - 0.5;
}

// One layer of the Editor's colour table: 32 slices of 32 x 32, five layers stacked (full frame, masks 1..4).
vec3 editLut(vec3 c, float layer) {
    const float N = 32.0;
    c = clamp(c, 0.0, 1.0);
    float bz = c.b * (N - 1.0);
    float s0 = floor(bz);
    float s1 = min(s0 + 1.0, N - 1.0);
    float u = (c.r * (N - 1.0) + 0.5) / (N * N);
    float v = (layer * N + c.g * (N - 1.0) + 0.5) / (5.0 * N);
    return mix(texture(EditLutSampler, vec2(u + s0 / N, v)).rgb,
               texture(EditLutSampler, vec2(u + s1 / N, v)).rgb, bz - s0);
}

// How much of mask i covers this pixel. p = place in the photo (0..1, y down), aspect = photo width / height,
// blur = the pixel's blur amount (0 = at the focus distance).
float maskWeight(int i, vec2 p, float aspect, float blur) {
    vec4 a = M[i * 2];
    vec4 b = M[i * 2 + 1];
    int type = int(a.x + 0.5);
    if (type == 0 || a.w <= 0.0) {
        return 0.0;
    }
    float f = clamp(a.z, 0.001, 1.0);
    float w;
    if (type == 1) {
        float d = length((p - b.xy) / max(b.zw, vec2(1e-4)));
        w = 1.0 - smoothstep(1.0 - f, 1.0, d);
    } else if (type == 2) {
        vec2 k = vec2(aspect, 1.0);
        vec2 s = b.xy * k;
        vec2 e = b.zw * k;
        float t = dot(p * k - s, e - s) / max(dot(e - s, e - s), 1e-6);
        w = 1.0 - smoothstep(0.5 - 0.5 * f, 0.5 + 0.5 * f, t);
    } else {
        float edge = 0.12 * b.x;
        w = 1.0 - smoothstep(edge * (1.0 - f), edge + 1e-4, blur);
    }
    if (a.y > 0.5) {
        w = 1.0 - w;
    }
    return w * a.w;
}

// Film grain of the Editor: size in cells of the base grain, roughness 0 = soft clumps, 1 = harsh.
float editGrain(vec2 gp, float size, float rough) {
    gp /= max(size, 1.0);
    float fine = grainCell(gp) * 0.7 + grainCell(gp * 2.03 + 11.7) * 0.3;
    if (rough < 0.5) {
        vec2 i = floor(gp);
        vec2 f = fract(gp);
        f = f * f * (3.0 - 2.0 * f);
        float soft = mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), f.x),
                         mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), f.x), f.y) - 0.5;
        return mix(soft * 1.6, fine, rough * 2.0);
    }
    return mix(fine, fine + grainCell(gp * 3.97 + 5.3) * 0.5, (rough - 0.5) * 2.0);
}

// Finishing pass. (1) Cleanup: melt the DoF gather's residual noise in blurred
// regions — InSampler.a is the blur amount (0 = sharp, untouched). (2) Film:
// exposure multiplier, camera response, film recipe, then ISO grain.
void main() {
    // Handheld slow-shutter smear (G5.w, capture only): average along a tilted axis
    // so a shot taken below the 1/focal rule comes out soft, like camera shake.
    vec4 c;
    float shake = G5.w;
    if (shake > 0.001) {
        vec2 spx = 1.0 / vec2(textureSize(InSampler, 0));
        float span = shake * float(textureSize(InSampler, 0).y) * 0.009;
        vec2 dir = normalize(vec2(0.93, 0.36));
        vec4 acc = vec4(0.0);
        const int NS = 9;
        for (int i = 0; i < NS; i++) {
            float t = (float(i) / float(NS - 1) - 0.5) * 2.0;
            acc += texture(InSampler, texCoord + dir * (t * span) * spx);
        }
        c = acc / float(NS);
    } else {
        c = texture(InSampler, texCoord);
    }
    if (E2.w > 1.5) {   // Show Depth: a measuring picture, no exposure, film look or edit on it
        fragColor = vec4(c.rgb, 1.0);
        return;
    }
    bool finished = E2.w > 0.5;
    float amt = finished ? 0.0 : c.a;   // circle of confusion (0 = in focus)
    vec3 rgb = c.rgb;

    if (amt >= 0.03) {
        vec2 spx = 1.0 / vec2(textureSize(InSampler, 0));
        float rad = mix(0.7, 2.4, amt);
        vec3 sum = rgb;
        float wsum = 1.0;
        const int N = 16;
        for (int i = 0; i < N; i++) {
            float a = float(i) * 2.399963;
            float r = sqrt((float(i) + 0.5) / float(N)) * rad;
            sum += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * r * spx).rgb;
            wsum += 1.0;
        }
        rgb = sum / wsum;
    }

    // Chromatic aberration: red and blue are read a little further out / in from the photo's centre.
    vec2 photoCentre = vec2(E3.x + 0.5 * E3.z, 1.0 - (E3.y + 0.5 * E3.w));
    if (E1.y > 0.001) {
        vec2 off = (texCoord - photoCentre) * (E1.y * 0.012);
        rgb.r = texture(InSampler, texCoord + off).r;
        rgb.b = texture(InSampler, texCoord - off).b;
    }

    // Exposure. The scene is already tonemapped by the shader pack, so this is a
    // straight photographic push/pull.
    rgb *= ExposureMult;

    // White balance: warm/cool the image by scaling red against blue.
    rgb *= vec3(1.0 + WhiteBalance, 1.0, 1.0 - WhiteBalance);

    // Camera response. A real sensor at a bright exposure has far less latitude than
    // the eye: deep shadows crush toward black, midtone contrast is punchy, highlights
    // sit high. The shader renders the scene lifted and flat so a player can see; this
    // puts the camera back. (The highlight shoulder below finishes the top end.)
    if (!finished) {
        const float pivot = 0.42;     // tonal centre the contrast pivots around
        const float contrast = 1.18;  // midtone S-curve strength (1.0 = none; was 1.36, read too punchy)
        const float toe = 0.03;       // extra crush right at the black point (was 0.055)
        const float sat = 1.03;       // slight saturation (was 1.06)
        rgb = max((rgb - pivot) * contrast + pivot, 0.0);
        rgb = max(rgb - toe * exp(-rgb * 14.0), 0.0);
        float l = dot(rgb, LUMA);
        rgb = mix(vec3(l), rgb, sat);
    }

    // --- panel filters (G5.y polarizer, G5.z mist) ---
    float polar = G5.y;
    if (polar > 0.001) {
        // A polarizer mostly kills glare and reflected haze: ease the highlights
        // down with a soft shoulder so bright surfaces stop blowing out.
        float l0 = dot(rgb, LUMA);
        float hi = smoothstep(0.5, 1.0, l0);
        rgb *= 1.0 - 0.19 * polar * hi;
        // Deepen a blue sky a touch (the classic polarizer cue).
        float skyMask = clamp((rgb.b - max(rgb.r, rgb.g)) * 4.0, 0.0, 1.0);
        rgb *= mix(vec3(1.0), vec3(0.92, 0.955, 1.01), skyMask * polar);
        // ...and a gentle overall saturation lift.
        float l = dot(rgb, LUMA);
        rgb = mix(vec3(l), rgb, 1.0 + 0.10 * polar);
    }
    float mist = G5.z;
    if (mist > 0.001) {
        // Bloom: a soft halo pulled from bright neighbours.
        vec2 mpx = 1.0 / vec2(textureSize(InSampler, 0));
        vec3 bloom = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.7853982;
            vec3 s = texture(InSampler, texCoord + vec2(cos(a), sin(a)) * 4.0 * mpx).rgb;
            bloom += s * smoothstep(0.45, 1.0, dot(s, LUMA));
        }
        rgb += bloom * (mist * 0.14);
        // Lift the blacks for the milky, low-contrast film look.
        rgb = rgb + mist * 0.05 * (1.0 - rgb) * (1.0 - smoothstep(0.0, 0.35, dot(rgb, LUMA)));
    }

    // Clarity: midtone local contrast. Negative = the soft, dreamy film look.
    if (abs(G0.w) > 0.01) {
        vec2 cpx = 1.0 / vec2(textureSize(InSampler, 0));
        vec3 lc = vec3(0.0);
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.7853982;
            lc += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * 6.0 * cpx).rgb;
        }
        lc *= 0.125;
        float lm = dot(rgb, LUMA);
        float mid = clamp(1.0 - abs(lm - 0.5) * 1.8, 0.0, 1.0);
        rgb += (rgb - lc) * (G0.w * 0.085) * mid;
    }

    // Film recipe (color grade).
    rgb = applyGrade(rgb);

    // Soft highlight shoulder: identity below the knee, asymptotes to white above,
    // so a pushed exposure or a bright horizon rolls off instead of flat-clipping.
    if (!finished) {
        const float knee = 0.78;
        vec3 over = max(rgb - knee, 0.0);
        rgb = min(rgb, vec3(knee)) + over / (1.0 + over / (1.0 - knee));
    }

    // ---- Editor: colour edit of the full frame, then of each mask; bloom; vignette ----
    vec2 eres = vec2(textureSize(InSampler, 0));
    vec2 pp = vec2((texCoord.x - E3.x) / max(E3.z, 1e-5), ((1.0 - texCoord.y) - E3.y) / max(E3.w, 1e-5));
    float paspect = (E3.z * eres.x) / max(E3.w * eres.y, 1.0);
    float maskGrain = 0.0;
    {
        vec3 base = clamp(rgb, 0.0, 1.0);
        vec4 mw = vec4(0.0);
        for (int i = 0; i < 4; i++) {
            mw[i] = maskWeight(i, pp, paspect, amt);
        }
        if (E0.x > 0.001) {
            float detail = 0.0;
            if (E2.y != 0.0 || dot(abs(EC), mw) > 0.0) {
                vec3 lc = vec3(0.0);
                float rad = 6.0 * eres.y / 1080.0;
                for (int i = 0; i < 8; i++) {
                    float a = float(i) * 0.7853982;
                    lc += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * rad / eres).rgb;
                }
                detail = dot(c.rgb - lc * 0.125, LUMA) * ExposureMult;
            }
            vec3 e = base;
            float mid = clamp(1.0 - abs(dot(e, LUMA) - 0.5) * 1.6, 0.0, 1.0);
            e += detail * E2.y * 1.5 * mid;
            if (E2.z > 0.5) {
                e = editLut(e, 0.0);
            }
            for (int i = 0; i < 4; i++) {
                if (mw[i] > 0.001) {
                    vec3 m = editLut(e + detail * EC[i] * 1.5 * mid, float(i + 1));
                    e = mix(e, m, mw[i]);
                }
            }
            rgb = mix(base, clamp(e, 0.0, 1.0), E0.x);
        }
        for (int i = 0; i < 4; i++) {
            if (mw[i] > 0.001 && EG[i] > 0.001) {
                float cell = max(eres.y / 800.0, 1.0);
                maskGrain += editGrain(texCoord * eres / cell + float(i) * 37.0, EGS[i], EGR[i]) * EG[i] * mw[i];
            }
        }
    }
    if (E0.z > 0.001) {
        // Bloom: light from pixels brighter than the threshold, gathered from a disc around this one.
        float rad = mix(0.006, 0.07, E0.w) * eres.y;
        float spin = hash12(texCoord * eres) * 6.2831853;
        vec3 glow = vec3(0.0);
        const int BN = 28;
        for (int i = 0; i < BN; i++) {
            float a = float(i) * 2.399963 + spin;
            float r = sqrt((float(i) + 0.5) / float(BN)) * rad;
            vec3 sb = texture(InSampler, texCoord + vec2(cos(a), sin(a)) * r / eres).rgb * ExposureMult;
            glow += sb * smoothstep(E1.x, E1.x + 0.25, dot(sb, LUMA));
        }
        rgb += glow / float(BN) * E0.z * 1.2;
    }
    if (E0.y != 0.0 && pp.x >= 0.0 && pp.x <= 1.0 && pp.y >= 0.0 && pp.y <= 1.0) {
        // Vignette: + darkens the corners, - lightens them.
        vec2 q = (pp - 0.5) * vec2(paspect, 1.0);
        float d = length(q) / length(vec2(paspect, 1.0) * 0.5);
        rgb *= 1.0 - E0.y * 0.75 * d * d;
    }
    {
        float ga = E1.z;
        float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
        float shape = mix(1.0, 0.4, smoothstep(0.25, 0.95, luma));
        if (ga > 0.001) {
            float cell = max(eres.y / 800.0, 1.0);
            rgb += editGrain(texCoord * eres / cell, E1.w, E2.x) * ga * 0.26 * shape;
        }
        rgb += maskGrain * 0.26 * shape;
    }

    // Film grain: monochrome luminance noise, two octaves for an organic (non-blocky)
    // look, eased out of the highlights so skies stay clean. Cell size tracks frame
    // height so grain looks consistent at any resolution.
    float grainAmt = max(GrainAmount, G4.w);
    if (grainAmt > 0.001) {
        vec2 res = vec2(textureSize(InSampler, 0));
        float density = G5.x > 0.5 ? GrainDensity * 0.5 : GrainDensity;   // "large" = fewer, bigger cells
        float cell = max(res.y / max(density, 1.0), 1.0);
        vec2 gp = texCoord * res / cell;
        float n = grainCell(gp) * 0.7 + grainCell(gp * 2.03 + 11.7) * 0.3;
        float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
        float shape = mix(1.0, 0.4, smoothstep(0.25, 0.95, luma));
        rgb += n * grainAmt * 0.26 * shape;
    }

    vec3 outc = clamp(rgb, 0.0, 1.0);

    // --- viewfinder aids ---
    if (Peaking > 0.5) {
        vec2 px = 1.0 / vec2(textureSize(InSampler, 0));
        float l0 = dot(texture(InSampler, texCoord).rgb, vec3(0.299, 0.587, 0.114));
        float lx = dot(texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb, vec3(0.299, 0.587, 0.114));
        float ly = dot(texture(InSampler, texCoord + vec2(0.0, px.y)).rgb, vec3(0.299, 0.587, 0.114));
        float edge = abs(l0 - lx) + abs(l0 - ly);
        // Only mark pixels in the actual focus plane (CoC ~0). Blurred regions and the
        // sky sentinel (amt >= ~1.0) are excluded, so distant sharp terrain and sky
        // no longer read as "in focus".
        float sharpMask = 1.0 - smoothstep(0.015, 0.09, amt);
        outc = mix(outc, vec3(1.0, 0.15, 0.9), smoothstep(0.05, 0.16, edge) * 0.85 * sharpMask);
    }
    if (Zebras > 0.5) {
        float mx = max(max(outc.r, outc.g), outc.b);
        if (mx > 0.985) {
            vec2 res = vec2(textureSize(InSampler, 0));
            float d = texCoord.x * res.x + texCoord.y * res.y - AidTime * 40.0;
            float s = step(0.5, fract(d / 14.0));
            outc = mix(outc, vec3(s), 0.55);
        }
    }

    fragColor = vec4(outc, 1.0);
}
