#version 150

// Weapon light (SureFire M600 on the held gun): lights what lies in its cone, seen from where the light sits.
// Surfaces get the scene's own colours brightened (their texture shows) plus a little flat light (so even pitch black
// surfaces light up); strongest close up, fading with distance. The sky isn't lit. Alpha (the reticle flag) is kept.

uniform sampler2D DiffuseSampler;      // the image so far
uniform sampler2D SceneSampler;        // the scene's colours before any darkening (for the surfaces' own colours)
uniform sampler2D SceneDepthSampler;   // world depth (before the hand)
uniform sampler2D MainDepthSampler;    // depth with the hand drawn: nearer than the world where the hand (the gun) is
uniform mat4 InvViewProj;
uniform float SceneDepthReady;
uniform float FlashlightOn;
uniform vec3 FlashlightOrigin;         // camera-relative
uniform vec3 FlashlightDirection;
uniform float FlashlightBoost;         // brighter with a shader pack
uniform float FlashlightAmbient;       // how lit it is at the player's eyes (used where the light volume doesn't reach)
uniform sampler2D LightVolumeSampler;  // light levels around the player: r = block light, g = sky light; y-slices 8 per row
uniform float LightVolumeReady;
uniform vec3 CameraOffset;             // camera position relative to the volume's origin
uniform float SkyBrightness;

const int VOLUME_XZ = 96;
const int VOLUME_Y = 64;
const int VOLUME_TILES = 8;

// How lit a point is (0 dark .. 1 daylight / bright lamp), from the light volume; open sky beyond it.
float ambientAt(vec3 cameraRelative) {
    if (LightVolumeReady < 0.5) {
        return FlashlightAmbient;
    }
    ivec3 c = ivec3(floor(CameraOffset + cameraRelative));
    if (c.x < 0 || c.z < 0 || c.y < 0 || c.x >= VOLUME_XZ || c.z >= VOLUME_XZ || c.y >= VOLUME_Y) {
        return clamp(SkyBrightness, 0.0, 1.0);
    }
    vec2 light = texelFetch(LightVolumeSampler, ivec2((c.y % VOLUME_TILES) * VOLUME_XZ + c.x, (c.y / VOLUME_TILES) * VOLUME_XZ + c.z), 0).rg;
    return max(light.r, light.g * clamp(SkyBrightness, 0.0, 1.0));
}

in vec2 texCoord;
out vec4 fragColor;

// The beam: a bright core fading out softly towards its edge, and a wider glow around it, so lit and unlit areas blend
// gradually (no hard edge).
const float CORE_INNER = 0.9986;       // cos 3 degrees: full brightness inside
const float CORE_OUTER = 0.9816;       // cos 11 degrees: the core has faded out here
const float HALO_INNER = 0.9925;       // cos 7 degrees
const float HALO_OUTER = 0.9563;       // cos 17 degrees: the glow has faded out here
const float HALO_LEVEL = 0.35;
const float REACH = 34.0;              // blocks at which the light has fallen to half (a weapon light throws far)
const float DAYLIGHT_LEVEL = 0.03;     // what is left of the light in full daylight
const float AMBIENT_DIM = 0.15;        // surroundings this lit or darker: full light
const float AMBIENT_BRIGHT = 0.6;      // this lit or brighter: DAYLIGHT_LEVEL
const float BRIGHT_SURFACE = 0.5;      // surfaces already this bright (luminance) get next to nothing added
const float GAIN_FAR = 0.45;           // far surfaces (hazy with fog) are brightened less: share of SURFACE_GAIN
const float GAIN_NEAR_END = 15.0;      // full gain up to here, GAIN_FAR from GAIN_FAR_START on
const float GAIN_FAR_START = 60.0;
const float FLAT_NEAR = 4.0;           // the flat light (lighting even black surfaces) only close up: full to here,
const float FLAT_FAR = 12.0;           // gone by here (further away it would only grey everything over)
const float INTENSITY = 2.2;
const float SURFACE_GAIN = 5.0;        // how much a surface's own colour is brightened
const vec3 FLAT = vec3(0.05, 0.048, 0.042);
const vec3 TINT = vec3(1.0, 0.97, 0.9); // LED white, a touch warm

