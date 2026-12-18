package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.client.WeaponLightBones;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Optional Point Blank integration: notes where the weapon light (the M600 attachment's bone) is drawn on the gun in
 * the hand, so its light comes from there and moves with the gun. Does nothing without Point Blank.
 */
@Pseudo
@Mixin(targets = "com.vicmatskiv.pointblank.client.render.GunItemRenderer")
public abstract class PointBlankWeaponLightMixin {
   @Inject(method = "renderCubesOfBone(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
      at = @At("HEAD"), require = 0, remap = false)
   private void realisticnightvision$noteLight(PoseStack poses, GeoBone bone, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a, CallbackInfo callback) {
      WeaponLightBones.note(this, poses, bone);
   }

   @Inject(method = "renderCubesOfBoneParent(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
      at = @At("HEAD"), require = 0, remap = false)
   private void realisticnightvision$noteLightParent(PoseStack poses, GeoBone bone, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a, CallbackInfo callback) {
      WeaponLightBones.note(this, poses, bone);
   }

   /** The path Point Blank draws through without a shader pack (per-face culling and its own UVs). */
   @Inject(method = "renderCubesOfBoneParent(Lcom/mojang/blaze3d/vertex/PoseStack;Lsoftware/bernie/geckolib/cache/object/GeoBone;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFFZLjava/util/Set;Ljava/util/function/Supplier;F)V",
      at = @At("HEAD"), require = 0, remap = false)
   private void realisticnightvision$noteLightParentFaces(PoseStack poses, GeoBone bone, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a,
      boolean flag, java.util.Set<?> faces, java.util.function.Supplier<?> uvs, float value, CallbackInfo callback) {
      WeaponLightBones.note(this, poses, bone);
   }
}
