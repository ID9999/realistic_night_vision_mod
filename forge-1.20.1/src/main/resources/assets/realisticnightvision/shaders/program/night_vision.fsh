#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D BrightnessSampler;
uniform sampler2D SceneDepthSampler;   // world depth (before the hand), for how far away a pixel is
uniform mat4 InvViewProj;
uniform float SceneDepthReady;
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

uniform float ThermalEnvironment;      // how warm the surroundings are for thermal imagers (time of day, biome)
uniform vec2 OutSize;
uniform float ambientLight;
uniform float ambientIllumination;
uniform vec3 colorSensitivity;
uniform float noiseStrength;
// The world's image quality settings (0 = off .. 1).
uniform float NoiseLevel;
uniform float SparkleLevel;
uniform float LocalContrastLevel;
uniform float LaserGlowLevel;
uniform float amplification;
uniform vec3 phosphorColor;       // phosphor tint in the shadows
uniform vec3 phosphorHighlight;   // phosphor tint in the highlights (white phosphor gets whiter as it brightens)
uniform float phosphorGain;       // overall phosphor brightness
uniform float anomalyChance;
uniform float anomalyStrength;

in vec2 texCoord;
out vec4 fragColor;

const float NOISE_BRIGHTNESS_MIN = 0.08;
const float NOISE_BRIGHTNESS_MAX = 0.75;
const float NOISE_RESPONSE_CURVE = 1.35;
const float NOISE_INTENSITY_BRIGHTNESS_MAX = 0.50;
const float NOISE_MIN_OPACITY = 0.0;
const float NOISE_MAX_OPACITY = 0.62;
const float NOISE_UNLIT_BASELINE = 0.018;
const float NOISE_BASELINE_AMBIENT_MIN = 0.30;
const float NOISE_BASELINE_AMBIENT_MAX = 0.60;
const float MAX_DARKNESS_NOISE_REDUCTION = 0.15;
const float MAX_DARKNESS_REDUCTION_POWER = 5.0;
const float NOISE_DARK_CELL_PIXELS = 3.5;
const float NOISE_BRIGHT_CELL_PIXELS = 1.0;
const float NOISE_SOFTNESS = 0.72;
const float DIRECT_LIGHT_MIN = 0.50;
const float DIRECT_LIGHT_MAX = 0.80;
// Scintillation dots in the dark: dot radius (in cells), edge softness and how far a dot may sit off-centre.
const float NOISE_DOT_RADIUS = 0.42;
const float NOISE_DOT_EDGE = 0.22;
const float NOISE_DOT_JITTER = 0.30;
// Dots and centre-weighted values carry less energy than the old flat grain; these keep the overall strength.
const float NOISE_DOT_GAIN = 2.2;
const float NOISE_PIXEL_GAIN = 1.5;

// Brightness the tube sees in an infrared source (IR laser beam), before amplification.
const float IR_BRIGHTNESS = 0.35;
// Under shader packs bright lasers (e.g. green) also get the pack's own bloom and feed the tube's afterglow; the dim IR
// beam gets neither (measured: IR line 145 vs green 176 at 0.6), so beams are given full brightness there.
const float IR_BRIGHTNESS_SHADER = 1.0;
// Soft glow around IR sources: radius in pixels, and extra brightness right next to the beam.
const float IR_GLOW_RADIUS = 4.0;
// Tube specs in the image: blur reach of a soft (low resolution) tube, and the halo around bright lights.
const float TUBE_SOFTNESS_PIXELS = 2.0;
const float HALO_THRESHOLD = 0.75;
const float HALO_STRENGTH = 0.35;
// Noise a low SNR tube keeps in lit areas, per unit of noise scale above a standard tube.
const float LOW_SNR_NOISE_FLOOR = 0.08;
// Local contrast of high-gain tubes: strength at the top gain, and the reach of the surroundings (fraction of the
// screen height).
const float LOCAL_CONTRAST = 0.9;
const float LOCAL_CONTRAST_RADIUS = 0.012;
// Where it applies: this fraction up close, rising from LOCAL_CONTRAST_FROM to full at LOCAL_CONTRAST_FULL (blocks).
const float LOCAL_CONTRAST_NEAR = 0.15;
const float LOCAL_CONTRAST_FROM = 90.0;
const float LOCAL_CONTRAST_FULL = 160.0;
// Automatic brightness control: the most a tube's mean light (its part of the view) times its gain may give. A dark
// night view (~0.06) stays below it even at the highest gain; a view lit all over by a nearby light (~0.2) is held to
// about the brightness of a dark one, whatever the tube's gain.
const float ABC_HOLD = 0.15;
// How softly the gain eases into that limit (higher = sharper).
const float ABC_SOFTNESS = 8.0;
const float IR_GLOW = 0.25;
// Kept tight: a wide glow makes the beam look fat instead of a thin line.
const float IR_GLOW_RADIUS_SHADER = 2.5;
const float IR_GLOW_SHADER = 0.2;
// Brightness the tube sees in a reticle (red dot / holographic sight), before amplification.
const float RETICLE_BRIGHTNESS = 0.16;
// How much a reticle's own brightness is toned down through the tube (0 = unchanged).
const float RETICLE_DIM = 0.55;

// Set from Java: 1 while an Iris shader pack is active.
uniform float shaderPackActive;

// Clip-on thermal imager (PAS-29B ECOTI): outlines of the hottest things, fused into the image in a circle at the
// centre (smaller than the tube). HeatMaskSampler: heat of the view (0 = cold, ~1 = warm body / heat source).
uniform sampler2D HeatMaskSampler;
uniform float ClipOnActive;

// Blemishes: permanent black spots burnt into the tube by strong light. One texel each: x, y (screen 0..1) and radius
// (blue, of BLEMISH_MAX_RADIUS of the screen height).
uniform sampler2D BlemishSampler;
uniform float BlemishCount;
const float BLEMISH_MAX_RADIUS = 0.08;

// How dark this point is from blemishes (0 = clear, 1 = black).
const float BLEMISH_PIXEL = 0.005;      // size of a blemish "pixel" (screen height): dead areas look blocky

