package com.victoryfirestudios.realisticnightvision;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.Clone;

public final class RealisticNightVisionEvents {
   /**
    * With Curios installed the mod's own goggle slot is hidden: goggles still in it (worn before Curios was added) are
    * moved into the Curios goggle slot, or into the inventory if that is taken.
    */
   @SubscribeEvent
   public void onPlayerTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
      if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) {
         return;
      }
      Player player = event.player;
      if (!CuriosCompat.isLoaded() || player.level().isClientSide() || !(player instanceof NightVisionGoggleSlotOwner owner)) {
         return;
      }
      net.minecraft.world.item.ItemStack old = owner.realisticnightvision$getGoggleSlotItem();
      if (old.isEmpty() || !CuriosCompat.hasSlot(player)) {
         return;
      }
      owner.realisticnightvision$setGoggleSlotItem(net.minecraft.world.item.ItemStack.EMPTY);
      if (CuriosCompat.worn(player).isEmpty()) {
         CuriosCompat.swap(player, old);
      } else if (!player.getInventory().add(old)) {
         player.drop(old, false);
      }
   }

   @SubscribeEvent
   public void onPlayerClone(Clone event) {
      Player original = event.getOriginal();
      Player clone = event.getEntity();
      if (original instanceof NightVisionGoggleSlotOwner originalOwner && clone instanceof NightVisionGoggleSlotOwner cloneOwner) {
         boolean keepInventory = clone.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY) || clone.isSpectator();
         cloneOwner.realisticnightvision$setGoggleSlotItem(
            NightVisionGoggleSlot.stackForClone(originalOwner.realisticnightvision$getGoggleSlotItem(), event.isWasDeath(), keepInventory)
         );
         if (clone instanceof ServerPlayer serverPlayer) {
            serverPlayer.inventoryMenu.broadcastFullState();
         }
      }
   }
}
