// Weather drawn over the finished picture from the depth buffer (Time / Weather window).
// Written for Jim's photo mode (MIT); the Java side is WeatherParams.
//
// #define REALCAMERA_SHADERPACK_DEPTH before importing for a shader pack's depth
// (0 at the camera, 1 far); otherwise the game's own reversed depth (0 = sky).

uniform sampler2D MainSampler;
uniform sampler2D MainDepthSampler;

layout(std140) uniform WeatherConfig {
    vec4 Cam;     // x tan(half horizontal view)  y tan(half vertical view)  z depth A  w depth B
    vec4 Misc;    // x, w the picture's centre off the axis (shift lens, NDC)   y, z unused
    vec4 W0;      // x atmos fog 0..1   y fog brightness 0..1   z fog saturation 0..1   w fog distance (blocks)
    vec4 W1;      // rgb the tint's pure hue (display 0..1)                 w weather seed
    vec4 W2;      // x rain 0..1   y snow 0..1   z wind -1..1   w lightning 0..1
    vec4 W3;      // x storm clouds 0..1   y clock (s, stands still while frozen)   z bolt's world direction (rad)   w 1 = any weather
    vec4 W4;      // xyz world up in view space
    vec4 W5;      // xyz world +X in view space
};

in vec2 texCoord;

out vec4 fragColor;

const float SKY_Z = 1.0e6;

vec3 toLinear(vec3 c) {
    return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c));
}

vec3 toDisplay(vec3 c) {
    c = max(c, 0.0);
    return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c));
}

float lum(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

// Distance in front of the camera, in blocks. Both depth kinds follow
// z = B / (t + A), with t = depth (game) or 1 - depth (shader pack).
float viewZ(vec2 uv) {
    float raw = texture(MainDepthSampler, uv).r;
#ifdef REALCAMERA_SHADERPACK_DEPTH
    if (raw > 0.999995) return SKY_Z;
    float t = 1.0 - raw;
#else
    if (raw < 1e-9) return SKY_Z;
    float t = raw;
#endif
    return Cam.w / max(t + Cam.z, 1e-9);
}

// ------------------------------------------------------------------ weather
// Written for this mod (MIT) after the Zelda build's behaviour (docs/zelda-ui-spec.md 3.11, 7.4): fog thickening with
// distance, rain and snow as drops in the world round the camera (they stay put when the camera turns and hide behind
// whatever is nearer), one held lightning bolt, a storm-cloud sheet over the sky. Every look number below (fall speeds
// aside) is a design value of this mod: ESTIMATE, nothing is read from the game's own weather.

float hashU(uvec2 q) {
    q *= uvec2(1597334673u, 3812015801u);
    uint n = (q.x ^ q.y) * 1597334673u;
    return float(n) * (1.0 / 4294967295.0);
}

float hash2(vec2 p) {
    return hashU(uvec2(ivec2(floor(p)) + ivec2(1 << 20)));
}

float vnoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + vec2(1.0, 0.0)), u.x), mix(hash2(i + vec2(0.0, 1.0)), hash2(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * vnoise(p);
        p = p * 2.07 + vec2(5.1, 1.7);
        a *= 0.5;
    }
    return v;
}

// How much light is left under storm clouds: 3.5 stops at 100 %. ESTIMATE.
float stormDim(float amt) {
    return exp2(-3.5 * clamp(amt, 0.0, 1.0));
}

vec3 fogColour() {
    vec3 c = mix(vec3(1.0), W1.rgb, clamp(W0.z, 0.0, 1.0)) * max(W0.y, 0.02);
    return toLinear(c) * stormDim(W3.x);
}

// The fog's share of a pixel z blocks away: clear up to the fog distance, then thicker with distance; how fast grows with
// the amount (100 %: half gone 2.7 blocks past the start; 10 %: after about 55). ESTIMATE.
float fogShare(float z) {
    float f = clamp(W0.x, 0.0, 1.0);
    if (f <= 0.001) return 0.0;
    float k = 0.0125 + 0.25 * f * f;
    float m = 1.0 - exp(-max(min(z, 2000.0) - max(W0.w, 0.3), 0.0) * k);
    return clamp(m * f, 0.0, 1.0);
}

// Ray of this pixel in view space (z = 1), and in world axes: x = world +X, y = the third axis, z = up.
vec3 worldRay(vec2 uv) {
    vec3 r = vec3((uv.x * 2.0 - 1.0 + Misc.x) * Cam.x, (uv.y * 2.0 - 1.0 + Misc.w) * Cam.y, 1.0);
    vec3 up = W4.xyz, nx = W5.xyz;
    if (dot(up, up) < 0.5 || dot(nx, nx) < 0.5) { up = vec3(0.0, 1.0, 0.0); nx = vec3(1.0, 0.0, 0.0); }
    vec3 ny = cross(up, nx);
    return vec3(dot(r, nx), dot(r, ny), dot(r, up));
}

