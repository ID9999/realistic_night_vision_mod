package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.Blemishes;
import com.victoryfirestudios.realisticnightvision.GogglePoseNetwork;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import com.victoryfirestudios.realisticnightvision.Tubes;
import java.util.List;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Burns blemishes into the worn goggles' tube while night vision is on: looking into the sun for a few seconds without
 * moving much starts a black spot where the sun is in the image, which keeps growing while you keep staring. A very
 * bright lamp does the same, but only after minutes of looking at it steadily. Blemishes are permanent and stored on the
 * goggles; this also keeps the GPU copy the night vision shader draws them from.
 */
public final class BlemishTracker {
   private static final float TICK = 0.05F;
   // Sun: damage after a few seconds, then fast growth.
   private static final float SUN_DELAY = 0.75F;
   private static final float SUN_GROWTH = 0.001F;          // radius per second
   private static final float SUN_MAX = Blemishes.MAX_RADIUS;
   // Strong light (block light 13+): only after several minutes, slow growth.
   private static final float LIGHT_DELAY = 180.0F;
   private static final float LIGHT_GROWTH = 0.0003F;
   private static final float LIGHT_MAX = 0.03F;
   private static final float LIGHT_REACH = 24.0F;
   private static final int LIGHT_MIN_EMISSION = 13;
   /** A new blemish starts clearly visible. */
   private static final float START_RADIUS = 0.009F;
   private static final int SYNC_INTERVAL = 20;

   private static final Exposure SUN = new Exposure();
   private static final Exposure LIGHT = new Exposure();
   /** Once a light has burnt in, moving slowly drags the burn along into a line. */
   private static final Streak SUN_STREAK = new Streak(0.0075F);
   private static final Streak LIGHT_STREAK = new Streak(0.005F);
   /** Fastest the light may move on screen (per tick) and still keep burning a line. */
   private static final float STREAK_MAX_SPEED = 0.006F;
   /** Spacing of the line's spots (screen height): close enough to overlap into a line. */
   private static final float STREAK_SPACING = 0.004F;
   /** Each fitted tube's blemishes: offset from the tube's centre (mask pixels) and radius. */
   private static final float[][] TUBE_BLEMISHES = new float[Tubes.MAX_SLOTS][0];
   private static final boolean[] DIRTY_TUBES = new boolean[Tubes.MAX_SLOTS];
   /** All fitted tubes' blemishes on screen, for the shader: x, y (0..1) and radius. */
   private static float[] blemishes = new float[0];
   private static boolean dirty;
   private static int ticksSinceSync;
   /** The worn goggles' model and tubes (changes only when other goggles or tubes are worn). */
   private static String wornKey = "";
   @Nullable
   private static NightVisionGoggleType wornType;
   private static List<Tubes.Area> areas = List.of();
   /** The overlay mask on screen: x, y, width, height (fractions of the screen). */
   private static float[] bounds = {0.0F, 0.0F, 1.0F, 1.0F};
   @Nullable
   private static DynamicTexture texture;
   private static float[] uploaded;

   private BlemishTracker() {
   }

