#version 150

uniform sampler2D Sampler0;
flat in vec3 eye;
in vec3 plane;
flat in float seconds;
flat in float activity;
flat in int kind;
flat in vec3 tint;
flat in vec2 centerUV;
flat in vec2 tileSize;
out vec4 fragColor;

const float TAU = 6.28318530718;
const float SIDE = 4.46;
const float FLOOR = -5.;
const float LEVEL = 4.;
const float ROOF = 2.5;
const float CUT = 6.92;

vec3 medium(vec2 uv) {
    vec4 sampleColor = textureLod(Sampler0, centerUV + (uv - .5) * tileSize, 0.);
    return tint * mix(vec3(.9), sampleColor.rgb, smoothstep(.0, .31, sampleColor.a));
}

// 两类罐共用直壁，气罐还需沿两条对角线裁去四角
vec2 chamber(vec3 rd) {
    vec3 dir = mix(vec3(.00001), rd, greaterThan(abs(rd), vec3(.00001)));
    vec3 a = (vec3(-SIDE, FLOOR, -SIDE) - plane) / dir;
    vec3 b = (vec3(SIDE, kind == 3 ? ROOF : LEVEL, SIDE) - plane) / dir;
    vec3 lo = min(a, b), hi = max(a, b);
    vec2 span = vec2(max(max(lo.x, lo.y), lo.z), min(min(hi.x, hi.y), hi.z));
    if (kind == 3 && span.x < span.y) {
        vec2 q = vec2(plane.x + plane.z, plane.x - plane.z);
        vec2 v = vec2(rd.x + rd.z, rd.x - rd.z);
        v = mix(vec2(.00001), v, greaterThan(abs(v), vec2(.00001)));
        vec2 left = (-CUT - q) / v, right = (CUT - q) / v;
        vec2 low = min(left, right), high = max(left, right);
        span = vec2(max(span.x, max(low.x, low.y)), min(span.y, min(high.x, high.y)));
    }
    return span;
}

vec4 hash4(vec4 p) {
    p = fract(p * .1031);
    p *= p + 33.33;
    return fract((p + p) * p);
}

float mist(vec3 p) {
    vec3 f = fract(p);
    f = f * f * (3. - 2. * f);
    vec4 n = dot(floor(p), vec3(1., 57., 113.)) + vec4(0., 1., 57., 58.);
    vec4 v = mix(hash4(n), hash4(n + 113.), f.z);
    return mix(mix(v.x, v.y, f.x), mix(v.z, v.w, f.x), f.y);
}

vec4 gas(vec3 rd, vec2 span) {
    // 沿实际穿过八角柱的光程合成雾层，粗细两层密度场随气流错动
    float stepLen = (span.y - span.x) / 12.;
    vec3 p = plane + rd * (span.x + .5 * stepLen);
    vec3 base = medium(.5 + vec2(p.x + p.z, -p.y) / 16.);
    base = mix(base, sqrt(base), .36);
    float phase = seconds * TAU / 24.;
    vec2 drift = vec2(cos(phase), sin(phase));
    vec2 drawFlow = activity * vec2(cos(phase * 9.), sin(phase * 9.));
    vec4 sum = vec4(0.);
    for (int i = 0; i < 12; ++i, p += rd * stepLen) {
        float h = (p.y - FLOOR) / (ROOF - FLOOR);
        float yaw = .17 * p.y + phase;
        mat2 flow = mat2(cos(yaw), sin(yaw), -sin(yaw), cos(yaw));
        float plume = activity * exp(-.23 * dot(p.xz, p.xz));
        vec3 q = vec3(flow * (p.xz * .45 + drawFlow * (.3 + h)) + drift,
                      p.y * .58 + sin(phase - p.x * .35) + drawFlow.y * .44);
        float eddy = mist(q);
        float thread = mist(q * 2.72 + eddy * 1.81 + vec3(-drift.yx, drift.x));
        float cloud = smoothstep(.24, .79, .69 * eddy + .31 * thread);
        float density = (.045 + .38 * cloud * cloud + plume * (.24 + .6 * cloud)) * (.73 + .46 * h);
        float alpha = 1. - exp(-density * stepLen);
        float scatter = .69 + .21 * h + .18 * thread + plume * .46 + .12 * activity;
        vec3 color = mix(base * scatter, vec3(.97), cloud * (.12 + .19 * h));
        sum += (1. - sum.a) * vec4(color * alpha, alpha);
        if (sum.a > .982) break;
    }
    return vec4(sum.rgb / max(.001, sum.a), sum.a);
}

