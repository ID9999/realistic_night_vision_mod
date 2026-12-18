#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D BrightnessCopySampler;

uniform float Time;
uniform float speed;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 source = texture(DiffuseSampler, texCoord);
    vec3 pixel = source.rgb;
    // Reticles (flagged by the focus pass through alpha < 1) barely feed the afterglow, so a red dot doesn't burn in.
    pixel *= 1.0 - (1.0 - source.a) * 0.6;
    vec4 history = texture(BrightnessCopySampler, texCoord);
    float inBrightness = history.r + history.b / 255.0;
    float inTime = history.g;
    float delta = Time >= inTime ? Time - inTime : Time + 1.0 - inTime;
    float redSens = 0.15;
    float greenSens = 1.0;
    float blueSens = 0.4;
    float texBrightness = (pixel.r * redSens + pixel.g * greenSens + pixel.b * blueSens) / (redSens + greenSens + blueSens);
    texBrightness = (texBrightness * texBrightness * texBrightness * texBrightness * 4.0) - 0.1;
    float next = clamp(mix(inBrightness, texBrightness, clamp(delta * speed, 0.0, 1.0)), 0.0, 1.0);
    // The target has 8 bits per channel: a slow fade (low-grade tubes) moves less than one step per frame and would
    // get stuck. So the value is kept with 16 bits: red holds the coarse steps (what other passes read), blue the
    // fine remainder.
    float scaled = next * 255.0;
    float coarse = floor(scaled);
    fragColor = vec4(coarse / 255.0, Time, scaled - coarse, 1.0);
}
