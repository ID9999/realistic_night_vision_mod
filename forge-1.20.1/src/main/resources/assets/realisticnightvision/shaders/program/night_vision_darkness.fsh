#version 150

// Per-pixel environmental darkness (brightness retention) for the naked-eye area around the tubes.
// Mirrors EnvironmentalDarkness.retention(), which darkens the lightmap when no goggles are worn.

uniform sampler2D DiffuseSampler;      // the frame itself, not darkened yet
uniform sampler2D MainDepthSampler;    // post-time main depth: only the hand is in it
uniform sampler2D SceneDepthSampler;   // world depth captured before the hand was drawn
uniform sampler2D LightVolumeSampler;  // r = block light, g = sky light; y-slices tiled 8 per row

uniform sampler2D FarLampSampler;      // r = strongest block light of each 4x4x4 blocks, far around the player
uniform vec3 FarLampOffset;            // camera position in that grid (cells)
uniform float FarLampReady;

uniform mat4 InvViewProj;
uniform vec3 CameraOffset;             // camera position relative to the volume origin
uniform float SkyBrightness;
uniform float MinRetention;
uniform float WellLit;
uniform float FarRetention;
uniform float HandRetention;
uniform float Enabled;
uniform vec4 HiddenBox;                // certainly inside the tubes: not seen
uniform float HandDetect;              // 0 under shader packs: their depth buffer still holds the whole scene
uniform sampler2D ThermalLensSampler;     // Point Blank's scope buffer (Iris): alpha > 0 where the scope view is shown
uniform sampler2D ThermalLensAltSampler;  // the same buffer's other (flipped) texture
uniform float ThermalLensActive;

in vec2 texCoord;
out vec4 fragColor;

const int SIZE_XZ = 96;
const int SIZE_Y = 64;
const int TILES_PER_ROW = 8;
// Towards the edge of the light volume, blend into the far value over this many blocks (no visible border).
const float EDGE_FADE_XZ = 20.0;
const float EDGE_FADE_Y = 10.0;

// Distant Horizons' far terrain: not in the scene depth, but in its own depth texture.
uniform sampler2D LodDepthSampler;
uniform vec4 LodRowY;         // rows of its inverse view projection (height, w)
uniform vec4 LodRowW;
uniform float LodTop;         // build height above the camera: above it are its clouds
uniform float LodZeroToOne;   // clip space depth is 0..1 instead of -1..1
uniform float LodDepthMode;   // 0 = none, 1 = empty is 1, 2 = empty is 0 (reversed depth)

bool isFarTerrain(vec2 uv) {
    if (LodDepthMode < 0.5) {
        return false;
    }
    float lod = texture(LodDepthSampler, uv).r;
    if (LodDepthMode > 1.5 ? lod <= 0.0 : lod >= 1.0) {
        return false;
    }
    vec4 clip = vec4(uv * 2.0 - 1.0, LodZeroToOne > 0.5 ? lod : lod * 2.0 - 1.0, 1.0);
    float w = dot(LodRowW, clip);
    return w == 0.0 || dot(LodRowY, clip) / w < LodTop;
}

float retentionFor(float blockLight, float skyLight) {
    // Lamp light opens the darkness up quickly, so the whole area a lamp lights shows; sky light more slowly.
    float b = clamp(clamp(blockLight / 15.0, 0.0, 1.0) / WellLit, 0.0, 1.0);
    float s = clamp(clamp(skyLight / 15.0, 0.0, 1.0) * clamp(SkyBrightness, 0.0, 1.0) / WellLit, 0.0, 1.0);
    float lit = max(1.0 - (1.0 - b) * (1.0 - b), s * s * (3.0 - 2.0 * s));
    return MinRetention + (1.0 - MinRetention) * lit;
}