vec3 bubbles(vec3 rd, vec2 span, vec3 color) {
    // 罐体始终充满，微气泡只在两块端板之间运动
    for (int i = 0; i < 7; ++i) {
        float id = float(i);
        float rise = fract(seconds * (10. + mod(id, 4.)) / 120. + id * .381966);
        float angle = TAU * rise + id * 2.4;
        vec2 xz = 6.9 * (fract(vec2(.37, .19) + id * vec2(.619, .389)) - .5);
        xz += (.19 + activity * .37) * vec2(sin(angle), cos(angle * 2.));
        vec3 c = vec3(xz.x, mix(FLOOR + .11, LEVEL - .08, rise), xz.y);
        float t = dot(c - plane, rd);
        if (t < span.x || t > span.y) continue;
        float radius = .056 + .046 * fract(.43 * id) + .064 * activity;
        vec3 delta = (plane + rd * t - c) / radius;
        float dist = dot(delta, delta);
        if (dist >= 1.) continue;
        float rim = smoothstep(.12, .8, dist) * (1. - smoothstep(.83, 1., dist));
        float shine = (.2 + .36 * max(0., delta.y)) * rim;
        color = mix(color * (.94 + .06 * dist), vec3(1.), shine * exp(-.096 * (t - span.x)));
    }
    return color;
}

vec4 liquid(vec3 rd, vec2 span) {
    float phase = seconds * TAU / 6.;
    vec3 hit = plane + rd * span.x;
    bool top = hit.y > LEVEL - .001;
    float depth = span.y - span.x;
    float h = clamp((hit.y - FLOOR) / (LEVEL - FLOOR), 0., 1.);
    bool sideX = abs(hit.x) > abs(hit.z);
    vec2 face = top ? hit.xz : vec2(sideX ? hit.z : hit.x, -hit.y);
    vec2 flow = sin(face * vec2(.97, .73) + vec2(phase, -phase) + .61 * sin(face.yx + phase));
    vec2 current = sin(face.yx * 1.86 + flow + vec2(-phase, phase) * 4.);
    flow += current * activity * .55;
    vec2 uv = .5 + (face + flow * .19) / 16.;
    vec3 base = medium(uv);
    vec3 exitPoint = plane + rd * span.y;
    vec2 farFace = top ? exitPoint.xz : vec2(sideX ? exitPoint.z : exitPoint.x, -exitPoint.y);
    vec3 transmitted = medium(.5 + (mix(face, farFace, .41) + flow * .48) / 16.);
    vec3 color = mix(base, transmitted, .21) * (.7 + .34 * h);
    vec2 ripple = sin(face * 2.66 + flow * 1.83 + phase);
    float caustic = exp(-5. * abs(ripple.x + ripple.y));
    color += sqrt(base) * (caustic * (.04 + .092 * (1. - h) + .18 * activity)
                          + activity * (.16 - .09 * h));
    if (!top) {
        float inset = SIDE - abs(face.x);
        float reflection = .11 * exp(-2.4 * abs(inset - .25 - flow.x * .06));
        color = mix(color, vec3(.96), reflection);
    }
    color = bubbles(rd, span, color);
    float opacity = mix(.63, .94, 1. - exp(-.27 * depth));
    return vec4(color, opacity * smoothstep(0., .16, depth));
}

void main() {
    vec3 rd = normalize(plane - eye);
    vec2 span = chamber(rd);
    if (span.y <= span.x) discard;
    fragColor = kind == 3 ? gas(rd, span) : liquid(rd, span);
}