float blemish(vec2 uv) {
    float dark = 0.0;
    vec2 aspect = vec2(OutSize.x / OutSize.y, 1.0);
    // Snap to a coarse grid, so blemishes are made of blocky pixels instead of smooth circles.
    vec2 cell = vec2(BLEMISH_PIXEL) / aspect;
    uv = (floor(uv / cell) + 0.5) * cell;
    for (int i = 0; i < 512; i++) {
        if (float(i) >= BlemishCount) {
            break;
        }
        vec3 b = texelFetch(BlemishSampler, ivec2(i, 0), 0).rgb;
        float radius = b.b * BLEMISH_MAX_RADIUS;
        float d = length((uv - b.rg) * aspect);
        // A black core with a short, stepped edge.
        dark = max(dark, 1.0 - smoothstep(radius * 0.8, radius, d));
    }
    return dark;
}
// Image intensifier tubes: each part of the view (TubeArea: centre x, y and radius in overlay mask pixels, lit = a tube
// is fitted) shows its tube's phosphor (TubeShadow: shadow tint + gain, TubeHighlight: highlight tint); parts without a
// tube are black. Overlapping parts mix. TubeBounds: the mask on screen. TubeAreaCount 0: one plain phosphor (potion).
uniform vec4 TubeBounds;
uniform float TubeAreaCount;
uniform vec4 TubeArea0;
uniform vec4 TubeArea1;
uniform vec4 TubeArea2;
uniform vec4 TubeArea3;
uniform vec4 TubeShadow0;
uniform vec4 TubeShadow1;
uniform vec4 TubeShadow2;
uniform vec4 TubeShadow3;
uniform vec4 TubeHighlight0;
uniform vec4 TubeHighlight1;
uniform vec4 TubeHighlight2;
uniform vec4 TubeHighlight3;
// Each part's tube specs: noise scale (x, low SNR = more), gain scale (y), softness (z, low resolution), halo (w, mm).
uniform vec4 TubeSpec0;
uniform vec4 TubeSpec1;
uniform vec4 TubeSpec2;
uniform vec4 TubeSpec3;

// The tube colour at this point (shadow tint, highlight tint, gain); returns how much of it is lit by a tube (0 = black).
// litAlone: how lit it is where no thermal display lies over it (a thermal circle outside its display is just black, so
// the tube image there is seen in full).
// Panoramic goggles (z = 1): x (mask pixels) of the lines between the three circles. Each tube's image ends there
// (left circle, centre, right circle) instead of mixing with the next one where the circles overlap.
uniform vec4 TubeSeams;
// Half the width of the change from one tube's image to the next at a line (mask pixels; the line is ~2 wide).
const float SEAM_SOFTNESS = 0.4;

// How much of part i's image is seen at this x (1 on its own side of the lines between the panoramic circles).
float seamSide(int i, float x) {
    if (TubeSeams.z < 0.5 || i > 2) {
        return 1.0;
    }
    float pastFirst = smoothstep(TubeSeams.x - SEAM_SOFTNESS, TubeSeams.x + SEAM_SOFTNESS, x);
    float pastSecond = smoothstep(TubeSeams.y - SEAM_SOFTNESS, TubeSeams.y + SEAM_SOFTNESS, x);
    return i == 0 ? 1.0 - pastFirst : (i == 2 ? pastSecond : pastFirst * (1.0 - pastSecond));
}

// Each tube part's automatic brightness control level (night_vision_abc pass): the light it measured, smoothed over time.
uniform sampler2D AbcSampler;

float abcLevel(int part) {
    vec4 v = texture(AbcSampler, vec2((float(part) + 0.5) / 4.0, 0.5));
    return v.r + v.g / 255.0;
}

float tubeColour(vec2 uv, out vec3 shadow, out vec3 highlight, out float gain, out vec4 spec, out float litAlone, out float abc) {
    shadow = phosphorColor;
    highlight = phosphorHighlight;
    gain = phosphorGain;
    spec = vec4(1.0, 1.0, 0.0, 0.0);
    litAlone = 1.0;
    abc = abcLevel(0);
    if (TubeAreaCount < 0.5) {
        return 1.0;
    }
    float tubeTotal = 0.0;
    float thermalTotal = 0.0;
    vec4 areas[4] = vec4[4](TubeArea0, TubeArea1, TubeArea2, TubeArea3);
    vec4 shadows[4] = vec4[4](TubeShadow0, TubeShadow1, TubeShadow2, TubeShadow3);
    vec4 highlights[4] = vec4[4](TubeHighlight0, TubeHighlight1, TubeHighlight2, TubeHighlight3);
    vec4 specs[4] = vec4[4](TubeSpec0, TubeSpec1, TubeSpec2, TubeSpec3);
    vec4 sp = vec4(0.0);
    float ab = 0.0;
    vec2 maskPixel = (uv - TubeBounds.xy) / TubeBounds.zw * 328.0;
    float total = 0.0;
    float lit = 0.0;
    vec3 s = vec3(0.0);
    vec3 h = vec3(0.0);
    float g = 0.0;
    for (int i = 0; i < 4; i++) {
        if (float(i) >= TubeAreaCount) {
            break;
        }
        float d = length(maskPixel - areas[i].xy);
        // Soft edge; outside every part, the nearest one counts (only under the housing anyway).
        float m = 1.0 - smoothstep(areas[i].z - 1.5, areas[i].z + 1.5, d) + 0.001 / (1.0 + d);
        m *= seamSide(i, maskPixel.x);
        if (areas[i].w < -0.5) {
            // A thermal monocular's circle (bridge mount): its own part of the view, but no tube image (its display
            // is drawn separately and takes the rest).
            total += m;
            thermalTotal += m;
            continue;
        }
        float w = m * areas[i].w;
        total += m;
        tubeTotal += m;
        lit += w;
        s += w * shadows[i].rgb;
        h += w * highlights[i].rgb;
        g += w * shadows[i].a;
        sp += w * specs[i];
        ab += w * abcLevel(i);
    }
    if (lit > 0.0) {
        shadow = s / lit;
        highlight = h / lit;
        gain = g / lit;
        spec = sp / lit;
        abc = ab / lit;
    }
    litAlone = lit / max(max(tubeTotal, thermalTotal), 1.0e-6);
    return lit / max(total, 1.0e-6);
}