// Lamp light far away (0-15), blended between the coarse cells.
float farLamp(vec3 offset) {
    if (FarLampReady < 0.5) {
        return 0.0;
    }
    vec3 q = FarLampOffset + offset / 4.0 - 0.5;
    ivec3 base = ivec3(floor(q));
    vec3 f = q - vec3(base);
    float sum = 0.0;
    for (int i = 0; i < 8; i++) {
        ivec3 corner = ivec3(i & 1, (i >> 1) & 1, (i >> 2) & 1);
        ivec3 c = base + corner;
        if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, ivec3(128, 64, 128)))) {
            continue;
        }
        vec3 w = mix(vec3(1.0) - f, f, vec3(corner));
        sum += texelFetch(FarLampSampler, ivec2((c.y % 8) * 128 + c.x, (c.y / 8) * 128 + c.z), 0).r * 15.0 * w.x * w.y * w.z;
    }
    return sum;
}

const float LAMP_BOOST = 0.35;
// Extra brightness for lamp-lit surfaces under shader packs, which light them less than Minecraft does.
float lampBoost(float blockLight) {
    if (HandDetect > 0.5) {
        return 0.0;
    }
    float lamp = clamp(blockLight / 15.0 / WellLit, 0.0, 1.0);
    vec3 c = texture(DiffuseSampler, texCoord).rgb;
    return LAMP_BOOST * 4.0 * lamp * (1.0 - lamp) * (1.0 - smoothstep(0.3, 0.6, max(c.r, max(c.g, c.b))));
}

// Light shines through the darkness: what is bright in the frame itself (lamps, their glow, a lit room behind glass or
// far away) is kept, even where the spot it is seen at is dark. Blue counts less, so moonlit ground stays dark.
const float SHINE_FROM = 0.30;
const float SHINE_FULL = 0.65;
// Surfaces lit by lamps are dimmer, but warm (moonlight is blue): they show from lower brightness on.
const float WARM_FROM = 0.12;
const float WARM_FULL = 0.35;
const float GLOW_RADIUS = 0.05;   // how far light softens the darkness around it (share of the screen height)
const float FOG_FROM = 16.0;      // blocks from which night fog is kept out of lamp light, fully from FOG_FULL on
const float FOG_FULL = 64.0;
const float GLOW_LEVEL = 0.6;
const int GLOW_SAMPLES = 14;

float shineAt(vec2 uv) {
    vec3 c = texture(DiffuseSampler, uv).rgb;
    // Infrared beams (see night_vision.fsh / night_vision_overlay.fsh) are invisible to the eye.
    float pureRed = step(c.g, c.r * 0.05) * step(c.b, c.r * 0.05);
    float blueRatio = c.b / max(c.g, 0.001);
    float irGreen = step(0.05, c.g) * step(c.r, c.g * 0.25) * step(0.25, blueRatio) * step(blueRatio, 0.65);
    float bright = max(max(c.r, c.g), c.b * 0.75);
    float warm = smoothstep(1.3, 2.2, c.r / max(c.b, 0.02));
    float shine = max(smoothstep(SHINE_FROM, SHINE_FULL, bright), smoothstep(WARM_FROM, WARM_FULL, bright) * warm);
    return shine * (1.0 - max(pureRed, irGreen));
}

float glowAround() {
    vec2 size = vec2(textureSize(DiffuseSampler, 0));
    vec2 aspect = vec2(size.y / size.x, 1.0);
    float glow = 0.0;
    float total = 0.0;
    for (int i = 0; i < GLOW_SAMPLES; i++) {
        float spread = sqrt((float(i) + 0.5) / float(GLOW_SAMPLES));
        float angle = float(i) * 2.399963;
        float weight = 1.0 - 0.8 * spread;
        glow += shineAt(texCoord + vec2(cos(angle), sin(angle)) * spread * GLOW_RADIUS * aspect) * weight;
        total += weight;
    }
    return glow / total * GLOW_LEVEL;
}

