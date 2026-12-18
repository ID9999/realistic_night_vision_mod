package com.victoryfirestudios.realisticnightvision.port;

import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** The 1.21 custom data component, on a 1.20.1 item tag. */
public final class CustomData {
   private final CompoundTag tag;

   private CustomData(CompoundTag tag) {
      this.tag = tag;
   }

   @Nullable
   public static CustomData of(ItemStack stack) {
      CompoundTag tag = stack.getTag();
      return tag == null ? null : new CustomData(tag);
   }

   public static void update(ItemStack stack, Consumer<CompoundTag> change) {
      if (stack.isEmpty()) {
         return;
      }
      CompoundTag tag = stack.getOrCreateTag();
      change.accept(tag);
      if (tag.isEmpty()) {
         stack.setTag(null);
      }
   }

   public CompoundTag copyTag() {
      return this.tag.copy();
   }

   public boolean contains(String key) {
      return this.tag.contains(key);
   }

   public boolean isEmpty() {
      return this.tag.isEmpty();
   }
}