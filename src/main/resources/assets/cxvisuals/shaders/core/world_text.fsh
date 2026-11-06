#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 glyphUv;
layout(location = 2) flat in vec2 erode;

layout(location = 0) out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    float field = texture(Sampler0, glyphUv).a;
    float soft = max(length(vec2(dFdx(field), dFdy(field))) * 0.5, 1.0e-4);
    float coverage = smoothstep(0.5 - soft, 0.5 + soft, field);
    float alpha = coverage * vertexColor.a;
    if (erode.x > 0.0) {
        vec2 p = glyphUv * 512.0 * 0.07 + erode.y * 1.618;
        p += (vec2(vnoise(p * 1.9 + 3.1), vnoise(p * 1.9 + 7.7)) - 0.5) * 2.2;
        float n = vnoise(p) * 0.62 + vnoise(p * 2.3 + 11.0) * 0.38;
        n = clamp((n - 0.2) / 0.6, 0.0, 1.0);
        float front = erode.x * 1.25;
        alpha *= smoothstep(front - 0.25, front, n);
    }
    if (alpha < 0.004) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb, alpha);
}