vec3 stormClouds(vec3 lit, float z, vec2 uv, float amt, float seed, float clock) {
    float l = lum(lit);
    vec3 under = mix(lit, vec3(l) * vec3(0.90, 0.97, 1.08), 0.55 * amt) * stormDim(amt);
    if (z < SKY_Z * 0.5) return under;
    vec3 w = worldRay(uv);
    float elev = w.z / length(w);
    // below the horizon (no ground drawn there) the sheet is mirrored, so the noise never stretches into streaks
    vec2 q = w.xy / length(w) / (abs(elev) + 0.12) * 1.4 + vec2(seed * 3.7, -seed * 2.3) + vec2(0.010, 0.004) * clock;
    q += 0.8 * vec2(fbm(q * 0.6 + 3.1), fbm(q * 0.6 - 5.2));
    float n = fbm(q);
    float cover = smoothstep(0.62 - 0.55 * amt, 0.82 - 0.45 * amt, n + 0.25 * (1.0 - smoothstep(0.0, 0.35, abs(elev))));
    float body = smoothstep(0.40, 0.68, n);
    vec3 cloud = vec3(0.82, 0.86, 0.95) * (0.02 + mix(0.55, 0.22, amt) * l) * mix(1.0, 0.45, body * (0.5 + 0.5 * amt));
    return mix(under, cloud, cover);
}

// Rain (streaks falling 9 m/s, a large drop's speed) and snow (about 1 m/s) on upright rings 0.9 .. 25 blocks round the
// camera; a ring is skipped where the scene is nearer than it along this pixel's ray.
vec3 precipitation(vec3 lit, float z, vec2 uv, vec2 res, float rain, float snow, float wind, float seed, float clock) {
    vec3 w = worldRay(uv);
    float horiz = max(length(w.xy), 1e-4);
    float steep = smoothstep(0.08, 0.30, horiz / length(w));
    float phi = atan(w.y, w.x);
    float l = lum(lit);
    vec3 dropCol = vec3(l) * 1.5 + vec3(0.025, 0.03, 0.04);
    vec3 flakeCol = mix(vec3(l), vec3(1.0), 0.35) * 1.4 + vec3(0.05);
    float pxAt1 = 2.0 * Cam.y / res.y;   // one pixel, in blocks, 1 block away
    for (int k = 0; k < 10; k++) {
        float d = 0.9 * pow(1.45, float(k));
        float depthAt = d / horiz;
        if (z < depthAt) break;
        float h = d * w.z / horiz;
        float pxM = depthAt * pxAt1;
        float fade = (1.0 - 0.06 * float(k)) * steep;
        if (rain > 0.001) {
            float cw = 0.20 + 0.025 * d;
            float a = (phi * d + wind * 0.55 * h) / cw + seed * 3.7 + float(k) * 19.3;
            float col = floor(a);
            float r1 = hash2(vec2(col, float(k) * 7.0 + seed));
            float r2 = hash2(vec2(col + 17.0, float(k) * 3.0 - seed));
            float period = mix(1.6, 0.45, rain) * (0.6 + 0.8 * r1);
            float v = (h + clock * 9.0 + r1 * 41.0) / period;
            float cell = floor(v);
            if (hash2(vec2(col * 1.3 + cell, float(k) + seed * 2.0)) < 0.45 + 0.55 * rain) {
                float xm = (fract(a) - 0.5 - (r2 - 0.5) * 0.6) * cw;
                float ym = fract(v) * period;
                float len = 0.35;
                float wm = max(0.004, pxM * 0.8);
                float across = smoothstep(wm, 0.0, abs(xm));
                float along = smoothstep(0.0, 0.05, ym) * smoothstep(len, len * 0.6, ym);
                float thin = clamp(0.004 / pxM, 0.65, 1.0);
                float al = across * along * thin * 0.55 * fade;
                lit = mix(lit, dropCol, al);
            }
        }
        if (snow > 0.001) {
            float cw = 0.28 + 0.03 * d;
            float sway = sin(clock * 1.3 + float(k) * 2.1 + h * 0.7) * 0.15;
            float a = (phi * d + wind * 1.6 * h + sway) / cw + seed * 5.1 + float(k) * 7.9;
            float col = floor(a);
            float r1 = hash2(vec2(col, float(k) * 5.0 + seed + 91.0));
            float r2 = hash2(vec2(col + 3.0, float(k) * 11.0 - seed));
            float period = mix(0.9, 0.26, snow) * (0.7 + 0.6 * r1);
            float v = (h + clock * 1.1 + r1 * 23.0) / period;
            float cell = floor(v);
            if (hash2(vec2(col * 2.1 + cell, float(k) * 3.0 + seed)) < 0.40 + 0.60 * snow) {
                vec2 dm = vec2((fract(a) - 0.5 - (r2 - 0.5) * 0.6) * cw, (fract(v) - 0.5) * period);
                float rad = max(0.012, pxM * 0.9);
                float thin = clamp(0.012 / pxM, 0.6, 1.0);
                float al = smoothstep(rad, rad * 0.35, length(dm)) * thin * 0.85 * fade;
                lit = mix(lit, flakeCol, al);
            }
        }
    }
    // far away the drops merge into a mist (darker than what it hides: rain never lightens the sky)
    float mist = 1.0 - exp(-min(z, 300.0) * (0.008 * rain * rain + 0.012 * snow * snow));
    vec3 mistCol = mix(vec3(l), lit, 0.35) * 0.85 + vec3(0.004, 0.005, 0.006);
    return mix(lit, mistCol, mist);
}

