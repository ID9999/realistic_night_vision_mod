#version 150

// Night vision tubes are focused at a distance: very close things (hands, held items, a wall in your face)
// are blurred before the image is intensified. Glowing things (red dot reticles, lamps) stay crisp.

uniform sampler2D DiffuseSampler;
uniform sampler2D MainDepthSampler;    // post-time main depth: only the hand without shader packs
uniform sampler2D SceneDepthSampler;   // world depth captured before the hand was drawn
uniform mat4 InvViewProj;
uniform vec2 OutSize;
uniform float FocusEnabled;
uniform float BlurStrength;            // the world's setting: 0 = no blur .. 1 = full
uniform vec4 VisibleBox;               // the part of the screen the goggles' view takes up: the rest is never seen
uniform float HandDetect;              // 0 under shader packs: main depth then holds the whole scene
uniform float AmbientLight;            // light level at the player, 0 (dark) .. 1 (daylight)

in vec2 texCoord;
out vec4 fragColor;

// Distance (blocks) up to which things are fully out of focus, and where they become sharp again.
const float NEAR_BLUR_FULL = 1.0;
const float NEAR_BLUR_END = 3.0;
// Blur radius as a fraction of the screen height. Strong enough that iron sights are unusable;
// emissive red dot reticles stay sharp (see glow()).
const float BLUR_RADIUS = 0.024;
const int TAPS = 64;
const int SCOUTS = 16;
// Shader packs only: how far (in blur radii) a reticle keeps the sight window around it clear.
const float RETICLE_WINDOW_REACH = 3.0;
// Hand pixels less opaque than this are see-through sight glass.
const float GLASS_MAX_OPACITY = 0.3;
// Hand pixels at least this saturated are treated as reticle (kept sharp); fully from the second value.
const float RETICLE_MIN_SATURATION = 0.5;
const float RETICLE_FULL_SATURATION = 0.7;
// How strongly a close object's blur spreads onto its surroundings (1 = a fully soft edge, like real defocus).
// Without this, the outline of an iron sight post stays crisp against the sharp background and remains usable.
const float SPILL = 1.0;
const float GOLDEN_ANGLE = 2.39996323;

// x: 1 = fully out of focus (very close), 0 = in focus.
// y: 1 = see-through sight glass (part of the held item, but mostly transparent).
vec2 focusSample(vec2 uv) {
    float mainDepth = texture(MainDepthSampler, uv).r;
    float depth;
    if (HandDetect > 0.5) {
        // Alpha was cleared before the hand was drawn, so it now holds the hand's opacity: solid gun parts /
        // iron sights are blurred, see-through sight glass shows the sharp scene behind it.
        if (mainDepth < 1.0) {
            float opacity = texture(DiffuseSampler, uv).a;
            return vec2(smoothstep(0.3, 0.75, opacity), 1.0 - step(GLASS_MAX_OPACITY, opacity));
        }
        depth = texture(SceneDepthSampler, uv).r;
    } else {
        depth = mainDepth;
    }
    if (depth >= 1.0) {
        return vec2(0.0);
    }
    vec4 rel = InvViewProj * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return vec2(1.0 - smoothstep(NEAR_BLUR_FULL, NEAR_BLUR_END, length(rel.xyz / rel.w)), 0.0);
}

// Glow only stands out in the dark: in daylight, bright and colourful pixels are just lit surfaces, so the
// brightness-based glow checks fade out as the surroundings get lighter.
float darkOnly() {
    // Fully off from 0.45: at sunrise/sunset (~0.5) the low sun lights the gun bright orange, which would otherwise pass
    // as glowing and stay sharp. Night is ~0.2.
    return 1.0 - smoothstep(0.25, 0.45, AmbientLight);
}

// Emissive-looking pixels: bright and saturated (red dots, flames, lamps). Plain bright pixels don't count: in a
// bright scene those are just lit surfaces (e.g. the gun) that should still be out of focus.
float glow(vec3 c) {
    float maxC = max(c.r, max(c.g, c.b));
    float minC = min(c.r, min(c.g, c.b));
    float saturation = maxC > 0.0 ? (maxC - minC) / maxC : 0.0;
    return darkOnly() * smoothstep(0.6, 0.9, maxC) * smoothstep(0.25, 0.6, saturation);
}

