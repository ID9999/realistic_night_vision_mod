#version 150

// Automatic brightness control, one value per tube (texel i of a 4 x 1 target = tube part i; texel 0 is the whole view
// when there are no tube parts). Each tube measures the light in its own part of the view and follows it smoothly
// over time, like a real tube's ABC, so a light passing one measuring point doesn't make the image pump or flicker.

uniform sampler2D DiffuseSampler;     // the focused scene (alpha < 1: reticle)
uniform sampler2D BrightnessSampler;  // afterglow history
uniform sampler2D AbcCopySampler;     // last frame's levels
uniform vec2 InSize;
uniform float Time;                   // seconds, 0..1, looping
uniform vec4 TubeBounds;
uniform float TubeAreaCount;
uniform vec4 TubeSeams;            // panoramic: x (mask pixels) of the lines where the tubes' images end; z = 1: on
uniform vec4 TubeArea0;
uniform vec4 TubeArea1;
uniform vec4 TubeArea2;
uniform vec4 TubeArea3;

in vec2 texCoord;
out vec4 fragColor;

const vec3 SENSITIVITY = vec3(0.15, 1.0, 0.4);
// How fast the gain follows (per second): down towards a brighter view, back up towards a darker one.
const float ABC_DIM_RATE = 2.5;
const float ABC_RECOVER_RATE = 1.0;
// A part's measuring circle at most this big (mask pixels): "the whole view" parts only show through the eyepiece.
const float MAX_RADIUS = 24.0;
// Measuring points across a part (a grid, the corners outside the circle left out).
const int GRID = 12;
const float GAMMA = 2.2;

// One point's light as the photocathode sees it (the afterglow history counts half; reticles don't count).
float lightAt(vec2 at) {
    at = clamp(at, vec2(0.002), vec2(0.998));
    vec4 s = texture(DiffuseSampler, at);
    float b = dot(s.rgb, SENSITIVITY) / (SENSITIVITY.r + SENSITIVITY.g + SENSITIVITY.b);
    float history = clamp(texture(BrightnessSampler, at).r, 0.0, 1.0);
    return mix(b, max(b, history), 0.5) * s.a;
}

// Panoramic goggles: only what this part's own tube shows (its side of the lines between the circles) counts.
bool ownSide(int part, vec2 at) {
    if (TubeSeams.z < 0.5 || part < 0 || part > 2) {
        return true;
    }
    float x = (at.x - TubeBounds.x) / TubeBounds.z * 328.0;
    return part == 0 ? x < TubeSeams.x : (part == 2 ? x > TubeSeams.y : x > TubeSeams.x && x < TubeSeams.y);
}

// The light over a whole part of the view (an ellipse on the 0..1 screen), measured on a dense grid: the mean of the
// light itself (screen values are gamma encoded, so averaged as linear light and turned back), as the tube's current
// is. An evenly lit view counts fully, a big bright area strongly, a small light only a little, and a light moving
// across the view changes it smoothly instead of jumping between measuring points.
float measureArea(vec2 centre, vec2 radius, int part) {
    float sum = 0.0;
    float count = 0.0;
    for (int y = 0; y < GRID; y++) {
        for (int x = 0; x < GRID; x++) {
            vec2 offset = (vec2(float(x), float(y)) + 0.5) / float(GRID) * 2.0 - 1.0;
            if (dot(offset, offset) > 1.0 || !ownSide(part, centre + offset * radius)) {
                continue;
            }
            sum += pow(max(lightAt(centre + offset * radius), 0.0), GAMMA);
            count += 1.0;
        }
    }
    return pow(sum / max(count, 1.0), 1.0 / GAMMA);
}

float measure(int part) {
    if (TubeAreaCount < 0.5) {
        // No tube parts: the whole view.
        return measureArea(vec2(0.5), vec2(0.45), -1);
    }
    vec4 areas[4] = vec4[4](TubeArea0, TubeArea1, TubeArea2, TubeArea3);
    vec4 area = areas[part];
    return measureArea(TubeBounds.xy + area.xy / 328.0 * TubeBounds.zw, min(area.z, MAX_RADIUS) / 328.0 * TubeBounds.zw, part);
}

void main() {
    int part = int(floor(texCoord.x * 4.0));
    float count = max(TubeAreaCount, 1.0);
    if (float(part) >= count) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    float target = clamp(measure(part), 0.0, 1.0);
    vec4 previous = texture(AbcCopySampler, texCoord);
    float level = previous.r + previous.g / 255.0;
    float next;
    if (previous.a < 0.5) {
        // Just switched on: start at the current light.
        next = target;
    } else {
        float delta = Time >= previous.b ? Time - previous.b : Time + 1.0 - previous.b;
        float rate = target > level ? ABC_DIM_RATE : ABC_RECOVER_RATE;
        next = mix(level, target, 1.0 - exp(-clamp(delta, 0.0, 0.25) * rate));
    }
    // 16 bits (red: coarse, green: fine), so a slow change never gets stuck between two 8-bit steps.
    float scaled = clamp(next, 0.0, 1.0) * 255.0;
    float coarse = floor(scaled);
    fragColor = vec4(coarse / 255.0, scaled - coarse, Time, 1.0);
}
