package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.client.Flashlight;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks while the first-person hands are drawn (the weapon light only follows the gun in the player's own hands). */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
   @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
   private void realisticnightvision$handsStart(CallbackInfo callback) {
      Flashlight.renderingHands(true);
   }

   /** Where the handheld flashlight / IR laser is drawn. */
   @Inject(method = "renderItem", at = @At("HEAD"))
   private void realisticnightvision$noteLight(net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.item.ItemStack stack,
      net.minecraft.world.item.ItemDisplayContext context, boolean left, com.mojang.blaze3d.vertex.PoseStack poses,
      net.minecraft.client.renderer.MultiBufferSource buffers, int light, CallbackInfo callback) {
      com.victoryfirestudios.realisticnightvision.client.HeldLights.outside(holder, context, true);
      com.victoryfirestudios.realisticnightvision.client.HeldLights.note(holder, stack, context, left, poses);
   }

   @Inject(method = "renderItem", at = @At("RETURN"))
   private void realisticnightvision$noteLightEnd(net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.item.ItemStack stack,
      net.minecraft.world.item.ItemDisplayContext context, boolean left, com.mojang.blaze3d.vertex.PoseStack poses,
      net.minecraft.client.renderer.MultiBufferSource buffers, int light, CallbackInfo callback) {
      com.victoryfirestudios.realisticnightvision.client.HeldLights.outside(holder, context, false);
   }

   @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
   private void realisticnightvision$handsEnd(CallbackInfo callback) {
      Flashlight.renderingHands(false);
   }
}
