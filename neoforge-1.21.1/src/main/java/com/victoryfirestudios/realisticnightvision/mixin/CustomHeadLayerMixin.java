package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import com.victoryfirestudios.realisticnightvision.client.NightVisionGoggleHeadLayer;
import com.victoryfirestudios.realisticnightvision.client.WornGoggleModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({CustomHeadLayer.class})
abstract class CustomHeadLayerMixin {
   @Inject(
      method = {"render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false,
      require = 1
   )
   private void realisticnightvision$skipAnimatedGoggles(
      PoseStack poses,
      MultiBufferSource buffers,
      int light,
      LivingEntity wearer,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float age,
      float headYaw,
      float headPitch,
      CallbackInfo callback
   ) {
      // Rigged goggles on the head are drawn by NightVisionGoggleHeadLayer (players, and humanoids it was added to).
      if (NightVisionGoggleHeadLayer.drawsGoggles(wearer) && WornGoggleModels.hasModel(NightVisionGoggleType.fromStack(wearer.getItemBySlot(EquipmentSlot.HEAD)))) {
         callback.cancel();
      }
   }
}