   /** Client tick. {@code nightVisionOn}: the goggles' image intensifier is on (only then can the tube be damaged). */
   public static void tick(boolean nightVisionOn) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      ClientLevel level = minecraft.level;
      ItemStack goggles = player == null ? ItemStack.EMPTY : NightVisionGoggleSlot.wornStack(player);
      if (player == null || level == null || goggles.isEmpty()) {
         SUN.reset();
         LIGHT.reset();
         blemishes = new float[0];
         wornKey = "";
         dirty = false;
         java.util.Arrays.fill(DIRTY_TUBES, false);
         return;
      }
      wornType = NightVisionGoggleType.fromStack(goggles);
      String key = key(goggles);
      if (!key.equals(wornKey)) {
         // Other goggles or tubes: start from what they have stored.
         wornKey = key;
         dirty = false;
         java.util.Arrays.fill(DIRTY_TUBES, false);
      }
      if (!dirty) {
         for (int slot = 0; slot < Tubes.MAX_SLOTS; slot++) {
            TUBE_BLEMISHES[slot] = Tubes.hasTube(goggles, slot) ? Blemishes.get(Tubes.fitted(goggles, slot)) : new float[0];
         }
      }
      areas = Tubes.areas(goggles);
      bounds = com.victoryfirestudios.realisticnightvision.RealisticNightVisionClient.maskBounds(wornType == null ? null
         : com.victoryfirestudios.realisticnightvision.NightVisionGoggleType.overlayProfile(goggles));
      if (nightVisionOn) {
         Camera camera = minecraft.gameRenderer.getMainCamera();
         // Damage collects per spot of the tube: holding still burns one spot, panning slowly leaves a trail, panning
         // fast spreads the light too thinly to do harm.
         float[] sun = sunOnScreen(minecraft, level, player, camera);
         if (SUN.expose(sun) > SUN_DELAY) {
            grow(sun[0], sun[1], SUN_GROWTH * TICK, SUN_MAX);
            SUN_STREAK.ignite(sun);
         } else {
            SUN_STREAK.drag(sun);
         }
         float[] light = lightOnScreen(minecraft, level, player, camera);
         if (LIGHT.expose(light) > LIGHT_DELAY) {
            grow(light[0], light[1], LIGHT_GROWTH * TICK, LIGHT_MAX);
            LIGHT_STREAK.ignite(light);
         } else {
            LIGHT_STREAK.drag(light);
         }
      } else {
         SUN.reset();
         LIGHT.reset();
         SUN_STREAK.stop();
         LIGHT_STREAK.stop();
      }
      if (dirty && ++ticksSinceSync >= SYNC_INTERVAL) {
         ticksSinceSync = 0;
         dirty = false;
         for (int slot = 0; slot < Tubes.MAX_SLOTS; slot++) {
            if (!DIRTY_TUBES[slot] || !Tubes.hasTube(goggles, slot)) {
               continue;
            }
            DIRTY_TUBES[slot] = false;
            // Stored on the tube itself (here and on the server).
            ItemStack tube = Tubes.fitted(goggles, slot).copy();
            Blemishes.set(tube, TUBE_BLEMISHES[slot]);
            Tubes.fit(goggles, slot, tube);
            if (minecraft.getConnection() != null) {
               GogglePoseNetwork.sendBlemishes(minecraft.getConnection(), slot, TUBE_BLEMISHES[slot]);
            }
         }
         wornKey = key(goggles);
      }
      compose(goggles);
   }

   /** The goggles' model and which tube is in each slot. */
   private static String key(ItemStack goggles) {
      StringBuilder key = new StringBuilder(String.valueOf(NightVisionGoggleType.fromStack(goggles)));
      for (ItemStack tube : Tubes.fittedAll(goggles)) {
         key.append('|').append(tube.isEmpty() ? "-" : tube.getItem().toString());
      }
      return key.toString();
   }

   /** Mask pixels of a screen point (x, y in 0..1). */
   private static float textureX(float x) {
      return (x - bounds[0]) / bounds[2] * 328.0F;
   }

   private static float textureY(float y) {
      return (y - bounds[1]) / bounds[3] * 328.0F;
   }

   /** Screen height per mask pixel. */
   private static float pixelScale() {
      return bounds[3] / 328.0F;
   }

   /** Blemishes of all fitted tubes, placed on screen around each tube's centre (shared ones only once). */
   private static void compose(ItemStack goggles) {
      if (wornType == null) {
         blemishes = new float[0];
         return;
      }
      float[] out = new float[Blemishes.MAX * Tubes.MAX_SLOTS * 3];
      int count = 0;
      for (int slot = 0; slot < Tubes.slots(wornType); slot++) {
         if (!Tubes.hasTube(goggles, slot)) {
            continue;
         }
         float[] local = TUBE_BLEMISHES[slot];
         float centreX = Tubes.centreX(wornType, slot);
         for (int i = 0; i + 2 < local.length; i += 3) {
            float x = bounds[0] + (centreX + local[i]) / 328.0F * bounds[2];
            float y = bounds[1] + (Tubes.CENTRE_Y + local[i + 1]) / 328.0F * bounds[3];
            boolean shared = false;
            for (int j = 0; j < count * 3 && !shared; j += 3) {
               if (Math.abs(out[j] - x) < 1.0E-4F && Math.abs(out[j + 1] - y) < 1.0E-4F) {
                  out[j + 2] = Math.max(out[j + 2], local[i + 2]);
                  shared = true;
               }
            }
            if (!shared && count < Blemishes.MAX * Tubes.MAX_SLOTS) {
               out[count * 3] = x;
               out[count * 3 + 1] = y;
               out[count * 3 + 2] = local[i + 2];
               count++;
            }
         }
      }
      blemishes = Arrays.copyOf(out, count * 3);
   }

   /** Grows the blemish at screen (x, y), or starts one there, in every tube that sees that spot. */
   private static void grow(float x, float y, float amount, float max) {
      float tx = textureX(x);
      float ty = textureY(y);
      for (Tubes.Area area : areas) {
         if (area.contains(tx, ty)) {
            for (int slot : area.tubes()) {
               growIn(slot, tx - Tubes.centreX(wornType, slot), ty - Tubes.CENTRE_Y, amount, max);
            }
         }
      }
   }

   private static void growIn(int slot, float dx, float dy, float amount, float max) {
      float[] list = TUBE_BLEMISHES[slot];
      float scale = pixelScale();
      for (int i = 0; i + 2 < list.length; i += 3) {
         if (Math.hypot(list[i] - dx, list[i + 1] - dy) * scale <= list[i + 2] + 0.01F) {
            if (list[i + 2] < max) {
               list[i + 2] = Math.min(max, list[i + 2] + amount);
               markDirty(slot);
            }
            return;
         }
      }
      append(slot, dx, dy, START_RADIUS);
   }

   /** Adds a blemish spot at screen (x, y) without merging it into a nearby one (for lines). */
   private static void addSpot(float x, float y, float radius) {
      float tx = textureX(x);
      float ty = textureY(y);
      for (Tubes.Area area : areas) {
         if (area.contains(tx, ty)) {
            for (int slot : area.tubes()) {
               append(slot, tx - Tubes.centreX(wornType, slot), ty - Tubes.CENTRE_Y, radius);
            }
         }
      }
   }

   private static void append(int slot, float dx, float dy, float radius) {
      float[] list = TUBE_BLEMISHES[slot];
      if (list.length / 3 >= Blemishes.MAX || Math.abs(dx) > Blemishes.MAX_OFFSET || Math.abs(dy) > Blemishes.MAX_OFFSET) {
         return;
      }
      list = Arrays.copyOf(list, list.length + 3);
      list[list.length - 3] = dx;
      list[list.length - 2] = dy;
      list[list.length - 1] = radius;
      TUBE_BLEMISHES[slot] = list;
      markDirty(slot);
   }

   private static void markDirty(int slot) {
      DIRTY_TUBES[slot] = true;
      dirty = true;
   }
   /**
    * A burn being dragged: after a light has burnt in, it keeps burning while it moves slowly, leaving a line of
    * overlapping spots behind it. Moving fast, or losing the light, ends the line.
    */
   private static final class Streak {
      private final float radius;
      private boolean burning;
      private float lastX;
      private float lastY;
      private float previousX;
      private float previousY;

      Streak(float radius) {
         this.radius = radius;
      }

      /** The light is burning in at this spot right now. */
      void ignite(float[] spot) {
         this.burning = true;
         this.lastX = this.previousX = spot[0];
         this.lastY = this.previousY = spot[1];
      }

      /** The light is not burning in: if a burn is going and the light moves slowly, drag it into a line. */
      void drag(@Nullable float[] spot) {
         if (!this.burning || spot == null) {
            this.burning = false;
            return;
         }
         float aspect = aspect();
         float speed = (float)Math.hypot((spot[0] - this.previousX) * aspect, spot[1] - this.previousY);
         this.previousX = spot[0];
         this.previousY = spot[1];
         if (speed > STREAK_MAX_SPEED) {
            this.burning = false;
            return;
         }
         float dx = (spot[0] - this.lastX) * aspect;
         float dy = spot[1] - this.lastY;
         float distance = (float)Math.hypot(dx, dy);
         // Fill the path since the last spot, so the line has no gaps.
         int steps = (int)(distance / STREAK_SPACING);
         for (int i = 1; i <= steps; i++) {
            float t = i * STREAK_SPACING / distance;
            addSpot(this.lastX + (spot[0] - this.lastX) * t, this.lastY + (spot[1] - this.lastY) * t, this.radius);
         }
         if (steps > 0) {
            float t = steps * STREAK_SPACING / distance;
            this.lastX += (spot[0] - this.lastX) * t;
            this.lastY += (spot[1] - this.lastY) * t;
         }
      }

      void stop() {
         this.burning = false;
      }
   }

   /** The sun's place on screen (x, y in 0..1, y up) if it is up, in view and not blocked; null otherwise. */
   @Nullable
   private static float[] sunOnScreen(Minecraft minecraft, ClientLevel level, LocalPlayer player, Camera camera) {
      if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling() || level.getRainLevel(1.0F) > 0.5F) {
         return null;
      }
      float angle = level.getTimeOfDay(1.0F) * Mth.TWO_PI;
      // The sky turns about x through the day; shader packs may tilt the sun's path about z first ("sun path rotation",
      // e.g. -40 degrees in Complementary Unbound), applied like Iris does: Ry(-90) * Rz(tilt) * Rx(angle) * up.
      float tilt = ShaderPackCompat.sunPathRotation() * Mth.DEG_TO_RAD;
      Vec3 sun = new Vec3(-Mth.sin(angle), Mth.cos(angle) * Mth.cos(tilt), -Mth.cos(angle) * Mth.sin(tilt));
      if (sun.y < 0.05) {
         return null;
      }
      Vec3 eye = camera.getPosition();
      HitResult blocked = level.clip(new ClipContext(eye, eye.add(sun.scale(256.0)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
      if (blocked.getType() != HitResult.Type.MISS) {
         return null;
      }
      return project(minecraft, camera, sun);
   }

   /** A very bright light block being looked at closely: its place on screen, or null. */
   @Nullable
   private static float[] lightOnScreen(Minecraft minecraft, ClientLevel level, LocalPlayer player, Camera camera) {
      Vec3 eye = camera.getPosition();
      Vec3 look = new Vec3(camera.getLookVector());
      BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(LIGHT_REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
      if (hit.getType() != HitResult.Type.BLOCK) {
         return null;
      }
      BlockPos pos = hit.getBlockPos();
      int emission = Math.max(level.getBlockState(pos).getLightEmission(level, pos), level.getFluidState(pos).createLegacyBlock().getLightEmission(level, pos));
      if (emission < LIGHT_MIN_EMISSION) {
         return null;
      }
      return project(minecraft, camera, hit.getLocation().subtract(eye).normalize());
   }

   /** The main view's camera, as it was actually drawn last frame (zoom, sprinting etc. included). */
   private static final org.joml.Matrix4f VIEW_PROJECTION = new org.joml.Matrix4f();
   private static boolean haveView;

   /** After the main view's level is drawn: keep its exact projection, to place blemishes where the light was seen. */
   public static void captureView(org.joml.Matrix4f modelView, org.joml.Matrix4f projection) {
      projection.mul(modelView, VIEW_PROJECTION);
      haveView = true;
   }

   /** Screen position (0..1, y up) of a direction from the camera, or null if outside the view. */
   @Nullable
   private static float[] project(Minecraft minecraft, Camera camera, Vec3 direction) {
      if (!haveView) {
         return null;
      }
      org.joml.Vector4f clip = VIEW_PROJECTION.transform(new org.joml.Vector4f((float)direction.x * 64.0F, (float)direction.y * 64.0F, (float)direction.z * 64.0F, 1.0F));
      if (clip.w <= 0.05F) {
         return null;
      }
      float x = clip.x / clip.w * 0.5F + 0.5F;
      float y = clip.y / clip.w * 0.5F + 0.5F;
      return x < 0.0F || x > 1.0F || y < 0.0F || y > 1.0F ? null : new float[]{x, y};
   }

   private static float aspect() {
      Minecraft minecraft = Minecraft.getInstance();
      return (float)minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getHeight());
   }

   /** Blemish count for the shader. */
   public static int count() {
      return blemishes.length / 3;
   }

   /**
    * Blemish data for the shader, one texel each: x, y, radius / MAX_RADIUS (8-bit). Re-uploaded only on change.
    */
   public static int textureId() {
      if (texture == null) {
         texture = new DynamicTexture(Blemishes.MAX * Tubes.MAX_SLOTS, 1, true);
         texture.setFilter(false, false);
      }
      if (uploaded == null || !Arrays.equals(uploaded, blemishes)) {
         NativeImage pixels = texture.getPixels();
         for (int i = 0; i < Blemishes.MAX * Tubes.MAX_SLOTS; i++) {
            int value = 0;
            if (i * 3 + 2 < blemishes.length) {
               int r = Mth.clamp(Math.round(blemishes[i * 3] * 255.0F), 0, 255);
               int g = Mth.clamp(Math.round(blemishes[i * 3 + 1] * 255.0F), 0, 255);
               int b = Mth.clamp(Math.round(blemishes[i * 3 + 2] / Blemishes.MAX_RADIUS * 255.0F), 0, 255);
               value = 0xFF000000 | b << 16 | g << 8 | r;
            }
            pixels.setPixelRGBA(i, 0, value);
         }
         texture.upload();
         uploaded = blemishes.clone();
      }
      return texture.getId();
   }

   /**
    * Exposure of each spot of the tube (a coarse grid over the image): rises while the light falls on that spot, fades
    * while it doesn't (twice as fast, so brief or scattered light never adds up).
    */
   private static final class Exposure {
      private static final int COLUMNS = 48;
      private static final int ROWS = 27;
      private final float[] cells = new float[COLUMNS * ROWS];

      /** Exposes the spot the light is at (if any) for one tick; returns that spot's exposure in seconds (0 if none). */
      float expose(@Nullable float[] spot) {
         int lit = -1;
         if (spot != null) {
            int column = Mth.clamp((int)(spot[0] * COLUMNS), 0, COLUMNS - 1);
            int row = Mth.clamp((int)(spot[1] * ROWS), 0, ROWS - 1);
            lit = row * COLUMNS + column;
         }
         for (int i = 0; i < this.cells.length; i++) {
            if (i == lit) {
               this.cells[i] += TICK;
            } else if (this.cells[i] > 0.0F) {
               this.cells[i] = Math.max(0.0F, this.cells[i] - TICK * 2.0F);
            }
         }
         return lit < 0 ? 0.0F : this.cells[lit];
      }

      void reset() {
         java.util.Arrays.fill(this.cells, 0.0F);
      }
   }
}
