package com.victoryfirestudios.realisticnightvision.port;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;

/** Item stacks stored inside an item, in a named list of its tag. */
public final class ItemContainerContents {
   private final CompoundTag tag;

   private ItemContainerContents(CompoundTag tag) {
      this.tag = tag;
   }

   @Nullable
   public static ItemContainerContents get(ItemStack stack, String key) {
      CompoundTag tag = stack.getTag();
      return tag == null || !tag.contains(key, Tag.TAG_COMPOUND) ? null : new ItemContainerContents(tag.getCompound(key));
   }

   public static void set(ItemStack stack, String key, List<ItemStack> items) {
      ListTag list = new ListTag();
      for (int i = 0; i < items.size(); i++) {
         if (!items.get(i).isEmpty()) {
            CompoundTag entry = new CompoundTag();
            entry.putByte("Slot", (byte)i);
            items.get(i).save(entry);
            list.add(entry);
         }
      }
      CompoundTag tag = new CompoundTag();
      tag.put("Items", list);
      stack.getOrCreateTag().put(key, tag);
   }

   public static void remove(ItemStack stack, String key) {
      stack.removeTagKey(key);
   }

   public void copyInto(NonNullList<ItemStack> items) {
      items.clear();
      ContainerHelper.loadAllItems(this.tag, items);
   }
}