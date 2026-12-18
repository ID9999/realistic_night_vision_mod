#version 150

// Applies the per-pixel environmental darkness to the whole frame (used while a shader pack is active,
// because shader packs ignore the vanilla lightmap that normally carries the darkness).

uniform sampler2D DiffuseSampler;
uniform sampler2D DarknessSampler;

in vec2 texCoord;
out vec4 fragColor;

// The scene with the darkness applied (channels: see result() in night_vision_darkness.fsh). Lamp light far away: the
// pixel without its night fog (bluish; surfaces lit by lamps are warmer), raised to make up for it.
vec3 darken(vec3 c, vec3 d) {
    float warm = smoothstep(0.8, 1.02, c.r / max(c.b, 0.004));
    vec3 lampLight = max(c - vec3(0.72, 0.86, 1.0) * c.b * 0.65, 0.0) * 1.8 * warm;
    return c * d.r * (1.0 + d.g) + lampLight * d.b;
}
void main() {
    fragColor = vec4(darken(texture(DiffuseSampler, texCoord).rgb, texture(DarknessSampler, texCoord).rgb), 1.0);
}
