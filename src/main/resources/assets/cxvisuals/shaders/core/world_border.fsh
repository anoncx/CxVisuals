#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform Border {
    mat4 Unproject;
    vec4 Box;
    vec4 Lens;
    vec4 Body;
    vec4 Anchor;
    vec4 Styles;
    vec4 First;
    vec4 Second;
    vec4 Tint;
};

uniform sampler2D DepthSampler;

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float TAU = 6.2831853;
const float PERIOD = 64.0;
const float CHEST = 0.9;
const float DOT_SPACING = 0.5;
const float DOT_RADIUS = 0.045;
const float SEAM_SPACING = 4.0;

struct Surface {
    vec2 wall;
    vec2 footprint;
    float height;
    float lateral;
    float contact;
    float fade;
    float nearby;
    float time;
};

float wave(float along, float cycles, float shift) {
    return sin(along * TAU * cycles / PERIOD + shift);
}

float hash(vec2 cell) {
    return fract(sin(dot(mod(cell, PERIOD / DOT_SPACING), vec2(127.1, 311.7))) * 43758.5453);
}

float fine(float footprint, float size) {
    return 1.0 - smoothstep(0.15, 0.45, footprint / size);
}

vec4 dots(Surface s) {
    vec2 cell = s.wall / DOT_SPACING;
    vec2 local = (fract(cell) - 0.5) * DOT_SPACING;
    float soft = max(length(s.footprint) * 0.7, 1.0e-4);
    float sharp = 1.0 - smoothstep(DOT_RADIUS - soft, DOT_RADIUS + soft, length(local));
    float average = 3.14159 * DOT_RADIUS * DOT_RADIUS / (DOT_SPACING * DOT_SPACING);
    float cover = mix(average, sharp, fine(max(s.footprint.x, s.footprint.y), DOT_SPACING));
    float seed = hash(floor(cell));
    float shimmer = 0.7 + 0.3 * sin(s.time * 1.6 + seed * TAU);
    float core = exp(-s.lateral * s.lateral / 36.0);
    vec3 tone = seed > 0.97 ? Second.rgb : First.rgb;
    return vec4(tone * (1.0 + core * 0.5), cover * shimmer * s.fade * (0.2 + 0.8 * core));
}

vec4 glass(Surface s) {
    float rise = 1.0 - smoothstep(-1.0, 6.0, s.height);
    float sheen = pow(0.5 + 0.5 * wave(s.wall.x, 4.0, -s.time * 0.5), 6.0);
    float apart = abs(fract(s.wall.x / SEAM_SPACING + 0.5) - 0.5) * SEAM_SPACING;
    float seam = 1.0 - smoothstep(0.015, 0.015 + max(s.footprint.x, 1.0e-4) * 1.5, apart);
    seam *= fine(s.footprint.x, SEAM_SPACING * 0.5) * (1.0 - smoothstep(0.0, 3.0, s.height));
    vec3 tone = mix(vec3(0.86, 0.91, 1.0), First.rgb, 0.35);
    float alpha = (0.1 + 0.14 * sheen) * rise + 0.12 * seam + 0.85 * s.contact;
    return vec4(tone, alpha * s.fade);
}

vec4 aurora(Surface s) {
    float swell = 0.5 + 0.5 * wave(s.wall.x, 4.0, s.time * 0.9) * wave(s.wall.x, 1.0, -s.time * 0.35);
    float tall = 2.5 + swell * 6.0;
    float curtain = exp(-max(s.height + 1.5, 0.0) / tall * 2.0) * smoothstep(-4.0, -1.5, s.height);
    float rays = mix(1.0, 0.75 + 0.25 * wave(s.wall.x, 32.0, s.time * 1.4), fine(s.footprint.x, 2.0));
    float hue = 0.5 + 0.5 * wave(s.wall.x, 2.0, s.time * 0.4 + s.height * 0.15);
    vec3 tone = mix(First.rgb, Second.rgb, hue) * 1.8;
    float alpha = curtain * (0.3 + 0.45 * swell) * rays + s.contact * 0.4;
    return vec4(tone, alpha * s.fade);
}

vec4 edge(Surface s) {
    float pulse = pow(0.5 + 0.5 * wave(s.wall.x, 2.0, -s.time * 1.2), 24.0);
    float haze = exp(-max(s.height + 0.5, 0.0) / 1.6) * smoothstep(-3.0, -0.5, s.height) * s.nearby;
    vec3 tone = mix(vec3(1.0), First.rgb, 0.4);
    float alpha = s.contact * (0.65 + 0.35 * pulse) + haze * 0.16;
    return vec4(tone, alpha * s.fade);
}

vec4 shade(int style, Surface s) {
    vec4 color = vec4(0.0);
    if (style == 1) {
        color = dots(s);
    } else if (style == 2) {
        color = glass(s);
    } else if (style == 3) {
        color = aurora(s);
    } else if (style == 4) {
        color = edge(s);
    }
    vec3 tone = mix(color.rgb, Tint.rgb * max(1.0, length(color.rgb) * 0.577), Tint.a * 0.75);
    return vec4(tone * color.a, color.a);
}

void crossX(float plane, vec3 ray, inout float nearest, inout float along, inout float across) {
    float travel = plane / ray.x;
    float side = travel * ray.z;
    if (travel > 0.0 && travel < nearest && side >= Box.y && side <= Box.w) {
        nearest = travel;
        along = side + Anchor.z;
        across = side - Body.z;
    }
}

void crossZ(float plane, vec3 ray, inout float nearest, inout float along, inout float across) {
    float travel = plane / ray.z;
    float side = travel * ray.x;
    if (travel > 0.0 && travel < nearest && side >= Box.x && side <= Box.z) {
        nearest = travel;
        along = side + Anchor.x;
        across = side - Body.x;
    }
}

void main() {
    float depth = texelFetch(DepthSampler, ivec2(gl_FragCoord.xy), 0).r;
    vec4 point = Unproject * vec4(texCoord * 2.0 - 1.0, depth * Lens.x + Lens.y, 1.0);
    vec3 scene = point.xyz / point.w;
    float range = length(scene);
    vec3 ray = scene / range;

    float nearest = range;
    float along = 0.0;
    float across = 0.0;
    if (abs(ray.x) > 1.0e-5) {
        crossX(Box.x, ray, nearest, along, across);
        crossX(Box.z, ray, nearest, along, across);
    }
    if (abs(ray.z) > 1.0e-5) {
        crossZ(Box.y, ray, nearest, along, across);
        crossZ(Box.w, ray, nearest, along, across);
    }
    bool hit = nearest < range;

    vec3 at = ray * nearest;
    float span = length(at - Body.xyz - vec3(0.0, CHEST, 0.0));
    Surface s;
    s.wall = vec2(along, at.y + Anchor.y);
    s.footprint = fwidth(s.wall);
    s.height = at.y - Body.y;
    s.lateral = length(vec2(across, s.height - CHEST));
    s.contact = exp(-(range - nearest) / max(0.08, nearest * Lens.z * 2.0));
    s.fade = 1.0 - smoothstep(Body.w * 0.5, Body.w, span);
    s.nearby = 1.0 - smoothstep(2.0, 8.0, span);
    s.time = Lens.w;

    vec4 color = shade(int(Styles.x), s) * Styles.z;
    if (Styles.z < 1.0) {
        color += shade(int(Styles.y), s) * (1.0 - Styles.z);
    }
    color *= Anchor.w;
    if (!hit || color.a <= 0.0) {
        discard;
    }
    fragColor = vec4(color.rgb, min(color.a, 1.0));
}