// One clip-on field each (one per optic pod with a clip-on): screen x, y of its centre, on (z), mode (w: 0 = outline
// the hottest things, 1 = highlight them as a whole). Each field has its own tile in HeatMaskSampler, side by side.
uniform vec4 ClipOnField0;
uniform vec4 ClipOnField1;
uniform vec4 ClipOnField2;
uniform vec4 ClipOnField3;
// Each field's halfSize width (x) and halfSize height (y), fractions of the screen height, and style (z: 0 = clip-on, a round
// field drawn in the phosphor colour; 1 = fusion goggles' built-in imager, a golden rectangle with a compass).
uniform vec4 ClipOnSize0;
uniform vec4 ClipOnSize1;
uniform vec4 ClipOnSize2;
uniform vec4 ClipOnSize3;
// Fusion goggles: compass heading in degrees (0 = north, clockwise).
uniform float FusionHeading;
// Fusion goggles: 1 = show the compass.
uniform float FusionCompass;
// Its style: 0 = the F-PANO's round compass, 1 = the ENVG-B's heading tape.
uniform float FusionCompassStyle;
const vec3 FUSION_GOLD = vec3(1.0, 0.72, 0.22);       // golden thermal outlines, like a real fusion image
const vec3 COMPASS_RIM = vec3(1.0, 1.0, 1.0);
const vec3 COMPASS_TEXT = vec3(0.45, 0.78, 1.0);       // light blue heading digits
const float COMPASS_PIXEL = 0.0026;                    // size of one compass pixel (screen height)
const float COMPASS_RADIUS = 0.024;
const float CLIP_ON_TILES = 4.0;
const float CLIP_ON_FILL = 0.85;        // brightness of highlighted (filled) hot things
const float CLIP_ON_RADIUS = 0.143;     // of the screen height (same as HeatMask.FIELD_RADIUS)
const float CLIP_ON_SENSOR = 288.0;     // sensor pixels across a field (one mask tile)
const float CLIP_ON_HOT = 0.7;          // only the hottest signatures are outlined
const float CLIP_ON_OUTLINE = 0.95;     // outline brightness
const float CLIP_ON_RING = 0.22;        // faint edge of a clip-on's field

// The heat mask texture (HeatMask.TEXTURE_WIDTH x TEXTURE_HEIGHT): clip-on fields as 288 x 288 tiles side by side,
// or the fusion goggles' 640 x 512 thermal image in its corner.
const vec2 MASK_TEXTURE = vec2(1152.0, 512.0);
const vec2 FUSION_SENSOR = vec2(640.0, 512.0);

// Where this screen point lies in its field's part of the mask (the field's box, its centre in the middle).
// tile < 0: the fusion imager's image.
vec2 clipOnField(vec2 uv, vec2 centre, vec2 halfSize, float tile) {
    vec2 local = clamp((uv - centre) * vec2(OutSize.x / OutSize.y, 1.0) / (2.0 * halfSize) + 0.5, 0.0, 1.0);
    if (tile < 0.0) {
        return local * FUSION_SENSOR / MASK_TEXTURE;
    }
    return vec2((local.x + tile) * CLIP_ON_SENSOR, local.y * CLIP_ON_SENSOR) / MASK_TEXTURE;
}

// Outline of the hot areas at this point of the field (1 on the edge of a hot signature, 0 elsewhere), on the sensor
// grid: neighbours are one sensor pixel (one mask texel) away.
float clipOnOutline(vec2 uv, vec2 centre, vec2 halfSize, float tile) {
    vec2 field = clipOnField(uv, centre, halfSize, tile);
    vec2 px = 1.0 / MASK_TEXTURE;
    float c = step(CLIP_ON_HOT, texture(HeatMaskSampler, field).r);
    float l = step(CLIP_ON_HOT, texture(HeatMaskSampler, field - vec2(px.x, 0.0)).r);
    float r = step(CLIP_ON_HOT, texture(HeatMaskSampler, field + vec2(px.x, 0.0)).r);
    float d = step(CLIP_ON_HOT, texture(HeatMaskSampler, field - vec2(0.0, px.y)).r);
    float u = step(CLIP_ON_HOT, texture(HeatMaskSampler, field + vec2(0.0, px.y)).r);
    float hottest = max(c, max(max(l, r), max(d, u)));
    float coldest = min(c, min(min(l, r), min(d, u)));
    return hottest - coldest;
}

// Thermal monocular (Skeet IR, on the bridge mount): a 640 x 512 sensor, and the same heat levels as the thermal scope
// (white hot: 0 = cold, 1 = hot). The image doesn't depend on how brightly the scene is lit: structure comes from
// brightness relative to the surroundings, the material from the colour's hue, warm bodies and heat sources from the
// heat mask.
const vec2 THERMAL_SENSOR = vec2(640.0, 512.0);
const float THERMAL_SKY = 0.04;
const float THERMAL_GLASS = 0.19;        // a pane: its own temperature, nothing behind it
const float THERMAL_WORLD = 0.22;        // cool ground, walls, plants
const float THERMAL_DETAIL = 0.12;       // surface structure
const float THERMAL_MINERAL = 0.12;      // stone, metal, concrete (grey) hold heat: warmer
const float THERMAL_VEGETATION = 0.06;   // leaves and grass: cooler
const float THERMAL_WATER = 0.07;        // water: cooler
const float THERMAL_CONTRAST = 1.3;      // spreads the world's greys (not the hot bodies)
const float THERMAL_NOISE = 0.035;
const float THERMAL_BRIGHTNESS = 0.92;   // the display's white

// 3 x 5 pixel digits 0..9: five rows of three bits, top row first, left column the highest bit.
const int DIGITS[10] = int[10](31599, 11415, 29671, 29647, 23497, 31183, 31215, 29257, 31727, 31695);

// Whether pixel (column, row from the top) of digit d is lit.
bool digitPixel(int d, int column, int row) {
    return ((DIGITS[d] >> ((4 - row) * 3 + (2 - column))) & 1) == 1;
}

// Fusion goggles' compass: a pixelated circle (white rim, light blue inside) with the heading in degrees. Returns the
// colour (rgb) and how much it covers this point (a).
vec4 compass(vec2 uv, vec2 centre) {
    vec2 aspect = vec2(OutSize.x / OutSize.y, 1.0);
    // On the compass's pixel grid (screen height units, y up), relative to its centre.
    vec2 p = floor((uv - centre) * aspect / COMPASS_PIXEL);
    float d = length((p + 0.5) * COMPASS_PIXEL);
    float outer = COMPASS_RADIUS + COMPASS_PIXEL;
    if (d > outer) {
        return vec4(0.0);
    }
    // Vertical position across the circle: 1 at the top, 0 at the bottom (for the lit-from-above shading).
    float top = clamp((p.y + 0.5) * COMPASS_PIXEL / COMPASS_RADIUS * 0.5 + 0.5, 0.0, 1.0);
    // Fine dark outline outside the rim.
    if (d > COMPASS_RADIUS) {
        return vec4(vec3(0.05), 0.6);
    }
    // A thin rim: one compass pixel, like the real display's hairline circle.
    float rimInner = COMPASS_RADIUS - COMPASS_PIXEL;
    if (d > rimInner) {
        // White rim, shaded from bright at the top to light grey at the bottom, brightest in its middle.
        float across = 1.0 - abs((d - rimInner) / (COMPASS_RADIUS - rimInner) * 2.0 - 1.0);
        vec3 rim = COMPASS_RIM * mix(0.62, 1.0, top) * mix(0.85, 1.0, across);
        return vec4(rim, 1.0);
    }
    // Fine dark outline inside the rim.
    if (d > rimInner - COMPASS_PIXEL) {
        return vec4(vec3(0.04), 0.55);
    }
    // The heading: 1 to 3 digits, centred, each 3 pixels wide with a 1 pixel gap, light blue with a dark drop shadow.
    int heading = int(mod(floor(FusionHeading + 0.5), 360.0));
    int count = heading >= 100 ? 3 : (heading >= 10 ? 2 : 1);
    int width = count * 4 - 1;
    for (int shadow = 0; shadow < 2; shadow++) {
        // shadow 0: the digit itself; 1: its shadow, one pixel right and down.
        int column = int(p.x) + width / 2 - shadow;
        int row = 2 - int(p.y) - shadow;
        if (column >= 0 && column < width && row >= 0 && row < 5 && column % 4 != 3) {
            int index = column / 4;
            int place = count - 1 - index;
            int digit = place == 2 ? heading / 100 : (place == 1 ? (heading / 10) % 10 : heading % 10);
            if (digitPixel(digit, column % 4, row)) {
                // Digits a touch brighter at the top of each glyph.
                vec3 text = COMPASS_TEXT * mix(0.85, 1.05, 1.0 - float(row) / 4.0);
                return shadow == 0 ? vec4(text, 1.0) : vec4(vec3(0.02, 0.04, 0.08), 0.75);
            }
        }
    }
    // Inside: fully see-through.
    return vec4(0.0);
}

