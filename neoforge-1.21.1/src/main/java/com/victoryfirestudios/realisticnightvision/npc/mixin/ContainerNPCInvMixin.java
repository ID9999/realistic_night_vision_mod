package com.victoryfirestudios.realisticnightvision.npc.mixin;

import com.victoryfirestudios.realisticnightvision.npc.NpcCompat;
import com.victoryfirestudios.realisticnightvision.npc.curios.CuriosSupport;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import noppes.npcs.containers.ContainerNPCInv;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the NPC's Curios slots to the Custom NPCs inventory menu (after all of its own slots, so the existing slot
 * numbers stay the same). The constructor runs on both sides, so client and server get identical slot lists.
 */
@Mixin(value = ContainerNPCInv.class, remap = false)
public abstract class ContainerNPCInvMixin extends AbstractContainerMenu {
    protected ContainerNPCInvMixin(MenuType<?> type, int containerId) {
        super(type, containerId);
    }

    @Inject(method = "<init>(ILnet/minecraft/world/entity/player/Inventory;I)V", at = @At("TAIL"), remap = false)
    private void npccompat$addCurioSlots(int containerId, Inventory playerInventory, int entityId, CallbackInfo ci) {
        if (!NpcCompat.CURIOS) {
            return;
        }
        Entity entity = playerInventory.player.level().getEntity(entityId);
        if (entity instanceof LivingEntity npc) {
            CuriosSupport.addSlots(npc, this::addSlot);
        }
    }
}