// One held bolt (a photo of the strike, not a flicker) on a ring 400 blocks round the camera, in the world direction the
// camera faced when Lightning went up; its bends come from the weather seed. The scene takes a cool flash.
vec3 lightning(vec3 lit, float z, vec2 uv, vec2 res, float amt, float seed) {
    vec3 w = worldRay(uv);
    float horiz = max(length(w.xy), 1e-4);
    float R = 400.0;
    vec3 flash = vec3(0.80, 0.88, 1.0);
    if (z < SKY_Z * 0.5) lit += lit * 0.55 * amt * flash;   // the scene takes the flash; a bright sky would only clip
    if (z < R / horiz * 0.9) return lit;
    float h = R * w.z / horiz;
    float top = 320.0;
    if (h > top || h < -20.0) return lit;
    float dphi = atan(w.y, w.x) - W3.z;
    dphi -= 6.2831853 * floor(dphi / 6.2831853 + 0.5);
    float sway = (fbm(vec2(h * 0.010, seed * 3.1)) - 0.5) * 170.0 + (fbm(vec2(h * 0.07, seed * 7.7)) - 0.5) * 30.0;
    float dx = dphi * R - sway;
    float pxM = R / horiz * 2.0 * Cam.y / res.y;
    float cq = dx / (0.9 * pxM + 0.6);   // (a square, not pow: pow of a negative base is undefined in GLSL)
    float core = exp(-cq * cq);
    float glow = exp(-abs(dx) / 28.0) * 0.30 + exp(-abs(dx) / 120.0) * 0.12;
    float ends = smoothstep(top, top - 30.0, h);
    // one fork, down one side from part-way along
    float hb = top * (0.45 + 0.30 * hash2(vec2(seed * 13.0, 4.0)));
    float side = hash2(vec2(seed * 17.0, 9.0)) < 0.5 ? -1.0 : 1.0;
    float below = hb - h;
    float fork = 0.0;
    if (below > 0.0 && below < 110.0) {
        float swayB = (fbm(vec2(hb * 0.010, seed * 3.1)) - 0.5) * 170.0 + (fbm(vec2(hb * 0.07, seed * 7.7)) - 0.5) * 30.0;
        float bx = swayB + side * below * 0.55 + (fbm(vec2(h * 0.05, seed * 11.3)) - 0.5) * 30.0 * smoothstep(0.0, 40.0, below);
        float fdx = dphi * R - bx;
        float fq = fdx / (0.7 * pxM + 0.4);
        fork = exp(-fq * fq) * smoothstep(110.0, 50.0, below);
    }
    // the bolt is as bright as the picture can be; its glow shows against a dark sky and fades against a bright one
    float k = ends * amt;
    lit = mix(lit, vec3(1.0), clamp(core + fork * 0.85, 0.0, 1.0) * k);
    return lit + flash * glow * 1.2 * k * clamp(1.0 - lum(lit) * 1.4, 0.0, 1.0);
}

vec3 weather(vec3 lit, float z, vec2 uv, vec2 res) {
    float seed = W1.w, clock = W3.y;
    if (W3.x > 0.001) lit = stormClouds(lit, z, uv, W3.x, seed, clock);
    float fog = fogShare(z);
    if (fog > 0.0) lit = mix(lit, fogColour(), fog);
    if (W2.x > 0.001 || W2.y > 0.001) lit = precipitation(lit, z, uv, res, W2.x, W2.y, W2.z, seed, clock);
    if (W2.w > 0.001) lit = lightning(lit, z, uv, res, W2.w, seed);
    return lit;
}

void main() {
    vec4 src = texture(MainSampler, texCoord);
    if (W3.w < 0.5) {
        fragColor = src;
        return;
    }
    vec2 res = vec2(textureSize(MainSampler, 0));
    vec3 lit = weather(toLinear(src.rgb), viewZ(texCoord), texCoord, res);
    fragColor = vec4(toDisplay(lit), src.a);
}
