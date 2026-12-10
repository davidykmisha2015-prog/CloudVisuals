#version 150

uniform float GameTime;
uniform vec4 ColorModulator;

in vec3 vViewPos;
in vec3 vNormal;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

float ported_sat(float v) {
    return clamp(v, 0.0, 1.0);
}

float ported_hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(443.8975, 397.2973, 491.1871));
    p3 += dot(p3, p3.yzx + 19.1919);
    return fract((p3.x + p3.y) * p3.z);
}

float ported_noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = ported_hash21(i);
    float b = ported_hash21(i + vec2(1.0, 0.0));
    float c = ported_hash21(i + vec2(0.0, 1.0));
    float d = ported_hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float ported_fbm2_fast(vec2 p) {
    return ported_noise2(p) * 0.6667 + ported_noise2(p * 2.071 + vec2(4.17, 7.91)) * 0.3333;
}

vec3 ported_hueShift(vec3 c, float r) {
    vec3 k = vec3(0.57735026919);
    float cs = cos(r);
    float sn = sin(r);
    return c * cs + cross(k, c) * sn + k * dot(k, c) * (1.0 - cs);
}

vec3 ported_tone(vec3 c) {
    float m = max(max(c.r, c.g), c.b);
    return clamp(c / (1.0 + m * 0.28), 0.0, 1.0);
}

float ported_pulse(float x, float w) {
    float d = abs(fract(x) - 0.5);
    return 1.0 - smoothstep(0.0, w, d);
}

void main() {
    float pass = floor(vUv.y);
    if (pass >= 2.5 || vColor.a <= 0.002) {
        discard;
    }

    float lane = fract(vUv.y);
    float phase = fract(vUv.x);
    float time = GameTime;

    vec3 n = normalize(vNormal);
    vec3 eye = normalize(-vViewPos);
    vec3 accent = max(vColor.rgb, vec3(0.01));
    vec3 neon = ported_hueShift(accent, sin(time * 31.0 + phase * 6.2831853) * 0.030);
    float sweep = ported_pulse(phase - time * 7.0, 0.075);

    vec3 color = vec3(0.0);
    float alpha = vColor.a;

    if (pass < 0.5) {
        // Only the frosted glass pass needs FBM frost & bump perturbation
        vec2 flow = vec2(phase * 9.0 + time * 4.8, lane * 7.5 - time * 3.2);
        float frost = ported_fbm2_fast(flow);
        float frostFine = ported_noise2(flow * 2.45 + vec2(11.7, 5.2));
        float bumpX = ported_noise2(flow * 1.36 + vec2(2.047, -3.0)) - frost;
        float bumpY = ported_noise2(flow * 1.36 + vec2(2.0, -2.953)) - frost;
        vec3 dpx = dFdx(vViewPos);
        vec3 dpy = dFdy(vViewPos);
        vec3 screenX = dpx * inversesqrt(max(dot(dpx, dpx), 1e-10));
        vec3 screenY = dpy * inversesqrt(max(dot(dpy, dpy), 1e-10));
        n = normalize(n + (screenX * bumpX + screenY * bumpY) * (0.95 + (1.0 - lane) * 0.55));

        float ndv = ported_sat(abs(dot(n, eye)));
        float oneMinusNdv = 1.0 - ndv;
        float fresnel = oneMinusNdv * oneMinusNdv * oneMinusNdv * sqrt(oneMinusNdv);
        float softFresnel = oneMinusNdv * sqrt(oneMinusNdv);
        float sparkle = pow(ported_sat(frostFine), 7.0);

        float rim = smoothstep(0.58, 1.0, lane);
        float topHot = exp(-(lane * 3.05) * (lane * 3.05));
        float topBand = exp(-((lane - 0.125) * 8.25) * ((lane - 0.125) * 8.25));
        float tipPresence = 0.46 + 0.54 * smoothstep(0.0, 0.18, lane);
        float outerFade = 1.0 - smoothstep(0.992, 1.0, lane);
        float grain = smoothstep(0.34, 1.0, frost) * 0.17 + smoothstep(0.43, 1.0, frostFine) * 0.125;

        vec3 base = vec3(0.0042, 0.0040, 0.0068);
        vec3 mica = vec3(0.0105, 0.0084, 0.0148) * frost + vec3(0.0068, 0.0052, 0.0118) * frostFine;
        vec3 reflection = mix(vec3(0.020, 0.022, 0.034), neon, 0.38) * (fresnel * 1.55 + softFresnel * 0.28);
        vec3 caustic = neon * (grain * 0.58 + rim * 0.115 + sweep * 0.055 + sparkle * 0.52);
        vec3 topLight = neon * (topHot * 0.185 + topBand * 0.145);
        color = base + mica + reflection + caustic + topLight + accent * (0.020 + rim * 0.045);
        alpha *= ported_sat((0.515 + fresnel * 0.315 + softFresnel * 0.080 + rim * 0.165 + topHot * 0.175 + topBand * 0.120 + grain * 0.135) * tipPresence * outerFade);
    } else if (pass < 1.5) {
        float ndv = ported_sat(abs(dot(n, eye)));
        float oneMinusNdv = 1.0 - ndv;
        float fresnel = oneMinusNdv * oneMinusNdv * oneMinusNdv * sqrt(oneMinusNdv);

        float core = exp(-((lane - 0.80) * 6.35) * ((lane - 0.80) * 6.35));
        float body = exp(-((lane - 0.62) * 2.05) * ((lane - 0.62) * 2.05));
        float feather = smoothstep(0.025, 0.155, lane) * (1.0 - smoothstep(0.986, 1.0, lane));
        float hot = smoothstep(0.42, 0.96, lane);
        vec3 splitA = ported_hueShift(neon, -0.035);
        vec3 splitB = ported_hueShift(neon, 0.045);
        color = mix(splitA, splitB, 0.5 + 0.5 * sin(phase * 19.0 + time * 34.0));
        color *= 1.05 + body * 0.62 + core * 1.70 + hot * 0.76 + fresnel * 0.70 + sweep * 0.32;
        color += vec3(1.0, 0.90, 1.0) * core * 0.42 + accent * body * 0.22;
        alpha *= ported_sat(feather * (0.46 + body * 0.42 + core * 0.74 + hot * 0.24 + sweep * 0.18));
    } else {
        float ndv = ported_sat(abs(dot(n, eye)));
        float oneMinusNdv = 1.0 - ndv;
        float fresnel = oneMinusNdv * oneMinusNdv * oneMinusNdv * sqrt(oneMinusNdv);

        float core = exp(-lane * 5.20);
        float decay = exp(-lane * 2.92);
        float corona = exp(-(lane * 1.72) * (lane * 1.72));
        float haze = exp(-lane * 0.82);
        float edgeFade = 1.0 - smoothstep(0.960, 1.0, lane);
        float pulseGlow = 0.78 + 0.22 * sin(time * 42.0 + phase * 6.2831853);
        color = neon * (core * 2.55 + decay * 1.35 + corona * 0.74 + haze * 0.26 + fresnel * 0.34 + sweep * 0.26);
        color += accent * (core * 0.58 + decay * 0.34 + corona * 0.22) + vec3(1.0, 0.88, 1.0) * core * 0.42;
        alpha *= ported_sat((core * pulseGlow * 1.16 + decay * 0.38 + corona * 0.22 + haze * 0.08 + sweep * 0.12) * edgeFade);
    }

    vec4 outColor = vec4(ported_tone(color), ported_sat(alpha)) * ColorModulator;
    if (outColor.a <= 0.001) {
        discard;
    }
    fragColor = outColor;
}
