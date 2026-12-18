package com.victoryfirestudios.realisticnightvision.client;

/** GLSL for the thermal (white hot) scope image. See {@link ThermalScope}. */
final class ThermalShaders {
   private ThermalShaders() {
   }

   /** One triangle covering the whole target, no vertex data needed. */
   static final String VERTEX = """
      #version 150
      out vec2 uv;
      void main() {
          vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
          uv = p;
          gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
      }
      """;

   /**
    * Heat mask of the main view for the clip-on imager: only the hottest things (warm bodies, heat-giving blocks),
    * 0 elsewhere. Same line-of-sight tests as the scope image.
    */
   static final String MASK_FRAGMENT = """
      #version 150
      uniform sampler2D Depth;
      uniform mat4 InvViewProj;
      uniform int EntityCount;
      uniform vec3 EntityMin[128];
      uniform vec3 EntityMax[128];
      uniform float EntityHeat[128];
      uniform int SourceCount;
      uniform vec4 Sources[256];
      uniform vec4 Region;               // the clip-on's field on screen: min uv (xy) and size (zw)

      uniform sampler2D Scene;
      uniform sampler2D SurfaceDepth;    // the bare terrain (before beams, particles, creatures)
      uniform sampler2D GlassDepth;
      uniform float SurfaceReady;
      uniform float GlassReady;

      vec3 positionAt(vec2 at, float depth) {
          vec4 p = InvViewProj * vec4(at * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
          return p.xyz / p.w;
      }

      // Long wave infrared doesn't pass glass: whether a pane is the nearest thing here.
      bool behindGlass(vec2 at, float depth, float pixelDistance) {
          if (GlassReady < 0.5) {
              return false;
          }
          float glass = texture(GlassDepth, at).r;
          if (glass >= 1.0) {
              return false;
          }
          return depth >= 1.0 || length(positionAt(at, glass)) < pixelDistance + 0.01 + pixelDistance * 0.0005;
      }

      // A thin, purely coloured line in front of everything around it: a laser beam.
      bool isBeam(vec2 at, vec3 colour, float pixelDistance, vec2 pixel) {
          float maxC = max(colour.r, max(colour.g, colour.b));
          float minC = min(colour.r, min(colour.g, colour.b));
          if (maxC < 0.02 || (maxC - minC) / maxC < 0.8) {
              return false;
          }
          float limit = pixelDistance * 1.02 + 0.05;
          vec2 dx = vec2(pixel.x, 0.0);
          vec2 dy = vec2(0.0, pixel.y);
          bool acrossX = length(positionAt(at + dx, texture(Depth, at + dx).r)) > limit && length(positionAt(at - dx, texture(Depth, at - dx).r)) > limit;
          bool acrossY = length(positionAt(at + dy, texture(Depth, at + dy).r)) > limit && length(positionAt(at - dy, texture(Depth, at - dy).r)) > limit;
          return acrossX || acrossY;
      }

      // 1 for an upright surface, 0 for level ground.
      float wallness(vec2 at, vec3 pos, vec2 pixel) {
          vec2 dx = vec2(pixel.x, 0.0);
          vec2 dy = vec2(0.0, pixel.y);
          vec3 n = cross(positionAt(at + dx, texture(Depth, at + dx).r) - pos, positionAt(at + dy, texture(Depth, at + dy).r) - pos);
          float size = length(n);
          return size > 1.0e-9 ? 1.0 - smoothstep(0.3, 0.7, abs(n.y / size)) : 0.0;
      }

      // Something that isn't bare terrain (a creature, an item, a chest, water): its shape only, no picture of it, so
      // light on it doesn't show. 0.3 .. 1 by the way it faces, 0.1 for water.
      float objectShade(vec2 at, vec3 pos, vec3 colour, vec2 pixel) {
          float maxC = max(colour.r, max(colour.g, colour.b));
          if (maxC > 0.03 && colour.b - max(colour.r, colour.g * 0.9) > 0.2 * maxC) {
              return 0.1;
          }
          vec2 dx = vec2(pixel.x, 0.0);
          vec2 dy = vec2(0.0, pixel.y);
          vec3 a = positionAt(at + dx, texture(Depth, at + dx).r) - pos;
          vec3 b = positionAt(at + dy, texture(Depth, at + dy).r) - pos;
          vec3 n = cross(a, b);
          float size = length(n);
          n = size > 1.0e-9 ? n / size : vec3(0.0, 1.0, 0.0);
          return 0.3 + 0.7 * clamp(0.5 + 0.5 * dot(n, normalize(vec3(0.35, 0.8, 0.5))), 0.0, 1.0);
      }

      in vec2 uv;
      out vec4 fragColor;

      // 1 if the surface this pixel shows belongs to the heat-giving block centred at c (camera-relative): it lies on
      // the block's camera-facing side or inside it (a torch, a lava surface), not on its far side (the wall a torch
      // hangs on, which only borders the block).
      float onSource(vec3 c, vec3 ray, float pixelDistance, float tolerance) {
          vec3 inverse = 1.0 / ray;
          vec3 t0 = (c - 0.5) * inverse;
          vec3 t1 = (c + 0.5) * inverse;
          vec3 tNear = min(t0, t1);
          vec3 tFar = max(t0, t1);
          float enter = max(max(tNear.x, tNear.y), tNear.z);
          float leave = min(min(tFar.x, tFar.y), tFar.z);
          if (leave <= max(enter, 0.0)) {
              return 0.0;
          }
          return step(enter - tolerance, pixelDistance) * step(pixelDistance, leave - 0.03);
      }

      void main() {
          // Each texel of the mask is one sensor pixel of the clip-on's field.
          vec2 screen = Region.xy + uv * Region.zw;
          float depth = texture(Depth, screen).r;
          if (depth >= 1.0) {
              fragColor = vec4(0.0, behindGlass(screen, depth, 0.0) ? 1.0 : 0.0, 0.0, 1.0);
              return;
          }
          vec4 p = InvViewProj * vec4(screen * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
          vec3 pos = p.xyz / p.w;
          float pixelDistance = length(pos);
          if (behindGlass(screen, depth, pixelDistance)) {
              fragColor = vec4(0.0, 1.0, 0.0, 1.0);
              return;
          }
          // Beams are no obstacle: what lies behind them is seen.
          float object = 0.0;
          bool beam = false;
          if (SurfaceReady > 0.5) {
              float surface = texture(SurfaceDepth, screen).r;
              float surfaceDistance = length(positionAt(screen, surface));
              if (surfaceDistance > pixelDistance + 0.03 + pixelDistance * 0.002) {
                  vec2 size = vec2(textureSize(Depth, 0));
                  vec3 colour = texture(Scene, screen).rgb;
                  beam = isBeam(screen, colour, pixelDistance, 10.0 / size);
                  if (beam) {
                      pixelDistance = surfaceDistance;
                  } else {
                      object = objectShade(screen, pos, colour, 1.5 / size);
                  }
              }
          }
          vec4 farPoint = InvViewProj * vec4(screen * 2.0 - 1.0, 1.0, 1.0);
          vec3 ray = normalize(farPoint.xyz / farPoint.w);
          float tolerance = 0.06 + pixelDistance * 0.002;

          float heat = 0.0;
          for (int i = 0; i < 256; i++) {
              if (i >= SourceCount) {
                  break;
              }
              heat = max(heat, Sources[i].w * onSource(Sources[i].xyz, ray, pixelDistance, tolerance));
          }
          for (int i = 0; i < 128; i++) {
              if (i >= EntityCount) {
                  break;
              }
              vec3 lo = EntityMin[i];
              vec3 hi = EntityMax[i];
              vec3 inverse = 1.0 / ray;
              vec3 t0 = lo * inverse;
              vec3 t1 = hi * inverse;
              vec3 tNear = min(t0, t1);
              vec3 tFar = max(t0, t1);
              float enter = max(max(tNear.x, tNear.y), tNear.z);
              float leave = min(min(tFar.x, tFar.y), tFar.z);
              if (leave > max(enter, 0.0) && pixelDistance >= enter - tolerance && (beam || pixelDistance <= leave + tolerance * 0.5)) {
                  heat = max(heat, EntityHeat[i]);
              }
          }
          fragColor = vec4(heat, 0.0, object, wallness(screen, pos, 1.5 / vec2(textureSize(Depth, 0))));
      }
      """;