// The beam itself, slightly visible in the air.
const float HAZE_LEVEL = 0.24;
const float HAZE_DENSITY = 3.0;
const float HAZE_FADE = 5.0;           // blocks: the beam shows near the light, not as a veil over what it lights
const float HAZE_RANGE = 28.0;
const float HAZE_INNER = 0.9994;       // cos 2 degrees
const float HAZE_OUTER = 0.9903;       // cos 8 degrees
const int HAZE_STEPS = 20;
// Handheld IR lasers: the marker colour the tubes recognise (see isInfrared in night_vision.fsh), dim enough not to be
// taken for a red dot's reticle.
const vec3 INFRARED = vec3(0.4, 0.0, 0.0);
const float LASER_RADIUS = 0.005;      // blocks
const float LASER_DOT = 0.035;

uniform float FlashlightHaze;
uniform vec2 OutSize;
uniform vec4 LaserFrom0;               // camera-relative, w = 1 where there is a laser
uniform vec4 LaserFrom1;
uniform vec4 LaserFrom2;
uniform vec4 LaserFrom3;
uniform vec3 LaserTo0;
uniform vec3 LaserTo1;
uniform vec3 LaserTo2;
uniform vec3 LaserTo3;

// Where the view is drawn from (moved by the walking bob), and the direction seen at a pixel from there.
vec3 viewOrigin() {
    vec4 eye = InvViewProj * vec4(0.0, 0.0, 1.0, 0.0);
    return eye.xyz / eye.w;
}

vec3 viewDirection(vec2 uv) {
    vec4 p = InvViewProj * vec4(uv * 2.0 - 1.0, 0.5, 1.0);
    return normalize(p.xyz / p.w - viewOrigin());
}

// Light seen in the air along the view: only where the ray is inside the beam's cone, so it is smooth and doesn't
// depend on what lies behind.
float haze(vec3 direction, float surfaceDistance) {
    vec3 lens = FlashlightOrigin - viewOrigin();
    float end = min(surfaceDistance, HAZE_RANGE);
    float c2 = HAZE_OUTER * HAZE_OUTER;
    float dv = dot(direction, FlashlightDirection);
    float od = dot(lens, FlashlightDirection);
    float a = dv * dv - c2;
    float b = -2.0 * (dv * od - c2 * dot(direction, lens));
    float c = od * od - c2 * dot(lens, lens);
    float root = b * b - 4.0 * a * c;
    float from = 0.0;
    if (root > 0.0 && abs(a) > 1.0e-6) {
        root = sqrt(root);
        float t0 = min((-b - root) / (2.0 * a), (-b + root) / (2.0 * a));
        float t1 = max((-b - root) / (2.0 * a), (-b + root) / (2.0 * a));
        if (a < 0.0) {
            from = max(t0, 0.0);
            end = min(end, t1);
        } else if (dv > 0.0) {
            from = max(t1, 0.0);
        } else {
            end = min(end, t0);
        }
    } else if (a < 0.0) {
        return 0.0;
    }
    if (end <= from) {
        return 0.0;
    }
    float sum = 0.0;
    float before = from;
    for (int i = 1; i <= HAZE_STEPS; i++) {
        float u = float(i) / float(HAZE_STEPS);
        float at = from + (end - from) * u * u;
        vec3 p = direction * (at + before) * 0.5 - lens;
        float d = length(p);
        float along = dot(p / max(d, 1.0e-4), FlashlightDirection);
        sum += smoothstep(HAZE_OUTER, HAZE_INNER, along) * exp(-d / HAZE_FADE) / ((d + 0.3) * (d + 0.3)) * (at - before);
        before = at;
    }
    return HAZE_LEVEL * FlashlightHaze * (1.0 - exp(-sum * HAZE_DENSITY)) * (1.0 - smoothstep(AMBIENT_DIM, AMBIENT_BRIGHT, FlashlightAmbient));
}
// Whether the laser's beam, or the dot where it ends, is seen at this pixel.
bool laserAt(vec4 from, vec3 to, vec3 direction, float surfaceDistance, float pixel) {
    if (from.w < 0.5) {
        return false;
    }
    from.xyz -= viewOrigin();
    to -= viewOrigin();
    vec3 beam = to - from.xyz;
    float size = dot(beam, beam);
    float a = dot(direction, beam);
    float b = dot(direction, from.xyz);
    float c = dot(beam, from.xyz);
    float divisor = size - a * a;
    float along = divisor > 1.0e-6 ? clamp((a * b - c) / divisor, 0.0, 1.0) : 0.0;
    vec3 p = from.xyz + beam * along;
    float t = dot(p, direction);
    if (t > 0.0 && t < surfaceDistance + 0.1 && length(p - direction * t) < max(LASER_RADIUS, t * pixel * 0.75)) {
        return true;
    }
    float end = dot(to, direction);
    return end > 0.0 && end < surfaceDistance + 0.25 && length(to - direction * end) < max(LASER_DOT, end * pixel * 2.0);
}