// Reticle-like hand pixels: strongly coloured (red/green/blue dots and their soft glowing edges).
// Gun bodies (black/grey/tan) aren't saturated enough to count.
float reticle(vec2 uv, vec3 c) {
    if (HandDetect < 0.5 || texture(MainDepthSampler, uv).r >= 1.0) {
        return 0.0;
    }
    float maxC = max(c.r, max(c.g, c.b));
    float minC = min(c.r, min(c.g, c.b));
    float saturation = maxC > 0.0 ? (maxC - minC) / maxC : 0.0;
    return smoothstep(RETICLE_MIN_SATURATION, RETICLE_FULL_SATURATION, saturation) * smoothstep(0.06, 0.2, maxC);
}

// Shader packs only: the sight glass can't be detected there, so a glowing coloured reticle marks the sight window
// instead. Brighter and more saturated than gun parts; no hand check (none is available under shader packs).
float reticleMarker(vec2 uv, vec3 c) {
    if (HandDetect > 0.5) {
        return 0.0;
    }
    // Measured under Complementary: the reticle core is bloomed almost white (251,207,196), its glow is reddish
    // (65,38,40 .. 115,75,75), the night background neutral (24,26,26). What core and glow share is red clearly above
    // green and blue, so detect red excess - smoothly, so core and glow are one reticle and not a patchwork.
    float redExcess = c.r - max(c.g, c.b);
    // Only near the screen centre, where the reticle is when aiming: red flowers or a red sky elsewhere don't count.
    vec2 fromCentre = (uv - 0.5) * vec2(OutSize.x / OutSize.y, 1.0);
    float nearCentre = 1.0 - smoothstep(0.12, 0.22, length(fromCentre));
    // A reticle is either pale red (bloomed: core 0.82, glow 0.6 .. 0.65 green/blue relative to red) or bright red (crisp
    // while the gun is still). The IR beam is a dim, deep red (e.g. 88,19,11: 0.22, red 0.35) and must not count - or
    // a beam crossing the centre would clear the gun's blur.
    float paleness = max(c.g, c.b) / max(c.r, 0.001);
    float reticleRed = max(smoothstep(0.3, 0.45, paleness), smoothstep(0.5, 0.7, c.r));
    // A reticle's green and blue are about equal (115,75,75 / 251,207,196 / 255,0,0); warm lamp light is orange (green
    // far above blue, e.g. 207,102,49) and must not count, or looking at a light would clear the gun's blur.
    float orange = abs(c.g - c.b) / max(redExcess, 0.001);
    float pureRed = 1.0 - smoothstep(0.3, 0.45, orange);
    // No darkness limit here (unlike glow()): standing in light, e.g. next to a torch, would blur the reticle. The
    // colour checks above already keep sunlit orange guns and lamp light out.
    return nearCentre * reticleRed * pureRed * smoothstep(0.02, 0.1, redExcess);
}

// Laser beams: a bright, almost perfectly pure colour (e.g. the green beam 0,165,0). A laser is a sharp line of light,
// not part of the gun, so it isn't defocused. Only the beam itself counts - its dimmer glow halo is blurred normally,
// so it doesn't open see-through holes in the gun's blur.
float laserBeam(vec3 c) {
    float maxC = max(c.r, max(c.g, c.b));
    float minC = min(c.r, min(c.g, c.b));
    float saturation = maxC > 0.0 ? (maxC - minC) / maxC : 0.0;
    return smoothstep(0.85, 0.95, saturation) * smoothstep(0.4, 0.55, maxC);
}

// Glowing things (reticles, emissive parts, very bright light) are not blurred and don't smear into their
// neighbourhood. Everything else is blurred normally, with a smooth transition at every edge.
float emissiveSource(vec2 uv, vec3 c) {
    if (HandDetect < 0.5) {
        // Shader packs: IR beams are drawn with a glowing material there, so they need no help here - and they are
        // blurred like everything else close by (keeping them sharp cut see-through holes into the gun's blur).
        // Their glow is red-dominant (green and blue well below red); that alone doesn't count as glowing.
        float infraredLike = step(4.0 / 255.0, c.r) * step(c.g, c.r * 0.3) * step(c.b, c.r * 0.3) * (1.0 - step(0.45, c.r));
        // The reticle marker keeps the reticle itself sharp, even over a dark background.
        return max(glow(c) * (1.0 - infraredLike), reticleMarker(uv, c));
    }
    // IR marker colour (IR laser beams): red with exactly zero green and blue. Kept sharp and unmixed, so the
    // night vision pass still recognises it right next to the gun.
    float infrared = step(2.5 / 255.0, c.r) * (1.0 - step(0.5 / 255.0, c.g)) * (1.0 - step(0.5 / 255.0, c.b));
    return max(max(glow(c), reticle(uv, c)), infrared);
}

