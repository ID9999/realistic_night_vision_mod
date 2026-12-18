package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.FlashlightItem;
import com.victoryfirestudios.realisticnightvision.NightVisionAccess;
import com.mojang.blaze3d.shaders.Uniform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Handheld IR lasers (your own and other players'). Their beams are drawn by the weapon light pass into the image the
 * tubes see, never into the plain view, so they are invisible without night vision (shader pack or not).
 */
final class HandLasers {
   private static final int MAX = 4;
   private static final double RANGE = 120.0;
   private static final double SEEN_FROM = 128.0;

   private HandLasers() {
   }

   static void apply(EffectInstance pass) {
      Minecraft minecraft = Minecraft.getInstance();
      List<Player> holders = new ArrayList<>();
      Camera camera = minecraft.gameRenderer.getMainCamera();
      Vec3 eye = camera.getPosition();
      if (minecraft.level != null && minecraft.player != null && NightVisionAccess.hasNightVision(minecraft.player)) {
         for (AbstractClientPlayer player : minecraft.level.players()) {
            if (!player.isSpectator() && FlashlightItem.laserHand(player) != null && player.distanceToSqr(eye) < SEEN_FROM * SEEN_FROM) {
               holders.add(player);
            }
         }
         holders.sort(Comparator.comparingDouble(player -> player.distanceToSqr(eye)));
      }
      float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
      for (int i = 0; i < MAX; i++) {
         Uniform from = pass.getUniform("LaserFrom" + i);
         Uniform to = pass.getUniform("LaserTo" + i);
         if (from == null || to == null) {
            continue;
         }
         if (i >= holders.size()) {
            from.set(0.0F, 0.0F, 0.0F, 0.0F);
            continue;
         }
         Player holder = holders.get(i);
         boolean own = holder == minecraft.player && minecraft.options.getCameraType().isFirstPerson();
         Vec3 start = own ? eye : holder.getEyePosition(partialTick);
         Vec3 look = own ? new Vec3(camera.getLookVector()) : holder.getViewVector(partialTick);
         Vec3 end = hit(holder, start, look);
         Vec3 lens = start.add(lensOffset(holder, look, camera, own, partialTick)).subtract(eye);
         Vec3 target = end.subtract(eye);
         from.set((float)lens.x, (float)lens.y, (float)lens.z, 1.0F);
         to.set((float)target.x, (float)target.y, (float)target.z);
      }
   }

   private static Vec3 hit(Player holder, Vec3 start, Vec3 look) {
      Vec3 end = start.add(look.scale(RANGE));
      HitResult block = holder.level().clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, holder));
      if (block.getType() != HitResult.Type.MISS) {
         end = block.getLocation();
      }
      EntityHitResult entity = ProjectileUtil.getEntityHitResult(holder.level(), holder, start, end,
         new AABB(start, end).inflate(1.0), target -> !target.isSpectator() && target.isPickable());
      return entity != null ? entity.getLocation() : end;
   }

   /** Where the laser's lens is, seen from the holder's eye. */
   private static Vec3 lensOffset(Player holder, Vec3 look, Camera camera, boolean own, float partialTick) {
      if (own && HeldLights.firstPerson(FlashlightItem.laserHand(holder), false) instanceof HeldLights.Beam beam) {
         return new Vec3(beam.lens());
      }
      if (holder == Minecraft.getInstance().player && HeldLights.fromOutside(2) instanceof HeldLights.Beam beam) {
         return new Vec3(beam.lens()).add(camera.getPosition()).subtract(holder.getEyePosition(partialTick));
      }
      boolean right = (FlashlightItem.laserHand(holder) == InteractionHand.MAIN_HAND) == (holder.getMainArm() == HumanoidArm.RIGHT);
      double side = right ? 1.0 : -1.0;
      if (own) {
         return new Vec3(camera.getLeftVector()).scale(-0.32 * side).add(new Vec3(camera.getUpVector()).scale(-0.28)).add(look.scale(0.5));
      }
      return heldOffset(holder, FlashlightItem.laserHand(holder), look, partialTick);
   }

   /** Where a light held out by a player (seen from outside) is, from that player's eye. */
   static Vec3 heldOffset(Player holder, InteractionHand hand, Vec3 look, float partialTick) {
      double side = (hand == InteractionHand.MAIN_HAND) == (holder.getMainArm() == HumanoidArm.RIGHT) ? 1.0 : -1.0;
      double yaw = Math.toRadians(net.minecraft.util.Mth.rotLerp(partialTick, holder.yBodyRotO, holder.yBodyRot));
      return new Vec3(-Math.cos(yaw) * 0.34 * side, -0.25, -Math.sin(yaw) * 0.34 * side).add(look.scale(0.9));
   }
}