// ENVG-B compass: a white heading tape (as on its display). Tape pixels, x across (0 = centre), y up (0 = the tape's line).
const int TAPE_HALF = 60;              // half its width (pixels)
const float TAPE_PX_PER_DEG = 2.0;     // so it spans +-30 degrees
const float TAPE_PIXEL = COMPASS_PIXEL * 0.62;
// 3 x 5 letters for the directions (same layout as DIGITS): N, E, S, W.
const int LETTERS[4] = int[4](24557, 31143, 31183, 23549);

// Whether letter l (0 N, 1 E, 2 S, 3 W) has a pixel at (column, row from the top).
bool letterPixel(int l, int column, int row) {
    return ((LETTERS[l] >> ((4 - row) * 3 + (2 - column))) & 1) == 1;
}

// Whether the direction name for 45-degree step k (0 N, 1 NE, ... 7 NW), centred on column 0 with its top row at
// y = top, has a pixel at (x, y).
bool tapeDirection(int k, int x, int y, int top) {
    // First and second letter (-1: none) of each direction.
    int first = (k == 0 || k == 1 || k == 7) ? 0 : ((k == 3 || k == 4 || k == 5) ? 2 : (k == 2 ? 1 : 3));
    int second = (k == 1 || k == 3) ? 1 : ((k == 5 || k == 7) ? 3 : -1);
    int count = second < 0 ? 1 : 2;
    int width = count * 4 - 1;
    int column = x + width / 2;
    int row = top - y;
    if (column < 0 || column >= width || row < 0 || row >= 5 || column % 4 == 3) {
        return false;
    }
    return letterPixel(column < 4 ? first : second, column % 4, row);
}

// Whether a number (1..3 digits, centred on column 0, its top row at y = top) has a pixel at (x, y).
bool tapeNumber(int value, int x, int y, int top) {
    int count = value >= 100 ? 3 : (value >= 10 ? 2 : 1);
    int width = count * 4 - 1;
    int column = x + width / 2;
    int row = top - y;
    if (column < 0 || column >= width || row < 0 || row >= 5 || column % 4 == 3) {
        return false;
    }
    int place = count - 1 - column / 4;
    int digit = place == 2 ? value / 100 : (place == 1 ? (value / 10) % 10 : value % 10);
    return digitPixel(digit, column % 4, row);
}

// The tape's ink at (x, y): its line, ticks every 5 degrees (taller every 10), the 10s numbered below the line, a
// pointer above the middle and the exact heading above that.
bool tapeInk(int x, int y, float heading) {
    if (abs(x) <= TAPE_HALF) {
        if (y == 0) {
            return true;
        }
        float degree = heading + float(x) / TAPE_PX_PER_DEG;
        float five = floor(degree / 5.0 + 0.5);
        if (x == int(floor((five * 5.0 - heading) * TAPE_PX_PER_DEG + 0.5))) {
            int height = mod(five, 2.0) < 0.5 ? 4 : 2;
            if (y >= 1 && y <= height) {
                return true;
            }
        }
        float ten = floor(degree / 10.0 + 0.5);
        int tickColumn = int(floor((ten * 10.0 - heading) * TAPE_PX_PER_DEG + 0.5));
        if (abs(tickColumn) <= TAPE_HALF - 4 && tapeNumber(int(mod(ten * 10.0, 360.0)), x - tickColumn, y, -3)) {
            return true;
        }
        // The directions (N, NE, E, ...) above the line, at their bearings.
        float eighth = floor(degree / 45.0 + 0.5);
        int directionColumn = int(floor((eighth * 45.0 - heading) * TAPE_PX_PER_DEG + 0.5));
        if (abs(directionColumn) <= TAPE_HALF - 4 && tapeDirection(int(mod(eighth, 8.0)), x - directionColumn, y, 10)) {
            return true;
        }
    }
    // Pointer: a small triangle pointing down at the middle, above the directions.
    if (y >= 12 && y <= 14 && abs(x) <= y - 12) {
        return true;
    }
    return tapeNumber(int(mod(floor(heading + 0.5), 360.0)), x, y, 20);
}

// The ENVG-B compass tape at this point: white with a dark drop shadow (rgb, coverage). anchor: the middle of its line.
vec4 compassTape(vec2 uv, vec2 anchor) {
    vec2 aspect = vec2(OutSize.x / OutSize.y, 1.0);
    vec2 p = floor((uv - anchor) * aspect / TAPE_PIXEL);
    int x = int(p.x);
    int y = int(p.y);
    if (abs(x) > TAPE_HALF + 8 || y < -9 || y > 21) {
        return vec4(0.0);
    }
    if (tapeInk(x, y, FusionHeading)) {
        return vec4(vec3(0.97), 1.0);
    }
    if (tapeInk(x - 1, y + 1, FusionHeading)) {
        return vec4(vec3(0.02), 0.7);
    }
    return vec4(0.0);
}