float emissive(vec2 uv, vec3 c) {
    return max(emissiveSource(uv, c), laserBeam(c));
}

void main() {
    vec3 sharp = texture(DiffuseSampler, texCoord).rgb;
    if (FocusEnabled < 0.5) {
        fragColor = vec4(sharp, 1.0);
        return;
    }

    if (texCoord.x < VisibleBox.x || texCoord.y < VisibleBox.y || texCoord.x > VisibleBox.z || texCoord.y > VisibleBox.w) {
        fragColor = vec4(sharp, 1.0);
        return;
    }

    if (BlurStrength <= 0.0) {
        // No blur, but the night vision pass still needs to know the reticles.
        fragColor = vec4(sharp, 1.0 - max(reticle(texCoord, sharp), reticleMarker(texCoord, sharp)));
        return;
    }

    vec2 own = focusSample(texCoord);
    // Nothing close anywhere around: nothing to blur (a quick look, so most of the view is spared the taps below).
    if (own.x + own.y <= 0.0) {
        float close = 0.0;
        for (int i = 0; i < SCOUTS; i++) {
            float r = sqrt((float(i) + 0.5) / float(SCOUTS));
            float a = float(i) * GOLDEN_ANGLE;
            vec2 s = focusSample(texCoord + vec2(cos(a), sin(a)) * r * vec2(BLUR_RADIUS * 1.15 * OutSize.y) / OutSize);
            close += s.x + s.y;
        }
        if (close <= 0.0) {
            fragColor = vec4(sharp, 1.0 - max(reticle(texCoord, sharp), reticleMarker(texCoord, sharp)));
            return;
        }
    }
    float spill = 0.0;
    // Sight glass keeps the view through a red dot clear. Its protection fades out smoothly around it, so a sight
    // window that is only partly covered by glass (e.g. the EOTech's reticle quad) shows no hard edge.
    float protection = max(own.y, reticleMarker(texCoord, sharp));
    vec2 radius = vec2(BLUR_RADIUS * OutSize.y) / OutSize;
    vec3 sum = sharp;
    float weightSum = 1.0;
    for (int i = 0; i < TAPS; i++) {
        float r = sqrt((float(i) + 0.5) / float(TAPS));
        float a = float(i) * GOLDEN_ANGLE;
        vec2 uv = texCoord + vec2(cos(a), sin(a)) * r * radius;
        // A defocused object's blur spreads past its own edge, fading out over the blur radius, so its outline
        // becomes a soft gradient. Checked on every tap so thin posts aren't missed.
        vec2 s = focusSample(uv);
        vec3 c = texture(DiffuseSampler, uv).rgb;
        spill = max(spill, s.x * SPILL * (1.0 - r));
        // Sight glass protects its surroundings from the frame's blur, fading out smoothly.
        protection = max(protection, s.y * (1.0 - r));
        if (HandDetect < 0.5) {
            // Shader packs: a reticle marks the sight window instead, over a wider area so it covers the window.
            vec2 markerUv = texCoord + vec2(cos(a), sin(a)) * r * radius * RETICLE_WINDOW_REACH;
            protection = max(protection, reticleMarker(markerUv, texture(DiffuseSampler, markerUv).rgb) * (1.0 - r));
        }
        // Glowing samples are left out, so a reticle never smears into a solid blob around itself.
        float w = 1.0 - emissive(uv, c);
        sum += c * w;
        weightSum += w;
    }

    float blurAmount = max(own.x, spill * (1.0 - protection));
    if (HandDetect < 0.5) {
        // Shader packs: the sight glass itself counts as "close" there, so the protection also cancels its own blur.
        blurAmount *= 1.0 - protection;
    }
    vec3 result = mix(sharp, sum / weightSum, blurAmount * BlurStrength);
    // Glowing things themselves stay crisp.
    result = mix(result, sharp, emissive(texCoord, sharp));
    // Tell the night vision pass which pixels are reticle (alpha < 1), so it can keep a red dot bright even over a
    // dark background (the tube barely responds to red otherwise).
    float reticleFlag = max(reticle(texCoord, sharp), reticleMarker(texCoord, sharp));
    fragColor = vec4(result, 1.0 - reticleFlag);
}
