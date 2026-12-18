package com.victoryfirestudios.realisticnightvision.npc.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.item.ItemStack;
import noppes.npcs.client.renderer.RenderCustomNpc;
import noppes.npcs.entity.EntityCustomNpc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Custom NPCs holds every item with the plain "item" arm pose (arm hanging down), so a Point Blank gun points at
 * the ground. Hold guns with both arms raised (the crossbow pose) instead, like a player aiming.
 */
@Mixin(value = RenderCustomNpc.class, remap = false)
public abstract class RenderCustomNpcPoseMixin {
    @Unique
    private static final Class<?> npccompat$GUN_ITEM = npccompat$findGunItem();

    @Unique
    private static Class<?> npccompat$findGunItem() {
        try {
            return Class.forName("com.vicmatskiv.pointblank.item.GunItem", false,
                    RenderCustomNpcPoseMixin.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError noPointBlank) {
            return null;
        }
    }

    @Inject(
            method = "getPose(Lnoppes/npcs/entity/EntityCustomNpc;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
            at = @At("RETURN"),
            cancellable = true,
            remap = false)
    private void npccompat$raiseGuns(EntityCustomNpc npc, ItemStack item, CallbackInfoReturnable<HumanoidModel.ArmPose> cir) {
        if (npccompat$GUN_ITEM != null && cir.getReturnValue() == HumanoidModel.ArmPose.ITEM
                && npccompat$GUN_ITEM.isInstance(item.getItem())) {
            cir.setReturnValue(HumanoidModel.ArmPose.CROSSBOW_HOLD);
        }
    }
}