// What the darkness leaves (see darken() in the passes using it): r = share of the pixel kept as it is, g = extra
// brightness near lamps, b = share kept of its lamp light only. Far away under shader packs, night fog covers most of
// the picture: letting it through with the lamp light would lay a pale veil over lit places.
vec4 result(float withoutLamps, float withLamps, float boost, float dist) {
    float shine = shineAt(texCoord);
    // Fully lit places can't get any brighter: no need to look around for glow.
    float total = withLamps > 0.98 || shine > 0.98 ? max(withLamps, shine) : mix(withLamps, 1.0, max(shine, glowAround()));
    float far = HandDetect > 0.5 ? 0.0 : smoothstep(FOG_FROM, FOG_FULL, dist) * (1.0 - shine);
    float lampOnly = max(total - withoutLamps, 0.0) * far;
    return vec4(total - lampOnly, boost * (1.0 - far), lampOnly, 1.0);
}
void main() {
    if (Enabled < 0.5 || texCoord.x > HiddenBox.x && texCoord.y > HiddenBox.y && texCoord.x < HiddenBox.z && texCoord.y < HiddenBox.w) {
        fragColor = vec4(1.0, 0.0, 0.0, 1.0);
        return;
    }
    // A thermal display shines on its own: never darkened.
    if (ThermalLensActive > 0.5
        && max(texture(ThermalLensSampler, texCoord).a, texture(ThermalLensAltSampler, texCoord).a) > 0.0) {
        fragColor = vec4(1.0, 0.0, 0.0, 1.0);
        return;
    }
    if (HandDetect > 0.5 && texture(MainDepthSampler, texCoord).r < 1.0) {
        fragColor = vec4(HandRetention, 0.0, 0.0, 1.0);
        return;
    }
    float depth = texture(SceneDepthSampler, texCoord).r;
    if (depth >= 1.0 && isFarTerrain(texCoord)) {
        // Far beyond the light volume, outdoors.
        fragColor = result(FarRetention, FarRetention, 0.0, FOG_FULL);
        return;
    }
    if (depth >= 1.0) {
        // Sky: not lightmapped, never darkened.
        fragColor = vec4(1.0, 0.0, 0.0, 1.0);
        return;
    }

    vec4 rel = InvViewProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 offset = rel.xyz / rel.w;
    // Step slightly toward the camera so surfaces sample the air in front of them.
    vec3 p = CameraOffset + offset - normalize(offset) * 0.05;
    float edgeXZ = min(min(p.x, float(SIZE_XZ) - p.x), min(p.z, float(SIZE_XZ) - p.z));
    float edgeY = min(p.y, float(SIZE_Y) - p.y);
    float inside = min(smoothstep(1.0, EDGE_FADE_XZ, edgeXZ), smoothstep(1.0, EDGE_FADE_Y, edgeY));
    float dist = length(offset);
    float farBlock = inside < 1.0 ? farLamp(offset) : 0.0;
    float farRetention = max(FarRetention, retentionFor(farBlock, 0.0));
    if (inside <= 0.0) {
        fragColor = result(FarRetention, farRetention, 0.0, dist);
        return;
    }
    // Smooth lighting: blend the 8 surrounding blocks, skipping unlit ones (solid blocks store no light).
    vec3 q = p - 0.5;
    ivec3 base = ivec3(floor(q));
    vec3 f = q - vec3(base);
    float blockSum = 0.0;
    float skySum = 0.0;
    float weightSum = 0.0;
    for (int i = 0; i < 8; i++) {
        ivec3 corner = ivec3(i & 1, (i >> 1) & 1, (i >> 2) & 1);
        ivec3 c = base + corner;
        if (c.x < 0 || c.z < 0 || c.y < 0 || c.x >= SIZE_XZ || c.z >= SIZE_XZ || c.y >= SIZE_Y) {
            fragColor = result(FarRetention, farRetention, 0.0, dist);
            return;
        }
        ivec2 texel = ivec2((c.y % TILES_PER_ROW) * SIZE_XZ + c.x, (c.y / TILES_PER_ROW) * SIZE_XZ + c.z);
        vec2 light = texelFetch(LightVolumeSampler, texel, 0).rg * 15.0;
        vec3 w3 = mix(vec3(1.0) - f, f, vec3(corner));
        float w = w3.x * w3.y * w3.z;
        if (light.r + light.g > 0.5) {
            blockSum += light.r * w;
            skySum += light.g * w;
            weightSum += w;
        }
    }

    float block = weightSum > 0.0 ? blockSum / weightSum : 0.0;
    float sky = weightSum > 0.0 ? skySum / weightSum : 0.0;
    float withoutLamps = mix(FarRetention, retentionFor(0.0, sky), inside);
    float withLamps = mix(farRetention, retentionFor(block, sky), inside);
    fragColor = result(withoutLamps, withLamps, lampBoost(block) * inside, dist);
}