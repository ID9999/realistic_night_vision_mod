package com.victoryfirestudios.realisticnightvision.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * Weapon light: a SureFire M600 fitted to the held Point Blank gun (the content pack's "vfs_m600" or "fms_m600" attachment), switched
 * with its own key. Minecraft has no moving lights, so the light is drawn by a post pass: what lies in the light's
 * cone (seen from where the light sits on the gun) is lit, strongest close up, fading with distance; walls behind the
 * lit surface aren't, and neither is the sky. It goes in before the night vision, which amplifies it like any light.
 */
public final class Flashlight {
   public static final KeyMapping TOGGLE_KEY = new KeyMapping("key.realisticnightvision.flashlight", InputConstants.Type.KEYSYM, 76,
      "key.categories.realisticnightvision");
   /** The weapon light attachments: from the Victory Fire Tactical pack, and the older Ferret's Misc Stuff one. */
   private static final String[] ATTACHMENTS = {"vfs_m600", "fms_m600"};
   /** Where the light sits relative to the eye in first person (blocks: right, down, forward): the gun's front side rail. */
   private static final Vector3f MOUNT = new Vector3f(0.22F, -0.2F, 0.55F);

   private static boolean on;
   private static int ticks;
   private static ItemStack checkedStack = ItemStack.EMPTY;
   private static boolean checkedFitted;

   private Flashlight() {
   }

   /** Client tick: the toggle key (only with a light fitted). */
   public static void tick(Minecraft minecraft) {
      // Attachments change on the same stack: look again once a second.
      if (++ticks % 20 == 0) {
         invalidate();
      }
      LocalPlayer player = minecraft.player;
      while (TOGGLE_KEY.consumeClick()) {
         invalidate();
         boolean fitted = player != null && fitted(player.getMainHandItem());
         if (fitted) {
            on = !on;
            player.playSound(SoundEvents.LEVER_CLICK, 0.25F, on ? 1.6F : 1.3F);
         }
      }
   }

   /** Whether a light is shining now: the gun's light (switched on, fitted to the gun in the main hand) or a handheld one. */
   public static boolean active() {
      return gunLightActive() || handheldHand() != null;
   }

   private static boolean gunLightActive() {
      Minecraft minecraft = Minecraft.getInstance();
      return on && minecraft.player != null && fitted(minecraft.player.getMainHandItem());
   }

   /** The hand holding a switched-on handheld flashlight, or null. */
   @javax.annotation.Nullable
   private static net.minecraft.world.InteractionHand handheldHand() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? null : com.victoryfirestudios.realisticnightvision.FlashlightItem.litHand(player);
   }

   /** Where a handheld flashlight's lens is relative to the eye in first person (blocks: right, down, forward). */
   private static final Vector3f HANDHELD = new Vector3f(0.32F, -0.28F, 0.5F);

   /** Whether a weapon light is fitted to this gun (looked up once per stack). */
   private static boolean fitted(ItemStack gun) {
      if (gun.isEmpty()) {
         return false;
      }
      if (gun != checkedStack) {
         checkedStack = gun;
         checkedFitted = false;
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(gun.getItem()).getNamespace().equals("pointblank")) {
            try {
               String saved = gun.save(minecraft.level.registryAccess()).toString();
               for (String attachment : ATTACHMENTS) {
                  checkedFitted |= saved.contains(attachment);
               }
            } catch (RuntimeException ignored) {
               checkedFitted = false;
            }
         }
      }
      return checkedFitted;
   }

   private static boolean renderingHands;
   /** Where the light was last drawn on the gun in the hand (view space: lens, and the light's body behind it). */
   private static final Vector3f DRAWN_LENS = new Vector3f();
   private static final Vector3f DRAWN_BODY = new Vector3f();
   /** Its lens on screen (-1..1). */
   private static float drawnX;
   private static float drawnY;
   /** The projection it was drawn with. */
   private static float drawnM00 = 1.0F;
   private static float drawnM11 = 1.0F;
   private static long drawnNanos;
   /** How far in front of the eye the light's lens really is (blocks). */
   private static final float LENS_DISTANCE = 0.6F;
   /** How much brighter the light is drawn with a shader pack. */
   private static final float SHADER_PACK_BOOST = 1.15F;
   /** The light's strength without a shader pack. */
   private static final float VANILLA_LEVEL = 1.9F;

   /** The first-person hands are being drawn (set around ItemInHandRenderer.renderHandsWithItems). */
   public static void renderingHands(boolean drawing) {
      renderingHands = drawing;
   }

   public static boolean isRenderingHands() {
      return renderingHands;
   }

   /** The weapon light was just drawn on the gun in the hand: its lens and body, in view space. */
   public static void noteLight(Vector3f lens, Vector3f body) {
      org.joml.Matrix4f projection = com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix();
      if (lens.z > -0.01F || Math.abs(projection.m23()) < 0.5F) {
         return;
      }
      DRAWN_LENS.set(lens);
      DRAWN_BODY.set(body);
      drawnM00 = projection.m00();
      drawnM11 = projection.m11();
      drawnX = projection.m00() * lens.x / -lens.z;
      drawnY = projection.m11() * lens.y / -lens.z;
      drawnNanos = System.nanoTime();
   }

   /** Forget the cached lookup (the gun's attachments may have changed). */
   public static void invalidate() {
      checkedStack = ItemStack.EMPTY;
   }

   /** Feeds the flashlight pass: on/off, the light's place (camera-relative) and direction. */
   public static void apply(EffectInstance pass) {
      boolean active = active();
      set(pass, "FlashlightOn", active ? 1.0F : 0.0F);
      DarknessVolume.applySceneDepth(pass);
      HandLasers.apply(pass);
      // The beam in the air shows a little; less to the tubes, which would amplify it into a white haze.
      LocalPlayer viewer = Minecraft.getInstance().player;
      set(pass, "FlashlightHaze", viewer != null && com.victoryfirestudios.realisticnightvision.NightVisionAccess.hasNightVision(viewer) ? 0.3F : 1.0F);
      if (!active) {
         return;
      }
      // How lit the surroundings are (block light, or sky light by its time of day): a flashlight barely shows by day.
      Minecraft minecraft = Minecraft.getInstance();
      float ambient = 0.0F;
      if (minecraft.level != null && minecraft.player != null) {
         net.minecraft.core.BlockPos eyes = net.minecraft.core.BlockPos.containing(minecraft.player.getEyePosition());
         float block = minecraft.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, eyes) / 15.0F;
         float sky = minecraft.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eyes) / 15.0F
            * (minecraft.level.dimensionType().hasSkyLight() ? minecraft.level.getSkyDarken(1.0F) : 0.0F);
         ambient = Math.max(block, sky);
      }
      set(pass, "FlashlightAmbient", ambient);
      // Shader packs light (and tone map) the scene their own way: the light needs more to stand out the same.
      // The handheld flashlight is a little stronger than the weapon light.
      set(pass, "FlashlightBoost", (ShaderPackCompat.isShaderPackInUse() ? SHADER_PACK_BOOST : VANILLA_LEVEL) * (gunLightActive() ? 1.0F : 1.25F));
      // How lit each lit surface itself is (not where the player stands).
      DarknessVolume.applyLightVolume(pass);
      Camera camera = minecraft.gameRenderer.getMainCamera();
      Vector3f look = new Vector3f(camera.getLookVector());
      Vector3f up = new Vector3f(camera.getUpVector());
      Vector3f left = new Vector3f(camera.getLeftVector());
      boolean firstPerson = Minecraft.getInstance().options.getCameraType().isFirstPerson();
      Vector3f origin = new Vector3f();
      boolean gunLight = gunLightActive();
      boolean drawn = gunLight && firstPerson && System.nanoTime() - drawnNanos < 200_000_000L
         && DRAWN_LENS.lengthSquared() > 1.0e-6F && DRAWN_LENS.distance(DRAWN_BODY) > 1.0e-4F;
      if (drawn) {
         // From the light as drawn on the gun (it sways, bobs and recoils with it), pointing where the gun points.
         // Point Blank draws first-person guns larger and further away (~6x) so they look right on screen: the lens'
         // place on screen is kept, at its real distance from the eye.
         origin.set(DarknessVolume.viewDirection(drawnX, drawnY)).mul(LENS_DISTANCE).add(DarknessVolume.viewOrigin());
         // Where it points on screen too, as the hands have their own field of view (flying, sprinting).
         Vector3f barrel = new Vector3f(DRAWN_LENS).sub(DRAWN_BODY);
         Vector3f beam = barrel.z < -1.0e-4F
            ? DarknessVolume.viewDirection(drawnM00 * barrel.x / -barrel.z, drawnM11 * barrel.y / -barrel.z) : HeldLights.toWorld(barrel);
         if (beam.isFinite() && beam.lengthSquared() > 1.0e-8F) {
            look.set(beam.normalize());
         }      } else if (!gunLight && HeldLights.firstPerson(handheldHand(), true) instanceof HeldLights.Beam beam) {
         // A handheld flashlight, exactly as it is drawn in the hand.
         origin.set(beam.lens());
         look.set(beam.direction());
      } else if (!firstPerson && HeldLights.fromOutside(gunLight ? 0 : 1) instanceof HeldLights.Beam beam) {
         // Seen from outside: as drawn on the character.
         origin.set(beam.lens());
         look.set(beam.direction());
      } else if (!firstPerson && minecraft.player != null) {
         // Seen from outside: from the player's raised hand, or the front of the gun.
         float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
         net.minecraft.world.phys.Vec3 view = minecraft.player.getViewVector(partialTick);
         net.minecraft.world.phys.Vec3 lens = minecraft.player.getEyePosition(partialTick).subtract(camera.getPosition())
            .add(HandLasers.heldOffset(minecraft.player, gunLight ? net.minecraft.world.InteractionHand.MAIN_HAND : handheldHand(), view, partialTick));
         origin.set((float)lens.x, (float)lens.y, (float)lens.z);
         look.set((float)view.x, (float)view.y, (float)view.z);
      } else if (firstPerson && !gunLight) {
         // Not drawn (e.g. hands hidden): a handheld flashlight, from the hand holding it (the main hand is on the side of the player's main arm).
         net.minecraft.world.InteractionHand hand = handheldHand();
         boolean rightArm = (hand == net.minecraft.world.InteractionHand.MAIN_HAND)
            == (minecraft.options.mainHand().get() == net.minecraft.world.entity.HumanoidArm.RIGHT);
         float side = rightArm ? HANDHELD.x : -HANDHELD.x;
         origin.add(new Vector3f(left).mul(-side)).add(new Vector3f(up).mul(HANDHELD.y)).add(new Vector3f(look).mul(HANDHELD.z));
      } else if (firstPerson) {
         origin.add(new Vector3f(left).mul(-MOUNT.x)).add(new Vector3f(up).mul(MOUNT.y)).add(new Vector3f(look).mul(MOUNT.z));
      }
      com.mojang.blaze3d.shaders.Uniform position = pass.getUniform("FlashlightOrigin");
      if (position != null) {
         position.set(origin.x, origin.y, origin.z);
      }
      com.mojang.blaze3d.shaders.Uniform direction = pass.getUniform("FlashlightDirection");
      if (direction != null) {
         direction.set(look.x, look.y, look.z);
      }
   }

   private static void set(EffectInstance pass, String name, float value) {
      com.mojang.blaze3d.shaders.Uniform uniform = pass.getUniform(name);
      if (uniform != null) {
         uniform.set(value);
      }
   }
}
