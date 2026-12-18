package com.victoryfirestudios.realisticnightvision.mixin;

import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlotContainer;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlotOwner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Player.class})
public abstract class PlayerMixin implements NightVisionGoggleSlotOwner {
   @Unique
   private static final String realisticnightvision$GOGGLE_SLOT_TAG = "RealisticNightVisionGoggleSlot";
   @Unique
   private final NightVisionGoggleSlotContainer realisticnightvision$goggleSlot = new NightVisionGoggleSlotContainer();

   @Override
   public Container realisticnightvision$getGoggleSlotContainer() {
      return this.realisticnightvision$goggleSlot;
   }

   @Override
   public ItemStack realisticnightvision$getGoggleSlotItem() {
      return this.realisticnightvision$goggleSlot.getItem(0);
   }

   @Override
   public void realisticnightvision$setGoggleSlotItem(ItemStack stack) {
      this.realisticnightvision$goggleSlot.setItem(0, NightVisionGoggleSlot.normalizedStack(stack));
   }

   @Inject(
      method = {"readAdditionalSaveData"},
      at = {@At("TAIL")},
      remap = false,
      require = 1
   )
   private void realisticnightvision$readGoggleSlot(CompoundTag tag, CallbackInfo callback) {
      if (tag.contains("RealisticNightVisionGoggleSlot", 10)) {
         Player player = (Player)(Object)this;
         this.realisticnightvision$setGoggleSlotItem(ItemStack.parseOptional(player.registryAccess(), tag.getCompound("RealisticNightVisionGoggleSlot")));
      }
   }

   @Inject(
      method = {"addAdditionalSaveData"},
      at = {@At("TAIL")},
      remap = false,
      require = 1
   )
   private void realisticnightvision$saveGoggleSlot(CompoundTag tag, CallbackInfo callback) {
      ItemStack stack = this.realisticnightvision$getGoggleSlotItem();
      if (!stack.isEmpty()) {
         Player player = (Player)(Object)this;
         tag.put("RealisticNightVisionGoggleSlot", stack.saveOptional(player.registryAccess()));
      }
   }

   @Inject(
      method = {"dropEquipment"},
      at = {@At("TAIL")},
      remap = false,
      require = 1
   )
   private void realisticnightvision$dropGoggleSlotOnDeath(CallbackInfo callback) {
      Player player = (Player)(Object)this;
      if (!player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
         ItemStack stack = this.realisticnightvision$getGoggleSlotItem();
         if (!stack.isEmpty()) {
            this.realisticnightvision$goggleSlot.setItem(0, ItemStack.EMPTY);
            if (!EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
               player.drop(stack, true, false);
            }
         }
      }
   }
}
