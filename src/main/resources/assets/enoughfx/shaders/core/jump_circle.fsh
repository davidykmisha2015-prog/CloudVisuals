#version 150

uniform float GameTime;
uniform vec4 ColorModulator;

in vec3 vViewPos;
in vec3 vNormal;
in vec2 vUv;
in vec4 vColor;
in vec4 vClip;

out vec4 fragColor;

float ported_sat(float v) {
    return clamp(v, 0.0, 1.0);
}

float ported_hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.45);
    return fract(p.x * p.y);
}

float ported_vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(ported_hash21(i),                  ported_hash21(i + vec2(1.0, 0.0)), u.x),
        mix(ported_hash21(i + vec2(0.0, 1.0)), ported_hash21(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

float ported_fbm_fast(vec2 p) {
    mat2 rot = mat2(0.866, -0.5, 0.5, 0.866);
    float v = ported_vnoise(p) * 0.65;
    p = rot * p * 2.05 + vec2(11.31, 7.43);
    v += ported_vnoise(p) * 0.35;
    return v;
}

vec3 ported_tone(vec3 c) {
    float m = max(max(c.r, c.g), c.b);
    return c / (1.0 + m * 0.52);
}

mat2 ported_rotMat(float a) {
    float s = sin(a);
    float c = cos(a);
    return mat2(c, -s, s, c);
}

void main() {
    vec2 localUv = vUv * 2.0 - 1.0;
    float rSq = dot(localUv, localUv);
    float life = ported_sat(vColor.a);
    // Early discard for corners of the quad & dead rings before any noise/exp math
    if (rSq > 1.0816 || life <= 0.004) {
        discard;
    }

    float r = sqrt(rSq);
    float t = GameTime * 220.0;
    float lifeEase = life * life * (3.0 - 2.0 * life);
    float decay = 1.0 - life;

    float stablePhase = smoothstep(0.45, 0.92, life);
    float dyingPhase = 1.0 - smoothstep(0.05, 0.50, life);
    float deepDeath = 1.0 - smoothstep(0.0, 0.20, life);

    float radius = 0.62;
    float thickPulse = 1.0 + 0.085 * sin(t * 0.18);
    float thickness = mix(0.018, 0.058, lifeEase) * thickPulse;

    float rd = r - radius;
    float sdf = abs(rd) - thickness;
    float aaW = max(fwidth(r), 0.0008) * 1.25;
    float ringMask = 1.0 - smoothstep(-aaW, aaW, sdf);
    float outsideMask = 1.0 - ringMask;

    float rd22 = rd * 22.0;
    float rd8 = rd * 8.0;
    float ringCore = exp(-(rd22 * rd22));
    float ringGlow = exp(-(rd8 * rd8));

    float outsideD = max(sdf, 0.0);
    float bloomTight = exp(-outsideD * 7.5 * sqrt(outsideD * 7.5 + 0.0001)) * outsideMask;
    float bloomWide = exp(-outsideD * 4.2) * outsideMask;

    float visibility = 1.0 - smoothstep(0.82, 1.04, r);
    bloomTight *= visibility;
    bloomWide *= visibility;

    // Early discard for inner empty center with negligible alpha
    if ((ringMask + ringCore + bloomWide) < 0.002) {
        discard;
    }

    vec2 dir = localUv / max(r, 1e-4);
    float ang = atan(dir.y, dir.x);

    mat2 R1 = ported_rotMat(t * 0.05);
    mat2 R2 = ported_rotMat(-t * 0.085);
    vec2 dir1 = R1 * dir;
    vec2 dir2 = R2 * dir;

    float rayN1 = ported_fbm_fast(dir1 * 4.0);
    float rayN2 = ported_vnoise(dir2 * 7.5 + vec2(5.31, -2.18));
    float rayMix = ported_sat(rayN1 * 0.65 + rayN2 * 0.35);
    float rays = smoothstep(0.30, 0.85, rayMix) * bloomWide * lifeEase * 0.85;

    float sweepA = ported_sat(0.5 + 0.5 * sin(ang * 4.0 + t * 0.38 + sin(t * 0.10) * 0.6));
    float sweepB = ported_sat(0.5 + 0.5 * sin(ang * 7.0 - t * 0.27));
    float sweep = (smoothstep(0.55, 1.0, sweepA) + smoothstep(0.65, 1.0, sweepB) * 0.65) * ringCore * stablePhase;

    float twinkle = 0.0;
    if (ringCore > 0.02 && stablePhase > 0.01) {
        float twN1 = ported_vnoise(dir1 * 14.0 + vec2(t * 0.14, 0.0));
        float twN2 = ported_vnoise(dir2 * 22.0 + vec2(0.0, t * 0.18));
        twinkle = smoothstep(0.55, 0.95, twN1 * 0.6 + twN2 * 0.5) * ringCore * stablePhase;
    }

    float distortStrength = 0.10 * lifeEase;
    vec2 baseOffset = dir * distortStrength * ringGlow;
    vec2 baseField = localUv * 3.0 + vec2(t * 0.040, -t * 0.025);
    float fieldR = ported_vnoise(baseField + baseOffset * 3.9);
    float fieldG = ported_vnoise(baseField * 1.07 + baseOffset * 2.85 + vec2(5.31, -2.18));
    float fieldB = ported_vnoise(baseField * 0.93 + baseOffset * 1.65 + vec2(-3.27, 4.62));
    vec3 swirl = vec3(fieldR, fieldG, fieldB);
    float swirlMid = (fieldR + fieldG + fieldB) * 0.3333333;
    float chroma = ported_sat(length(swirl - vec3(swirlMid)) * 1.65);

    vec3 themeBase = max(vColor.rgb, vec3(0.06));
    float themeLum = dot(themeBase, vec3(0.299, 0.587, 0.114));
    vec3 themeHot = mix(vec3(themeLum), themeBase, 1.20) + themeBase * 0.12;
    vec3 themeSoft = mix(themeBase, vec3(1.0), 0.20);

    vec3 ringPaint = themeSoft * (0.82 + swirlMid * 0.22);
    vec3 ringHot = themeHot * (1.00 + swirlMid * 0.18);
    vec3 ringColor = mix(ringPaint, ringHot, ringCore);
    vec3 haloColor = themeSoft * 0.55 + themeHot * 0.18;
    vec3 rayColor = themeHot * (0.70 + chroma * 0.35);

    vec3 color = ringColor * ringMask * 0.40
               + ringHot * ringCore * 0.28
               + ringHot * sweep * 0.32
               + ringHot * twinkle * 0.42
               + haloColor * bloomTight * 0.20
               + haloColor * bloomWide * 0.13
               + rayColor * rays * 0.34
               + swirl * ringGlow * 0.05
               + vec3(chroma * 0.20, chroma * 0.06, chroma * 0.18) * ringCore;

    color = ported_tone(color);

    // Only compute dissolve/crack/ember FBM noise while the ring is actually fading out
    float dissolve = 1.0;
    float crackMask = 1.0;
    float emberShimmer = 1.0;
    if (dyingPhase > 0.001) {
        float dBand1 = ported_fbm_fast(localUv * 3.4 + vec2(t * 0.038, -t * 0.022));
        float dBand2 = ported_vnoise(localUv * 6.8 + vec2(-t * 0.045, t * 0.030));
        float dCombo = mix(dBand1, dBand2, 0.40);
        float dissolveAmount = smoothstep(0.0, 0.85, dyingPhase);
        float dThr = mix(-0.05, 0.65, dissolveAmount);
        dissolve = mix(1.0, smoothstep(dThr - 0.35, dThr + 0.12, dCombo), dissolveAmount);

        float crackBand = ported_vnoise(dir1 * 2.6 + vec2(t * 0.025, decay * 1.4));
        float crackInfluence = smoothstep(0.20, 0.85, dyingPhase) * 0.85;
        crackMask = mix(1.0, smoothstep(0.20, 0.70, crackBand + 0.18), crackInfluence);

        if (deepDeath > 0.001) {
            emberShimmer = mix(1.0, 0.55 + ported_vnoise(dir2 * 6.0 + vec2(t * 0.10, 0.0)) * 0.65, deepDeath);
        }
    }

    float ringAlpha = ringMask * 0.42 + ringCore * 0.30 + sweep * 0.18 + twinkle * 0.30;
    float haloAlpha = bloomTight * 0.16 + bloomWide * 0.18;
    float rayAlpha = rays * 0.30;

    float alpha = ported_sat(ringAlpha + haloAlpha + rayAlpha) * lifeEase * visibility * dissolve * crackMask * emberShimmer;

    if (alpha <= 0.003) discard;

    fragColor = vec4(color, alpha) * ColorModulator;
}
