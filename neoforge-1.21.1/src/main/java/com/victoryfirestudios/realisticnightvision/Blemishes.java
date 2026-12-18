package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Blemishes: permanent black spots on an image intensifier tube, burnt in by very strong light (the sun, or staring
 * into a bright lamp for minutes) while the tube is on. Stored on the tube item itself, so they stay with the tube when
 * it is taken out of one housing and fitted into another.
 * Each blemish is x, y (offset from the tube's centre, in overlay mask pixels) and radius (fraction of the screen
 * height).
 */
public final class Blemishes {
   /** Spots per tube (lines are made of many overlapping spots). */
   public static final int MAX = 128;
   public static final float MAX_RADIUS = 0.08F;
   /** Farthest a blemish can be from the tube's centre (mask pixels). */
   public static final float MAX_OFFSET = 64.0F;
   private static final String KEY = "RnvTubeBlemishes";

   private Blemishes() {
   }

   /** x, y, radius for each blemish, flattened. */
   public static float[] get(ItemStack tube) {
      CustomData data = tube.get(DataComponents.CUSTOM_DATA);
      if (data == null || !data.contains(KEY)) {
         return new float[0];
      }
      ListTag list = data.copyTag().getList(KEY, Tag.TAG_FLOAT);
      int count = Math.min(list.size() / 3, MAX);
      float[] values = new float[count * 3];
      for (int i = 0; i < values.length; i++) {
         values[i] = list.getFloat(i);
      }
      return values;
   }

   public static int count(ItemStack tube) {
      return get(tube).length / 3;
   }

   public static void set(ItemStack tube, float[] values) {
      int count = Math.min(values.length / 3, MAX);
      ListTag list = new ListTag();
      for (int i = 0; i < count; i++) {
         float x = values[i * 3];
         float y = values[i * 3 + 1];
         float r = values[i * 3 + 2];
         if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(r)) {
            continue;
         }
         list.add(FloatTag.valueOf(Mth.clamp(x, -MAX_OFFSET, MAX_OFFSET)));
         list.add(FloatTag.valueOf(Mth.clamp(y, -MAX_OFFSET, MAX_OFFSET)));
         list.add(FloatTag.valueOf(Mth.clamp(r, 0.0F, MAX_RADIUS)));
      }
      CustomData.update(DataComponents.CUSTOM_DATA, tube, (CompoundTag tag) -> {
         if (list.isEmpty()) {
            tag.remove(KEY);
         } else {
            tag.put(KEY, list);
         }
      });
      if (tube.get(DataComponents.CUSTOM_DATA) != null && tube.get(DataComponents.CUSTOM_DATA).isEmpty()) {
         tube.remove(DataComponents.CUSTOM_DATA);
      }
   }
}