   static final String FRAGMENT = """
      #version 150
      uniform sampler2D Scene;
      uniform sampler2D Depth;
      uniform mat4 InvViewProj;
      // Living things: camera-relative boxes and their heat.
      uniform int EntityCount;
      uniform vec3 EntityMin[128];
      uniform vec3 EntityMax[128];
      uniform float EntityHeat[128];
      // Heat-giving blocks (torches, lava, fire ...): camera-relative block centre (xyz) and strength (w).
      uniform int SourceCount;
      uniform vec4 Sources[256];
      uniform vec2 Size;
      uniform vec2 Sensor;               // sensor resolution (384 x 288); its rows fill the scope view's height
      uniform float Seed;
      uniform float Environment;         // how warm the surroundings are: time of day and biome (about -0.1 .. +0.2)
      uniform float PixelAngle;          // view angle of one screen pixel (radians)
      const float BLOOM_PIXELS = 70.0;   // reach of the shader pack's bloom around a light source, in screen pixels

      uniform sampler2D Surface;         // the bare terrain's colour
      uniform sampler2D SurfaceDepth;    // the bare terrain (before beams, particles, creatures)
      uniform sampler2D GlassDepth;
      uniform float SurfaceReady;
      uniform float GlassReady;

      vec3 positionAt(vec2 at, float depth) {
          vec4 p = InvViewProj * vec4(at * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
          return p.xyz / p.w;
      }

      // Long wave infrared doesn't pass glass: whether a pane is the nearest thing here.
      bool behindGlass(vec2 at, float depth, float pixelDistance) {
          if (GlassReady < 0.5) {
              return false;
          }
          float glass = texture(GlassDepth, at).r;
          if (glass >= 1.0) {
              return false;
          }
          return depth >= 1.0 || length(positionAt(at, glass)) < pixelDistance + 0.01 + pixelDistance * 0.0005;
      }

      // A thin, purely coloured line in front of everything around it: a laser beam.
      bool isBeam(vec2 at, vec3 colour, float pixelDistance, vec2 pixel) {
          float maxC = max(colour.r, max(colour.g, colour.b));
          float minC = min(colour.r, min(colour.g, colour.b));
          if (maxC < 0.02 || (maxC - minC) / maxC < 0.8) {
              return false;
          }
          float limit = pixelDistance * 1.02 + 0.05;
          vec2 dx = vec2(pixel.x, 0.0);
          vec2 dy = vec2(0.0, pixel.y);
          bool acrossX = length(positionAt(at + dx, texture(Depth, at + dx).r)) > limit && length(positionAt(at - dx, texture(Depth, at - dx).r)) > limit;
          bool acrossY = length(positionAt(at + dy, texture(Depth, at + dy).r)) > limit && length(positionAt(at - dy, texture(Depth, at - dy).r)) > limit;
          return acrossX || acrossY;
      }

      // 1 for an upright surface, 0 for level ground.
      float wallness(vec2 at, vec3 pos, vec2 pixel) {
          vec2 dx = vec2(pixel.x, 0.0);
          vec2 dy = vec2(0.0, pixel.y);
          vec3 n = cross(positionAt(at + dx, texture(Depth, at + dx).r) - pos, positionAt(at + dy, texture(Depth, at + dy).r) - pos);
          float size = length(n);
          return size > 1.0e-9 ? 1.0 - smoothstep(0.3, 0.7, abs(n.y / size)) : 0.0;
      }

      // Something that isn't bare terrain (a creature, an item, a chest, water): its shape only, no picture of it, so
      // light on it doesn't show. 0.3 .. 1 by the way it faces, 0.1 for water.
      float objectShade(vec2 at, vec3 pos, vec3 colour, vec2 pixel) {
          float maxC = max(colour.r, max(colour.g, colour.b));
          if (maxC > 0.03 && colour.b - max(colour.r, colour.g * 0.9) > 0.2 * maxC) {
              return 0.1;
          }
          vec2 dx = vec2(pixel.x, 0.0);
          vec2 dy = vec2(0.0, pixel.y);
          vec3 a = positionAt(at + dx, texture(Depth, at + dx).r) - pos;
          vec3 b = positionAt(at + dy, texture(Depth, at + dy).r) - pos;
          vec3 n = cross(a, b);
          float size = length(n);
          n = size > 1.0e-9 ? n / size : vec3(0.0, 1.0, 0.0);
          return 0.3 + 0.7 * clamp(0.5 + 0.5 * dot(n, normalize(vec3(0.35, 0.8, 0.5))), 0.0, 1.0);
      }

      in vec2 uv;
      out vec4 fragColor;

      // 1 if the surface this pixel shows belongs to the heat-giving block centred at c (camera-relative): it lies on
      // the block's camera-facing side or inside it (a torch, a lava surface), not on its far side (the wall a torch
      // hangs on, which only borders the block).
      float onSource(vec3 c, vec3 ray, float pixelDistance, float tolerance) {
          vec3 inverse = 1.0 / ray;
          vec3 t0 = (c - 0.5) * inverse;
          vec3 t1 = (c + 0.5) * inverse;
          vec3 tNear = min(t0, t1);
          vec3 tFar = max(t0, t1);
          float enter = max(max(tNear.x, tNear.y), tNear.z);
          float leave = min(min(tFar.x, tFar.y), tFar.z);
          if (leave <= max(enter, 0.0)) {
              return 0.0;
          }
          return step(enter - tolerance, pixelDistance) * step(pixelDistance, leave - 0.03);
      }

      // Heat levels (white hot: 0 = black/cold, 1 = white/hot). None of them depend on how brightly the scene is lit:
      // a thermal image looks the same by day and by night.
      const float SKY = 0.04;
      const float GLASS = 0.19;          // a pane: its own temperature, nothing behind it
      const float WORLD = 0.22;          // cool ground, walls, plants
      const float DETAIL = 0.12;         // surface structure, from brightness relative to the surroundings
      const float MINERAL = 0.12;        // stone, metal, concrete (grey, unsaturated) hold heat: warmer
      const float VEGETATION = 0.06;     // leaves and grass cool by evaporation: cooler
      const float WATER = 0.07;          // water: cooler
      const float CONTRAST = 1.3;        // spreads the world's greys (not the hot bodies)
      const float LIGHT_SOURCE = 0.95;   // torches, lamps, fire, lava
      const float NOISE = 0.035;

      float luminance(vec3 c) {
          return dot(c, vec3(0.2126, 0.7152, 0.0722));
      }

      float hash(vec2 p) {
          p = fract(p * vec2(443.897, 441.423));
          p += dot(p, p.yx + 19.19);
          return fract((p.x + p.y) * p.x);
      }

      // What the picture's structure comes from: the bare terrain, which no light beam touches.
      vec4 terrain(vec2 at) {
          return SurfaceReady > 0.5 ? texture(Surface, at) : texture(Scene, at);
      }

      void main() {
          // Sensor grid: every sensor pixel is one flat cell, centred on the screen.
          float cellPixels = Size.y / Sensor.y;
          vec2 cell = floor((uv * Size - Size * 0.5) / cellPixels);
          vec2 at = ((cell + 0.5) * cellPixels + Size * 0.5) / Size;
          vec2 step1 = vec2(cellPixels) / Size;

          // A thermal sensor is softer than the eye.
          vec3 c = (terrain(at).rgb * 2.0
              + terrain(at + vec2(step1.x, 0.0)).rgb + terrain(at - vec2(step1.x, 0.0)).rgb
              + terrain(at + vec2(0.0, step1.y)).rgb + terrain(at - vec2(0.0, step1.y)).rgb) / 6.0;
          float l = luminance(c);
          // Brightness of the wider surroundings: structure is the pixel relative to that, so it shows the same at
          // any light level.
          float around = 0.0;
          for (int i = 0; i < 8; i++) {
              float a = float(i) * 0.785398;
              // Close neighbours only: block textures show, a soft bloom gradient from the shader pack hardly does.
              around += luminance(terrain(at + vec2(cos(a), sin(a)) * step1 * 2.0).rgb);
          }
          around /= 8.0;
          float detail = clamp((l - around) / (around + 0.04 - 0.03 * SurfaceReady), -1.0, 1.0);
          float depth = texture(Depth, at).r;

          float heat;
          if (behindGlass(at, depth, depth >= 1.0 ? 0.0 : length(positionAt(at, depth)))) {
              heat = GLASS + Environment;
          } else if (depth >= 1.0) {
              heat = SKY;
          } else {
              vec4 p = InvViewProj * vec4(at * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
              vec3 pos = p.xyz / p.w;
              // Material from the colour's hue (independent of its brightness): grey = stone/metal, green = plants,
              // blue = water. Very dark pixels carry no reliable hue.
              float maxC = max(c.r, max(c.g, c.b));
              vec3 hue = c / max(maxC, 0.001);
              float reliable = smoothstep(SurfaceReady > 0.5 ? 0.2 : 0.02, SurfaceReady > 0.5 ? 0.4 : 0.06, maxC);
              float saturation = 1.0 - min(hue.r, min(hue.g, hue.b));
              // Too dark to tell by colour: walls count as stone, the ground doesn't, so light on them changes nothing.
              float guess = SurfaceReady > 0.5 ? wallness(at, pos, 1.5 / Size) : 0.0;
              float mineral = mix(guess, 1.0 - smoothstep(0.12, 0.35, saturation), reliable);
              float plant = smoothstep(0.08, 0.3, hue.g - max(hue.r, hue.b)) * reliable;
              float water = smoothstep(0.15, 0.4, hue.b - max(hue.r, hue.g * 0.9)) * reliable;

              heat = WORLD + Environment + DETAIL * detail + MINERAL * mineral - VEGETATION * plant - WATER * water;
              heat = (heat - WORLD) * CONTRAST + WORLD;

              // Heat is tested along the pixel's line of sight, not at its rebuilt position: far away the depth buffer
              // is too coarse for that (the position can be off by blocks, which made distant heat vanish). Something
              // counts as visible unless the depth says a surface is clearly in front of it - a tolerance that grows
              // with distance, like the depth's own error.
              float pixelDistance = length(pos);
              bool beam = false;
              if (SurfaceReady > 0.5) {
                  float surface = texture(SurfaceDepth, at).r;
                  float surfaceDistance = length(positionAt(at, surface));
                  if (surfaceDistance > pixelDistance + 0.03 + pixelDistance * 0.002) {
                      vec3 colour = texture(Scene, at).rgb;
                      beam = isBeam(at, colour, pixelDistance, 10.0 / Size);
                      if (beam) {
                          pixelDistance = surfaceDistance;
                          heat = surface >= 1.0 ? SKY : heat;
                      } else {
                          float object = objectShade(at, pos, colour, 1.5 / Size);
                          heat = object < 0.2 ? WORLD + Environment - WATER * CONTRAST : WORLD + Environment * CONTRAST + 0.14 * object;
                      }
                  }
              }
              vec4 farPoint = InvViewProj * vec4(at * 2.0 - 1.0, 1.0, 1.0);
              vec3 ray = normalize(farPoint.xyz / farPoint.w);
              // Small: the depth is accurate (~1 cm at 100 blocks), and a larger margin warms the ground around bodies.
              float tolerance = 0.06 + pixelDistance * 0.002;

              // Heat-giving blocks, at any distance: only the block itself is hot (no halo around it).
              float hot = 0.0;
              // Where the shader pack's bloom of a light source lies on screen: there the image's brightness and hue say
              // nothing about the surface, so it falls back to the plain base heat.
              float bloom = 0.0;
              for (int i = 0; i < 256; i++) {
                  if (i >= SourceCount) {
                      break;
                  }
                  vec4 s = Sources[i];
                  float along = dot(s.xyz, ray);
                  float offRay = length(s.xyz - ray * along);
                  // Heat on the object itself (no round glow around it).
                  hot = max(hot, s.w * onSource(s.xyz, ray, pixelDistance, tolerance));
                  if (along > 0.0) {
                      float angle = offRay / along;
                      bloom = max(bloom, s.w * (1.0 - smoothstep(BLOOM_PIXELS * 0.3, BLOOM_PIXELS, angle / PixelAngle)));
                  }
              }
              heat = mix(heat, WORLD + Environment, bloom * 0.9 * (1.0 - SurfaceReady));
              heat = max(heat, hot * LIGHT_SOURCE);

              for (int i = 0; i < 128; i++) {
                  if (i >= EntityCount) {
                      break;
                  }
                  vec3 lo = EntityMin[i];
                  vec3 hi = EntityMax[i];
                  // Where the line of sight enters and leaves the body's box.
                  vec3 inverse = 1.0 / ray;
                  vec3 t0 = lo * inverse;
                  vec3 t1 = hi * inverse;
                  vec3 tNear = min(t0, t1);
                  vec3 tFar = max(t0, t1);
                  float enter = max(max(tNear.x, tNear.y), tNear.z);
                  float leave = min(min(tFar.x, tFar.y), tFar.z);
                  // The surface this pixel shows must lie within the box's depth range: then it is the body (not the
                  // ground behind it), and nothing stands in front of it.
                  if (leave > max(enter, 0.0) && pixelDistance >= enter - tolerance && (beam || pixelDistance <= leave + tolerance * 0.5)) {
                      // Bodies are a little warmer at the core than at the edges.
                      vec3 centre = (lo + hi) * 0.5;
                      vec2 halfSize = max((hi.xz - lo.xz) * 0.5, vec2(0.01));
                      vec3 hit = ray * max(enter, 0.0);
                      float edge = clamp(length((hit.xz - centre.xz) / halfSize), 0.0, 1.0);
                      heat = max(heat, EntityHeat[i] * (1.0 - 0.18 * edge));
                  }
              }
          }
          // Sensor noise, per sensor pixel.
          heat += (hash(cell + Seed) - 0.5) * NOISE;
          fragColor = vec4(vec3(clamp(heat, 0.0, 1.0)), 1.0);
      }
      """;
}
