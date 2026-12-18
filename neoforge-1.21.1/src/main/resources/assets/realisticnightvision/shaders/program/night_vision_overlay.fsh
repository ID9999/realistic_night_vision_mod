#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D SceneSampler;
uniform sampler2D MonoMaskSampler;
uniform sampler2D BinoMaskSampler;
uniform sampler2D RpnvgMaskSampler;
uniform sampler2D ThreeCircleMaskSampler;
uniform sampler2D OverlaySampler;
uniform sampler2D DarknessSampler;  // per-pixel environmental darkness for the area around the tubes
uniform float maskMode;
uniform vec4 shaderMaskBounds;
uniform vec4 overlayBounds;

in vec2 texCoord;
out vec4 fragColor;

vec2 overlayUv(vec2 screenUv) {
    return (screenUv - shaderMaskBounds.xy) / shaderMaskBounds.zw;
}

vec4 visibleOverlay(vec2 screenUv) {
    vec2 uv = (screenUv - overlayBounds.xy) / overlayBounds.zw;
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
        return vec4(0.0);
    }
    return texture(OverlaySampler, uv);
}

float textureMask(vec2 uv) {
    if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) {
        return 0.0;
    }

    if (maskMode < 1.5) {
        return texture(MonoMaskSampler, uv).a;
    }
    if (maskMode < 2.5) {
        return texture(BinoMaskSampler, uv).a;
    }
    if (maskMode < 3.5) {
        return texture(RpnvgMaskSampler, uv).a;
    }
    return texture(ThreeCircleMaskSampler, uv).a;
}

// IR beams use a bluish green (0,255,110; blue ~0.43 of green, almost no red), unlike visible green lasers (blue ~0).
// The tubes show it like any green laser, but around the tubes the eye sees the plain scene, where it must not appear.
float isInfraredBeam(vec3 c) {
    float blueRatio = c.b / max(c.g, 0.001);
    return step(0.05, c.g) * step(c.r, c.g * 0.25) * step(0.25, blueRatio) * step(blueRatio, 0.65);
}

// What a pixel has on top of its surroundings looks like the IR beam: its soft edges and the shader pack's bloom
// around it are a mix of beam and background, so the beam is recognised by what it adds, not by the plain colour.
float addsInfrared(vec3 added) {
    float blueRatio = added.b / max(added.g, 0.001);
    return smoothstep(0.003, 0.012, added.g) * step(added.r, added.g * 0.6)
        * smoothstep(0.06, 0.14, blueRatio) * (1.0 - smoothstep(0.9, 1.1, blueRatio));
}

// The scene with the darkness applied (channels: see result() in night_vision_darkness.fsh). Lamp light far away: the
// pixel without its night fog (bluish; surfaces lit by lamps are warmer), raised to make up for it.
vec3 darken(vec3 c, vec3 d) {
    float warm = smoothstep(0.8, 1.02, c.r / max(c.b, 0.004));
    vec3 lampLight = max(c - vec3(0.72, 0.86, 1.0) * c.b * 0.65, 0.0) * 1.8 * warm;
    return c * d.r * (1.0 + d.g) + lampLight * d.b;
}
// The plain scene (with its environmental darkness applied) with IR beams painted over by their surroundings.
// The darkness is taken from the surroundings too: it is worked out from depth, and at a beam pixel that is the
// beam's own position in mid-air, which would leave a dark line behind.
vec3 sceneWithoutInfrared(vec2 uv) {
    vec3 c = texture(SceneSampler, uv).rgb;
    vec3 darkness = texture(DarknessSampler, uv).rgb;
    vec2 texel = 1.0 / vec2(textureSize(SceneSampler, 0));
    vec3 sum = vec3(0.0);
    vec3 darkenedSum = vec3(0.0);
    float count = 0.0;
    for (int i = 0; i < 16; i++) {
        float angle = float(i) * 0.785398 + (i < 8 ? 0.0 : 0.392699);
        float dist = i < 8 ? 5.0 : 10.0;
        vec2 at = uv + vec2(cos(angle), sin(angle)) * dist * texel;
        vec3 around = texture(SceneSampler, at).rgb;
        // Leave out samples that are beam themselves (the line crosses the ring in two places).
        float keep = 1.0 - isInfraredBeam(around);
        sum += around * keep;
        darkenedSum += darken(around, texture(DarknessSampler, at).rgb) * keep;
        count += keep;
    }
    if (count < 0.5) {
        return darken(c, darkness);
    }
    float beam = max(isInfraredBeam(c), addsInfrared(c - sum / count));
    return mix(darken(c, darkness), darkenedSum / count, beam);
}

void main() {
    vec3 processedColor = texture(DiffuseSampler, texCoord).rgb;

    vec3 baseColor = processedColor;
    if (maskMode >= 0.5) {
        float combined = smoothstep(0.01, 0.99, textureMask(overlayUv(texCoord)));
        // The plain scene only where it is seen (not within the tubes).
        if (combined < 1.0) {
            baseColor = mix(sceneWithoutInfrared(texCoord), processedColor, combined);
        }
    }

    vec4 overlayColor = visibleOverlay(texCoord);
    fragColor = vec4(mix(baseColor, overlayColor.rgb, overlayColor.a), 1.0);
}
