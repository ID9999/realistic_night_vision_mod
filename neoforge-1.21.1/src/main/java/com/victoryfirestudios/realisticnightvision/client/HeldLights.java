package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.FlashlightItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The handheld flashlight and IR laser in the hand: where their lens is drawn in first person (so the light comes from
 * there and moves with it), and how they are held.
 */
public final class HeldLights {
   /** The lens is taken this much closer to the eye (the same place on screen): less sideways offset to the lit spot. */
   private static final float LENS_CLOSER = 0.5F;
   private static final float AIM_DISTANCE = 14.0F;
   /** How the light is moved while raised (switched on). */
   private static final float RAISE_IN = -0.10F;
   private static final float RAISE_UP = 0.07F;
   private static final float RAISE_FORWARD = -0.06F;
   private static final long FRESH_NANOS = 200_000_000L;
   /** Per arm (0 right, 1 left). */
   private static final Seen[] SEEN = {new Seen(), new Seen()};

   /** A light as last drawn in the hand: on screen (-1..1) and how deep into the view its lens is, and how far it is off its place at rest. */
   private static final class Seen {
      private final Vector3f lens = new Vector3f();
      private final Vector3f offset = new Vector3f();
      private boolean flashlight;
      private long nanos;
   }

   /** A light's lens relative to the camera and the direction it shines in (world axes). */
   public record Beam(Vector3f lens, Vector3f direction) {
   }

   private HeldLights() {
   }