// IR marker colour: some red, exactly zero green and blue (8-bit). See IrTextures.java.
// Shader packs add ambient light, fog and colour grading, so there only clear red dominance is required.
// Visible laser beams (shader packs draw them fully lit): pure, bright colour. The tube's colour sensitivity would
// make every colour but green almost invisible, yet a laser is a bright point source for any image tube.
float isLaser(vec3 c) {
    if (shaderPackActive < 0.5) {
        return 0.0;
    }
    float maxC = max(c.r, max(c.g, c.b));
    float minC = min(c.r, min(c.g, c.b));
    float saturation = maxC > 0.0 ? (maxC - minC) / maxC : 0.0;
    // Low brightness threshold: far away the beam is thinner and dimmer, and should still reach as far as without NV.
    return smoothstep(0.85, 0.95, saturation) * smoothstep(0.12, 0.3, maxC);
}

float isInfrared(vec3 c) {
    if (shaderPackActive > 0.5) {
        return step(4.0 / 255.0, c.r) * step(c.g, c.r * 0.3) * step(c.b, c.r * 0.3);
    }
    return step(2.5 / 255.0, c.r) * (1.0 - step(0.5 / 255.0, c.g)) * (1.0 - step(0.5 / 255.0, c.b));
}

// Set from Java ~30 times per second, so every dot flickers independently and the pattern never loops.
uniform float noiseSeed;

// Integer hash (pcg3d): no sin() precision artefacts, no correlation between neighbouring cells.
uvec3 pcg3d(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y;
    return v;
}

vec3 hash3(vec2 cell, float seed) {
    uvec3 h = pcg3d(uvec3(ivec3(int(cell.x), int(cell.y), int(seed)) + ivec3(1 << 20)));
    return vec3(h) * (1.0 / 4294967295.0);
}

// Signed, centre-weighted value in [-1, 1]: mostly faint, occasionally strong, like tube speckle.
float speckle(vec3 h) {
    return h.x + h.y - 1.0;
}

// Round dots on a fixed grid of the given size, each with its own brightness and a little jitter.
float dotNoise(vec2 pixel, float cellPixels, float seed) {
    vec2 p = pixel / cellPixels;
    vec2 cell = floor(p);
    vec3 h = hash3(cell, seed);
    vec2 centre = 0.5 + (h.yz - 0.5) * (2.0 * NOISE_DOT_JITTER);
    float shape = 1.0 - smoothstep(NOISE_DOT_RADIUS - NOISE_DOT_EDGE, NOISE_DOT_RADIUS, length(fract(p) - centre));
    return speckle(hash3(cell + 7919.0, seed)) * shape * NOISE_DOT_GAIN;
}

// Independent grain for every pixel, used where the image is bright.
float pixelNoise(vec2 pixel, float cellPixels, float seed) {
    return speckle(hash3(floor(pixel / cellPixels), seed + 104729.0)) * NOISE_PIXEL_GAIN;
}

uniform sampler2D SurfaceSampler;   // the bare terrain, before light beams, particles and creatures
uniform sampler2D HandDepthSampler; // depth of the held item
uniform float SurfaceReady;

// What the thermal picture's structure comes from: the bare terrain, which no light touches, and the held item (but not
// the purely coloured beams and reticles drawn with it).
vec4 thermalScene(vec2 uv) {
    if (SurfaceReady < 0.5) {
        return texture(DiffuseSampler, uv);
    }
    if (texture(HandDepthSampler, uv).r < 1.0) {
        vec4 held = texture(DiffuseSampler, uv);
        float maxC = max(held.r, max(held.g, held.b));
        float minC = min(held.r, min(held.g, held.b));
        if (maxC < 0.02 || (maxC - minC) / maxC < 0.8) {
            return held;
        }
    }
    return texture(SurfaceSampler, uv);
}

// The thermal image at this point of a display (centre, half size in screen heights; its heat mask tile): white hot,
// or black hot.
vec3 thermalImage(vec2 uv, vec2 centre, vec2 halfSize, float tile, bool blackHot) {
    vec2 aspect = vec2(OutSize.x / OutSize.y, 1.0);
    // Every sensor pixel is one flat cell.
    vec2 local = clamp((uv - centre) * aspect / (2.0 * halfSize) + 0.5, 0.0, 0.9999);
    vec2 cell = floor(local * THERMAL_SENSOR);
    vec2 cellUv = centre + ((cell + 0.5) / THERMAL_SENSOR - 0.5) * 2.0 * halfSize / aspect;
    vec2 step1 = 2.0 * halfSize / aspect / THERMAL_SENSOR;
    vec3 weights = vec3(0.2126, 0.7152, 0.0722);
    // A thermal sensor is softer than the eye.
    vec3 c = (thermalScene(cellUv).rgb * 2.0
        + thermalScene(cellUv + vec2(step1.x, 0.0)).rgb + thermalScene(cellUv - vec2(step1.x, 0.0)).rgb
        + thermalScene(cellUv + vec2(0.0, step1.y)).rgb + thermalScene(cellUv - vec2(0.0, step1.y)).rgb) / 6.0;
    float l = dot(c, weights);
    // Brightness of the close surroundings: structure is the pixel relative to that, the same at any light level.
    float around = 0.0;
    for (int k = 0; k < 8; k++) {
        float a = float(k) * 0.785398;
        around += dot(thermalScene(cellUv + vec2(cos(a), sin(a)) * step1 * 2.0).rgb, weights);
    }
    around /= 8.0;
    float detail = clamp((l - around) / (around + 0.04 - 0.03 * SurfaceReady), -1.0, 1.0);
    // Material from the colour's hue (independent of its brightness): grey = stone/metal, green = plants, blue = water.
    float maxC = max(c.r, max(c.g, c.b));
    vec3 hue = c / max(maxC, 0.001);
    float reliable = smoothstep(SurfaceReady > 0.5 ? 0.2 : 0.02, SurfaceReady > 0.5 ? 0.4 : 0.06, maxC);
    float saturation = 1.0 - min(hue.r, min(hue.g, hue.b));
    // Too dark to tell by colour: walls count as stone, the ground doesn't, so light on them changes nothing.
    float guess = SurfaceReady > 0.5 ? texture(HeatMaskSampler, clipOnField(cellUv, centre, halfSize, tile)).a : 0.0;
    float mineral = mix(guess, 1.0 - smoothstep(0.12, 0.35, saturation), reliable);
    float plant = smoothstep(0.08, 0.3, hue.g - max(hue.r, hue.b)) * reliable;
    float water = smoothstep(0.15, 0.4, hue.b - max(hue.r, hue.g * 0.9)) * reliable;
    float heat = THERMAL_WORLD + ThermalEnvironment + THERMAL_DETAIL * detail + THERMAL_MINERAL * mineral
        - THERMAL_VEGETATION * plant - THERMAL_WATER * water;
    heat = (heat - THERMAL_WORLD) * THERMAL_CONTRAST + THERMAL_WORLD;
    if (SceneDepthReady > 0.5 && texture(SceneDepthSampler, cellUv).r >= 1.0 && !isFarTerrain(cellUv)) {
        heat = THERMAL_SKY;
    }
    // The mask: warm bodies and heat-giving blocks (r), glass, which heat doesn't pass (g), things that aren't terrain (b).
    vec4 mask = texture(HeatMaskSampler, clipOnField(cellUv, centre, halfSize, tile));
    bool held = SurfaceReady > 0.5 && texture(HandDepthSampler, cellUv).r < 1.0;
    if (mask.g > 0.5 && !held) {
        heat = THERMAL_GLASS + ThermalEnvironment;
    } else if (mask.b > 0.05 && !held) {
        heat = mask.b < 0.2 ? THERMAL_WORLD + ThermalEnvironment - THERMAL_WATER * THERMAL_CONTRAST
            : THERMAL_WORLD + ThermalEnvironment * THERMAL_CONTRAST + 0.14 * mask.b;
    }
    heat = max(heat, mask.r * 0.97);
    heat += (hash3(cell + centre * 997.0, noiseSeed).x - 0.5) * THERMAL_NOISE;
    heat = clamp(heat, 0.0, 1.0);
    return vec3(blackHot ? 1.0 - heat : heat) * THERMAL_BRIGHTNESS;
}

