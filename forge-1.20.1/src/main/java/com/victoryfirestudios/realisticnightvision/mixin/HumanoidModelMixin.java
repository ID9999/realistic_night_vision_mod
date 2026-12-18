package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.FlashlightItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Players holding a flashlight or IR laser point it where they look (lower while it is off). */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
   @Shadow
   @Final
   public ModelPart head;
   @Shadow
   @Final
   public ModelPart rightArm;
   @Shadow
   @Final
   public ModelPart leftArm;

   @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
   private void realisticnightvision$holdLight(LivingEntity entity, float swing, float swingAmount, float age, float yaw, float pitch, CallbackInfo callback) {
      if (entity instanceof Player player) {
         boolean right = player.getMainArm() == HumanoidArm.RIGHT;
         this.realisticnightvision$point(right ? this.rightArm : this.leftArm, player.getMainHandItem());
         this.realisticnightvision$point(right ? this.leftArm : this.rightArm, player.getOffhandItem());
      }
   }

   @Unique
   private void realisticnightvision$point(ModelPart arm, ItemStack stack) {
      if (!(stack.getItem() instanceof FlashlightItem)) {
         return;
      }
      boolean on = FlashlightItem.isOn(stack);
      arm.xRot = on ? -1.5708F + this.head.xRot : -0.75F;
      arm.yRot = on ? this.head.yRot : 0.0F;
      arm.zRot = 0.0F;
   }
}