vec3 litSurface(vec4 colour, float depth) {    vec4 rel = InvViewProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 toSurface = rel.xyz / rel.w - FlashlightOrigin;
    float distance = length(toSurface);
    float along = dot(toSurface / max(distance, 1.0e-4), FlashlightDirection);
    float core = smoothstep(CORE_OUTER, CORE_INNER, along);
    float beam = max(core * core * (3.0 - 2.0 * core), smoothstep(HALO_OUTER, HALO_INNER, along) * HALO_LEVEL);
    float falloff = 1.0 / (1.0 + (distance / REACH) * (distance / REACH));
    // Where it lands in daylight (or under bright lamps) the flashlight barely shows; in the dark it shines fully, even
    // from a lit place into a dark one. Measured in the air just in front of the surface (solid blocks hold no light).
    float ambient = ambientAt(rel.xyz / rel.w - normalize(toSurface) * 0.3);
    float light = beam * falloff * INTENSITY * FlashlightBoost * mix(1.0, DAYLIGHT_LEVEL, smoothstep(AMBIENT_DIM, AMBIENT_BRIGHT, ambient));
    float gain = SURFACE_GAIN * mix(1.0, GAIN_FAR, smoothstep(GAIN_NEAR_END, GAIN_FAR_START, distance));
    vec3 surface = texture(SceneSampler, texCoord).rgb * gain + FLAT * (1.0 - smoothstep(FLAT_NEAR, FLAT_FAR, distance));
    // Added like light on a screen (never past full, brighter parts approach it gently) so lit things don't wash white.
    // A lamp adds little to what is already well lit.
    float lit = dot(colour.rgb, vec3(0.2126, 0.7152, 0.0722));
    vec3 added = surface * TINT * light * (1.0 - smoothstep(0.05, BRIGHT_SURFACE, lit));
    return colour.rgb + added * (1.0 - colour.rgb);
}

void main() {
    vec4 colour = texture(DiffuseSampler, texCoord);
    fragColor = colour;
    if (SceneDepthReady < 0.5) {
        return;
    }
    bool lasers = LaserFrom0.w + LaserFrom1.w + LaserFrom2.w + LaserFrom3.w > 0.5;
    if (FlashlightOn < 0.5 && !lasers) {
        return;
    }
    float depth = texture(SceneDepthSampler, texCoord).r;
    if (texture(MainDepthSampler, texCoord).r < depth - 0.00001) {
        return; // the hand / the gun itself (the light shines forward from it)
    }
    bool sky = depth >= 1.0;
    vec3 direction = viewDirection(texCoord);
    float surfaceDistance = 10000.0;
    if (!sky) {
        vec4 rel = InvViewProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
        surfaceDistance = length(rel.xyz / rel.w - viewOrigin());
    }
    if (FlashlightOn > 0.5) {
        if (!sky) {
            colour.rgb = litSurface(colour, depth);
        }
        colour.rgb += TINT * haze(direction, surfaceDistance) * (1.0 - clamp(colour.rgb, 0.0, 1.0));
    }
    if (lasers) {
        float pixel = length(viewDirection(texCoord + vec2(0.0, 1.0 / OutSize.y)) - direction);
        if (laserAt(LaserFrom0, LaserTo0, direction, surfaceDistance, pixel) || laserAt(LaserFrom1, LaserTo1, direction, surfaceDistance, pixel)
            || laserAt(LaserFrom2, LaserTo2, direction, surfaceDistance, pixel) || laserAt(LaserFrom3, LaserTo3, direction, surfaceDistance, pixel)) {
            colour.rgb = INFRARED;
        }
    }
    fragColor = colour;
}