uniform vec4 VisibleBox;               // the part of the screen the goggles' view takes up: the rest is never seen

void main() {
    if (texCoord.x < VisibleBox.x || texCoord.y < VisibleBox.y || texCoord.x > VisibleBox.z || texCoord.y > VisibleBox.w) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }
    vec4 pixel = texture(DiffuseSampler, texCoord);
    // This point's tube: colour, specs and whether a tube is there at all.
    vec3 tubeShadow;
    vec3 tubeHighlight;
    float tubeGain;
    vec4 tubeSpec;
    float tubeLitAlone;
    float tubeAbc;
    float tubeLit = tubeColour(texCoord, tubeShadow, tubeHighlight, tubeGain, tubeSpec, tubeLitAlone, tubeAbc);
    // Lower resolution tubes give a softer image.
    vec3 seen = pixel.rgb;
    if (tubeSpec.z > 0.0) {
        vec2 soft = tubeSpec.z * TUBE_SOFTNESS_PIXELS / OutSize;
        vec3 around = texture(DiffuseSampler, texCoord + vec2(soft.x, 0.0)).rgb + texture(DiffuseSampler, texCoord - vec2(soft.x, 0.0)).rgb
            + texture(DiffuseSampler, texCoord + vec2(0.0, soft.y)).rgb + texture(DiffuseSampler, texCoord - vec2(0.0, soft.y)).rgb;
        seen = mix(seen, around * 0.25, min(tubeSpec.z, 1.0) * 0.6);
    }
    float sourceBrightness = dot(seen, colorSensitivity) / (colorSensitivity.r + colorSensitivity.g + colorSensitivity.b);
    // Local contrast: high-gain tubes separate nearby brightness differences more strongly, so hazy, flat distant
    // areas keep their detail. Relative to the surroundings (a ring of taps), as a ratio so it works in the dark too;
    // nothing below the reference gain, growing up to the top gain. Mostly in the distance (from ~90 blocks, full
    // beyond ~160), a little up close. Kept as a separate brightness offset added to the image only, so the noise
    // still sees the scene's own brightness.
    float localGain = smoothstep(0.4667, 1.3333, clamp(tubeSpec.y - 0.5333, 0.0, 1.3333)) * LocalContrastLevel;
    float localBoost = 0.0;
    if (localGain > 0.0) {
        float distanceWeight = 1.0;
        if (SceneDepthReady > 0.5) {
            float depth = texture(SceneDepthSampler, texCoord).r;
            if (depth < 1.0) {
                vec4 rel = InvViewProj * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
                distanceWeight = mix(LOCAL_CONTRAST_NEAR, 1.0, smoothstep(LOCAL_CONTRAST_FROM, LOCAL_CONTRAST_FULL, length(rel.xyz / rel.w)));
            }
        }
        localGain *= distanceWeight;
        vec2 ring = vec2(LOCAL_CONTRAST_RADIUS * OutSize.y / OutSize.x, LOCAL_CONTRAST_RADIUS);
        float mean = 0.0;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.785398;
            mean += dot(texture(DiffuseSampler, texCoord + vec2(cos(a), sin(a)) * ring).rgb, colorSensitivity);
        }
        mean /= 8.0 * (colorSensitivity.r + colorSensitivity.g + colorSensitivity.b);
        const float E = 0.003;
        float stretched = (mean + E) * pow((sourceBrightness + E) / (mean + E), 1.0 + LOCAL_CONTRAST * localGain) - E;
        localBoost = clamp(stretched, 0.0, sourceBrightness * 3.0 + 0.02) - sourceBrightness;
    }
    // Halo: a soft glow around bright lights, as big as the tube's halo (mm of a ~18 mm tube image).
    if (tubeSpec.w > 0.0) {
        float tubePixels = 39.0 / 328.0 * TubeBounds.z * OutSize.x;
        float haloPixels = tubeSpec.w / 18.0 * tubePixels;
        float halo = 0.0;
        for (int i = 0; i < 16; i++) {
            float ring = i < 8 ? 0.5 : 1.0;
            float angle = float(i) * 0.785398 + (i < 8 ? 0.0 : 0.392699);
            vec4 around = texture(DiffuseSampler, texCoord + vec2(cos(angle), sin(angle)) * haloPixels * ring / OutSize);
            float bright = dot(around.rgb, colorSensitivity) / (colorSensitivity.r + colorSensitivity.g + colorSensitivity.b);
            halo += smoothstep(HALO_THRESHOLD, 1.0, bright) * around.a * (i < 8 ? 1.0 : 0.6);
        }
        sourceBrightness += halo / 12.8 * HALO_STRENGTH * (1.0 - smoothstep(0.25, 0.7, ambientIllumination));
    }
    // Infrared sources (IR laser beams use the marker colour: red with green = blue = 0) are invisible to the eye
    // but very bright to the tube, whatever the ambient light.
    // Pixels the focus pass flagged as reticle (alpha < 1) are no beams: a crisp red dot is just as pure a red.
    // Under shader packs a beam is as bright to the tube as a green laser (which its colour alone makes ~0.65).
    float beamBrightness = shaderPackActive > 0.5 ? IR_BRIGHTNESS_SHADER : IR_BRIGHTNESS;
    sourceBrightness = max(sourceBrightness, max(isInfrared(pixel.rgb), isLaser(pixel.rgb)) * pixel.a * beamBrightness);
    // Laser beams are only a pixel or two wide; the tube makes them bloom into a soft glowing line.
    // Under shader packs it matches the pack's own bloom on bright lasers (e.g. green), which the dim IR beam doesn't get.
    float irGlow = 0.0;
    vec2 texel = 1.0 / OutSize;
    float glowRadius = shaderPackActive > 0.5 ? IR_GLOW_RADIUS_SHADER : IR_GLOW_RADIUS;
    // Three rings of 8 taps (each ring turned a little), weighted so the glow fades out smoothly.
    for (int i = 0; i < 24 && LaserGlowLevel > 0.5; i++) {
        int ring = i / 8;
        float angle = float(i) * 0.785398 + float(ring) * 0.261799;
        float dist = glowRadius * (float(ring) + 1.0) / 3.0;
        vec4 around = texture(DiffuseSampler, texCoord + vec2(cos(angle), sin(angle)) * dist * texel);
        irGlow += max(isInfrared(around.rgb), isLaser(around.rgb)) * around.a * (ring == 0 ? 1.0 : (ring == 1 ? 0.6 : 0.3));
    }
    sourceBrightness += min(irGlow / 4.0, 1.0) * (shaderPackActive > 0.5 ? IR_GLOW_SHADER : IR_GLOW);
    // Reticles (flagged by the focus pass through alpha) glow on their own: keep them bright over dark backgrounds.
    float reticle = 1.0 - pixel.a;
    // The boost follows the pixel's own brightness: the core glows strongly, the soft glow around it gently.
    float reticleGlow = smoothstep(0.05, 0.8, max(pixel.r, max(pixel.g, pixel.b)));
    sourceBrightness = max(sourceBrightness * (1.0 - reticle * RETICLE_DIM), reticle * reticleGlow * RETICLE_BRIGHTNESS);
    float historyBrightness = clamp(texture(BrightnessSampler, texCoord).r, 0.0, 1.0);
    // What the player looks at: the screen centre and a small ring around it. Reticle pixels (alpha < 1) don't
    // count: when aiming, a red dot sits right in the centre and would read as looking into a light, which switches
    // the noise off.
    float viewedLight = 0.0;
    float aspect = OutSize.y / OutSize.x;
    for (int i = 0; i < 9; i++) {
        float angle = float(i) * 0.785398;
        vec2 at = vec2(0.5) + (i == 8 ? vec2(0.0) : vec2(cos(angle) * aspect, sin(angle)) * 0.06);
        vec4 viewed = texture(DiffuseSampler, at);
        float viewedBrightness = dot(viewed.rgb, colorSensitivity) / (colorSensitivity.r + colorSensitivity.g + colorSensitivity.b);
        float viewedHistory = clamp(texture(BrightnessSampler, at).r, 0.0, 1.0);
        viewedLight = max(viewedLight, max(viewedBrightness, viewedHistory) * viewed.a);
    }
    float brightness = max(max(sourceBrightness, historyBrightness), ambientLight);
    float lightFactor = smoothstep(NOISE_BRIGHTNESS_MIN, NOISE_BRIGHTNESS_MAX, brightness);
    // Calibrate opacity independently of the established cell-size response. Usable
    // local illumination starts reducing intensity even below the scene's black floor.
    float noiseLightFactor = max(max(lightFactor, smoothstep(NOISE_BRIGHTNESS_MIN, NOISE_INTENSITY_BRIGHTNESS_MAX, max(sourceBrightness, historyBrightness))), smoothstep(0.0, NOISE_INTENSITY_BRIGHTNESS_MAX, ambientIllumination));
    float darkness = pow(1.0 - noiseLightFactor, NOISE_RESPONSE_CURVE);
    darkness *= 1.0 - MAX_DARKNESS_NOISE_REDUCTION * pow(darkness, MAX_DARKNESS_REDUCTION_POWER);
    float directLightSuppression = 1.0 - smoothstep(DIRECT_LIGHT_MIN, DIRECT_LIGHT_MAX, viewedLight);
    float ambientBaseline = NOISE_UNLIT_BASELINE * (1.0 - smoothstep(NOISE_BASELINE_AMBIENT_MIN, NOISE_BASELINE_AMBIENT_MAX, ambientIllumination));
    float noiseOpacity = max(mix(NOISE_MIN_OPACITY, NOISE_MAX_OPACITY, darkness), ambientBaseline);
    // Two fixed grids blended by brightness (a cell size that varies per pixel draws moire lines).
    vec2 pixelPos = texCoord * OutSize;
    // Lower SNR tubes have coarser scintillation, growing smoothly with the noise scale (constant within a tube's area).
    float grainSize = clamp(max(tubeSpec.x, 0.01), 0.75, 4.0);
    // Low SNR tubes keep their coarse dots in lit areas too (good tubes turn to fine grain there), and keep a minimum of
    // visible noise even outdoors.
    float grainLight = lightFactor / sqrt(max(tubeSpec.x, 1.0));
    float grain = mix(dotNoise(pixelPos, NOISE_DARK_CELL_PIXELS * grainSize, noiseSeed),
        mix(pixelNoise(pixelPos, NOISE_BRIGHT_CELL_PIXELS * max(1.0, floor(grainSize)), noiseSeed),
            pixelNoise(pixelPos, NOISE_BRIGHT_CELL_PIXELS * max(1.0, floor(grainSize) + 1.0), noiseSeed), grainSize < 1.0 ? 0.0 : fract(grainSize)), grainLight);
    noiseOpacity = max(noiseOpacity, LOW_SNR_NOISE_FLOOR * clamp(tubeSpec.x - 1.0, 0.0, 3.0));
    float noise = grain * NOISE_SOFTNESS * noiseOpacity * directLightSuppression * noiseStrength * tubeSpec.x * NoiseLevel;
    float anom = step(1.0 - anomalyChance, hash3(floor(pixelPos), noiseSeed + 15485863.0).x);
    // Tube gain: how much of the scene's light the tube turns into image brightness (a low-gain tube is darker overall).
    // Tube gain to image brightness, one smooth curve in steps the eye sees as even (the eye judges brightness by
    // ratios): from 6 % at 20k up to 2.25x at 70k (the same top as before), each 5k more gain brightening by a gently shrinking ratio
    // (about 2.4x at the bottom, 1.4x near the top). ~19 % at 37.5k, ~77 % at 50k, ~160 % at 60k.
    float gainD = clamp(tubeSpec.y - 0.5333, 0.0, 1.3333);
    float tubeGainFactor = exp(-2.813 + 4.7365 * gainD - 1.5135 * gainD * gainD);
    // Tubes below the reference gain 10 % darker, easing out towards the reference (the top stays as it is).
    tubeGainFactor *= mix(0.9, 1.0, smoothstep(0.0, 0.4667, gainD));
    // Automatic brightness control (ABC), as in real tubes: the power supply holds the screen brightness down, so a
    // bright view is turned down to about the brightness of a dark one instead of washing out. Each tube measures the
    // mean light in its own part of the view (night_vision_abc pass, followed smoothly over time) and its gain is held
    // so that this light times the gain stays below ABC_HOLD: high-gain tubes are turned down the most, low-gain tubes
    // hardly ever reach it. A soft limit, so the gain never bends visibly where the control takes over.
    float abcGain = ABC_HOLD / max(tubeAbc, 0.001);
    tubeGainFactor = pow(pow(tubeGainFactor, -ABC_SOFTNESS) + pow(abcGain, -ABC_SOFTNESS), -1.0 / ABC_SOFTNESS);
    float finalVal = log(max(sourceBrightness + localBoost + noise, 0.0) * amplification * tubeGainFactor + 1.0) / log(amplification + 1.0);
    finalVal = min(finalVal, 1.0);
    // Contrast follows the gain: low-gain tubes look flat (blacks slightly lifted), high-gain tubes punchy (deeper
    // shadows, brighter highlights). A curve through 0, the pivot and 1, so nothing clips; ~unchanged at 37.5k.
    float contrast = 1.0 + (gainD - 0.4667) * 0.45;
    const float CONTRAST_PIVOT = 0.3;
    finalVal = finalVal < CONTRAST_PIVOT
        ? CONTRAST_PIVOT * pow(max(finalVal, 0.0) / CONTRAST_PIVOT, contrast)
        : 1.0 - (1.0 - CONTRAST_PIVOT) * pow(max(1.0 - finalVal, 0.0) / (1.0 - CONTRAST_PIVOT), contrast);
    finalVal = mix(finalVal, max(historyBrightness, finalVal), 0.75);
    // Thermal shown in colour on top of the tube image (fusion goggles), and the fusion compass.
    float fusion = 0.0;
    vec4 compassColor = vec4(0.0);
    vec3 thermalColour = vec3(0.0);
    float thermalCover = 0.0;
    if (ClipOnActive > 0.5) {
        vec4 clipOnFields[4] = vec4[4](ClipOnField0, ClipOnField1, ClipOnField2, ClipOnField3);
        vec4 clipOnSizes[4] = vec4[4](ClipOnSize0, ClipOnSize1, ClipOnSize2, ClipOnSize3);
        vec2 aspect = vec2(OutSize.x / OutSize.y, 1.0);
        for (int i = 0; i < 4; i++) {
            vec4 field = clipOnFields[i];
            if (field.z < 0.5) {
                continue;
            }
            vec2 halfSize = clipOnSizes[i].xy;
            bool fused = clipOnSizes[i].z > 0.5;
            float tile = fused ? -1.0 : float(i);
            vec2 offset = (texCoord - field.xy) * aspect;
            float fromCentre = length(offset);
            if (clipOnSizes[i].w > 0.5) {
                // A thermal monocular's display (bridge mount): the whole thermal image in its rectangle.
                float inDisplay = step(abs(offset.x), halfSize.x) * step(abs(offset.y), halfSize.y);
                if (inDisplay > 0.0) {
                    // Two thermals (binocular): where their displays overlap, the images blend.
                    thermalColour += thermalImage(texCoord, field.xy, halfSize, tile, field.w > 0.5);
                    thermalCover += 1.0;
                }
                continue;
            }
            // Clip-ons: a round field; fusion goggles: a rectangle.
            float inField = fused
                ? step(abs(offset.x), halfSize.x) * step(abs(offset.y), halfSize.y)
                : 1.0 - smoothstep(halfSize.x - 0.004, halfSize.x, fromCentre);
            if (inField > 0.0) {
                float thermal = clipOnOutline(texCoord, field.xy, halfSize, tile) * CLIP_ON_OUTLINE;
                if (field.w > 0.5) {
                    // Highlight: hot things filled in completely (their edge still drawn brightest).
                    float hot = step(CLIP_ON_HOT, texture(HeatMaskSampler, clipOnField(texCoord, field.xy, halfSize, tile)).r);
                    thermal = max(hot * CLIP_ON_FILL, thermal);
                }
                if (fused) {
                    fusion = max(fusion, thermal * inField);
                } else {
                    finalVal = max(finalVal, thermal * inField);
                }
            }
            if (fused && FusionCompass > 0.5) {
                // Compass at the top edge of the thermal field: the F-PANO's round one, or the ENVG-B's tape.
                vec4 c = FusionCompassStyle > 0.5
                    ? compassTape(texCoord, field.xy + vec2(0.0, halfSize.y - 23.0 * TAPE_PIXEL))
                    : compass(texCoord, field.xy + vec2(0.0, halfSize.y - COMPASS_RADIUS * 0.35));
                compassColor = c.a > compassColor.a ? c : compassColor;
            } else if (!fused) {
                float ring = 1.0 - smoothstep(0.0, 0.0035, abs(fromCentre - halfSize.x));
                finalVal = max(finalVal, ring * CLIP_ON_RING);
            }
        }
    }

    if (thermalCover > 1.0) {
        thermalColour /= thermalCover;
        thermalCover = 1.0;
    }
    float phosphorLevel = clamp(finalVal * tubeGain, 0.0, 1.0);
    vec3 tint = mix(tubeShadow, tubeHighlight, smoothstep(0.15, 0.9, phosphorLevel));
    fragColor = mix(vec4(tint * phosphorLevel, 1.0), vec4(1.0), anom * anomalyStrength * SparkleLevel);
    // No tube there: no image at all.
    // Where a thermal display lies over the tube image they share the view; elsewhere the tube image is seen in full.
    fragColor.rgb *= mix(tubeLitAlone, tubeLit, thermalCover);
    fragColor.rgb = mix(fragColor.rgb, FUSION_GOLD * (0.75 + 0.25 * fusion), fusion);
    fragColor.rgb = mix(fragColor.rgb, compassColor.rgb, compassColor.a);
    // Burnt-in blemishes: dead spots of the tube, black whatever the image.
    fragColor.rgb *= 1.0 - blemish(texCoord);
    // A thermal monocular's display: in its own circle it is all there is; where its circle overlaps a night vision
    // one, the two images blend, as two different tubes do.
    // The tube image already has its share of the view (tubeLit: all of it in its own circle, half where the circles
    // overlap, none in the thermal's own circle); the thermal display takes the rest.
    if (thermalCover > 0.0) {
        fragColor.rgb += thermalColour * thermalCover * (1.0 - tubeLit);
    }
}