   /** An item is about to be drawn in a hand; {@code poses} as before the model's own placement. */
   public static void note(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean left, PoseStack poses) {
      if (!(stack.getItem() instanceof FlashlightItem) || !drawnOutside && (!context.firstPerson() || !Flashlight.isRenderingHands())) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      Matrix4f projection = RenderSystem.getProjectionMatrix();
      if (Math.abs(projection.m23()) < 0.5F) {
         return;
      }
      boolean flashlight = !FlashlightItem.isInfrared(stack);
      poses.pushPose();
      BakedModel model = minecraft.getItemRenderer().getModel(stack, holder.level(), holder, 0);
      model.applyTransform(context, poses, left);
      poses.translate(-0.5F, -0.5F, -0.5F);
      // Minecraft has the walking bob in the pose, Iris in the model view matrix: only both together are the view the
      // item is really drawn in.
      Matrix4f matrix = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poses.last().pose());
      poses.popPose();
      // The laser's lens sits on one side of its front (see the models).
      float x = flashlight ? 8.0F : 6.75F;
      float front = flashlight ? 0.6F : 2.1F;
      if (drawnOutside) {
         noteOutside(matrix.transformPosition(new Vector3f(x / 16.0F, 0.5F, front / 16.0F)),
            matrix.transformPosition(new Vector3f(x / 16.0F, 0.5F, 13.0F / 16.0F)), OUTSIDE[flashlight ? 1 : 2]);
         return;
      }
      Seen seen = SEEN[left ? 1 : 0];
      Vector3f lens = matrix.transformPosition(new Vector3f(x / 16.0F, 0.5F, front / 16.0F));
      boolean visible = project(lens, projection, seen.lens);
      // At rest: raised, the camera still.
      Vector3f rest = atRest(x, front, left, context, model);
      visible &= project(rest, projection, REST);
      seen.offset.set(seen.lens).sub(REST);
      seen.flashlight = flashlight;
      seen.nanos = visible ? System.nanoTime() : 0L;
   }

   private static final Vector3f REST = new Vector3f();

   /** The lens in the view while the light is simply held (Minecraft's place for a held item, and Holding's). */
   private static Vector3f atRest(float x, float front, boolean left, ItemDisplayContext context, BakedModel model) {
      PoseStack poses = new PoseStack();
      float side = left ? -1.0F : 1.0F;
      poses.translate(side * 0.56F, -0.52F, -0.72F);
      poses.translate(side * RAISE_IN, RAISE_UP, RAISE_FORWARD);
      model.applyTransform(context, poses, left);
      poses.translate(-0.5F, -0.5F, -0.5F);
      return poses.last().pose().transformPosition(new Vector3f(x / 16.0F, 0.5F, front / 16.0F));
   }

   private static boolean project(Vector3f point, Matrix4f projection, Vector3f to) {
      if (point.z > -0.01F) {
         return false;
      }
      to.set(projection.m00() * point.x / -point.z, projection.m11() * point.y / -point.z, -point.z);
      return true;
   }

   /** The local player's light as drawn on their character (in the view): the gun's, the flashlight, the IR laser. */
   private static final class Outside {
      private final Vector3f lens = new Vector3f();
      private final Vector3f direction = new Vector3f();
      private long nanos;
   }

   private static final Outside[] OUTSIDE = {new Outside(), new Outside(), new Outside()};
   private static boolean drawnOutside;
   @Nullable
   private static java.lang.reflect.Method shadowPass;
   @Nullable
   private static Object irisApi;
   private static boolean irisLooked;

   /** An item starts / ends being drawn in someone's hand: noted while it is the local player's, seen from outside. */
   public static void outside(LivingEntity holder, ItemDisplayContext context, boolean start) {
      Minecraft minecraft = Minecraft.getInstance();
      drawnOutside = start && holder == minecraft.player && !context.firstPerson() && !minecraft.options.getCameraType().isFirstPerson()
         && Math.abs(RenderSystem.getProjectionMatrix().m23()) > 0.5F && !isShadowPass();
   }

   /** Iris draws the world again for its shadows. */
   private static boolean isShadowPass() {
      if (!irisLooked) {
         irisLooked = true;
         try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            irisApi = api.getMethod("getInstance").invoke(null);
            shadowPass = api.getMethod("isRenderingShadowPass");
         } catch (ReflectiveOperationException | LinkageError e) {
            shadowPass = null;
         }
      }
      try {
         return shadowPass != null && Boolean.TRUE.equals(shadowPass.invoke(irisApi));
      } catch (ReflectiveOperationException e) {
         return false;
      }
   }

   static boolean isOutside() {
      return drawnOutside;
   }

   /** The gun's light was drawn on the local player's character; returns false if it isn't seen from outside now. */
   static boolean noteGunOutside(Vector3f lens, Vector3f body) {
      if (drawnOutside) {
         noteOutside(lens, body, OUTSIDE[0]);
      }
      return drawnOutside;
   }

   private static void noteOutside(Vector3f lens, Vector3f rear, Outside to) {
      to.lens.set(lens);
      to.direction.set(lens).sub(rear);
      to.nanos = System.nanoTime();
   }

   /** The local player's light as drawn on their character: the gun's (0), the flashlight (1) or the IR laser (2). */
   @Nullable
   static Beam fromOutside(int light) {
      Outside seen = OUTSIDE[light];
      if (System.nanoTime() - seen.nanos > FRESH_NANOS || Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
         return null;
      }
      Vector3f lens = toWorld(new Vector3f(seen.lens)).add(DarknessVolume.viewOrigin());
      Vector3f direction = toWorld(new Vector3f(seen.direction));
      return lens.isFinite() && direction.isFinite() && direction.lengthSquared() > 1.0e-10F ? new Beam(lens, direction.normalize()) : null;
   }

   /** A direction in the view (as drawn, walking bob included) as a direction in the world. */
   static Vector3f toWorld(Vector3f direction) {
      Vector3f forward = DarknessVolume.viewDirection(0.0F, 0.0F);
      Vector3f right = DarknessVolume.viewDirection(0.2F, 0.0F).sub(DarknessVolume.viewDirection(-0.2F, 0.0F)).normalize();
      Vector3f up = new Vector3f(right).cross(forward);
      return right.mul(direction.x).add(up.mul(direction.y)).add(forward.mul(-direction.z));
   }

   /** The local player's light in this hand as drawn this moment in first person, or null. */
   @Nullable
   public static Beam firstPerson(InteractionHand hand, boolean flashlight) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || !minecraft.options.getCameraType().isFirstPerson()) {
         return null;
      }
      boolean right = (hand == InteractionHand.MAIN_HAND) == (minecraft.player.getMainArm() == HumanoidArm.RIGHT);
      Seen seen = SEEN[right ? 0 : 1];
      if (seen.flashlight != flashlight || System.nanoTime() - seen.nanos > FRESH_NANOS) {
         return null;
      }
      // The middle of the view in the world, including the walking bob (the world bobs along with the hands).
      Vector3f forward = DarknessVolume.viewDirection(0.0F, 0.0F);
      // The hands have their own field of view: the same place on screen, at the same depth, in the world's view.
      Vector3f lens = DarknessVolume.viewDirection(seen.lens.x, seen.lens.y);
      Vector3f eye = DarknessVolume.viewOrigin();
      lens.mul(seen.lens.z * LENS_CLOSER / Math.max(lens.dot(forward), 0.05F)).add(eye);
      // Aimed so that the lit spot moves on screen exactly as the lens does (sway, walking bob, swings): the middle of
      // the view while the light is at rest, and off it by as much as the lens is off its place at rest.
      Vector3f target = DarknessVolume.viewDirection(seen.offset.x, seen.offset.y);
      target.mul(AIM_DISTANCE / Math.max(target.dot(forward), 0.05F)).add(eye);
      Vector3f direction = target.sub(lens).normalize();
      if (!lens.isFinite() || !direction.isFinite() || direction.lengthSquared() < 1.0e-8F) {
         return null;
      }
      return new Beam(lens, direction.normalize());
   }

   /** How they are held in first person: raised while on, lowered while off, with a small press when switched. */
   public static final class Holding implements IClientItemExtensions {
      /** Minecraft lets held items lag behind the view without limit: kept within this (degrees), light and all. */
      private static final float MOST_SWAY = 2.0F;

      private static void steady(PoseStack poses, LocalPlayer player, float partialTick) {
         // The sway just applied by ItemInHandRenderer, taken back and put on again limited.
         float x = (player.getViewXRot(partialTick) - Mth.lerp(partialTick, player.xBobO, player.xBob)) * 0.1F;
         float y = (player.getViewYRot(partialTick) - Mth.lerp(partialTick, player.yBobO, player.yBob)) * 0.1F;
         poses.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-y));
         poses.mulPose(com.mojang.math.Axis.XP.rotationDegrees(limited(x) - x));
         poses.mulPose(com.mojang.math.Axis.YP.rotationDegrees(limited(y)));
      }

      private static float limited(float sway) {
         return MOST_SWAY * (float)Math.tanh(sway / MOST_SWAY);
      }

      private static final float[] RAISED = new float[2];
      private static final boolean[] WAS_ON = new boolean[2];
      private static final long[] PRESSED = new long[2];
      private static final long[] LAST = new long[2];

      @Override
      public boolean applyForgeHandTransform(PoseStack poses, LocalPlayer player, HumanoidArm arm, ItemStack stack, float partialTick, float equip, float swing) {
         int i = arm == HumanoidArm.RIGHT ? 0 : 1;
         float side = i == 0 ? 1.0F : -1.0F;
         steady(poses, player, partialTick);
         boolean on = FlashlightItem.isOn(stack);
         long now = System.nanoTime();
         float seconds = Math.min((now - LAST[i]) / 1.0e9F, 0.1F);
         LAST[i] = now;
         if (on != WAS_ON[i]) {
            WAS_ON[i] = on;
            PRESSED[i] = now;
         }
         RAISED[i] += ((on ? 1.0F : 0.0F) - RAISED[i]) * (1.0F - (float)Math.exp(-10.0F * seconds));
         float press = Math.max(0.0F, 1.0F - (now - PRESSED[i]) / 2.2e8F);
         press = Mth.sin(press * Mth.PI);
         float lowered = 1.0F - RAISED[i];
         poses.translate(side * RAISE_IN * RAISED[i], RAISE_UP * RAISED[i] - 0.05F * lowered - 0.015F * press, RAISE_FORWARD * RAISED[i] + 0.03F * press);
         // Off: the front hangs down a little, about the place the hand holds it.
         poses.rotateAround(com.mojang.math.Axis.XP.rotationDegrees(-22.0F * lowered), side * 0.56F, -0.52F, -0.72F);
         return false;
      }
   }
}