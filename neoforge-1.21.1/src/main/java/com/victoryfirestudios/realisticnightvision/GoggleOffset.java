package com.victoryfirestudios.realisticnightvision;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Where the goggles sit on the head, adjustable by the wearer: forward, up and sideways, in model pixels (1/16 block).
 * Stored on the goggles item itself, so it stays with the goggles, is saved with them and is seen by other players.
 */
public final class GoggleOffset {
   /** Largest offset in each direction, in pixels. */
   public static final float RANGE = 4.0F;
   private static final String FORWARD = "RnvOffsetForward";
   private static final String UP = "RnvOffsetUp";
   private static final String SIDE = "RnvOffsetSide";

   private GoggleOffset() {
   }

   /** forward, up, side (pixels). */
   public static float[] get(ItemStack stack) {
      CustomData data = stack.get(DataComponents.CUSTOM_DATA);
      if (data == null || !data.contains(FORWARD)) {
         return new float[3];
      }
      CompoundTag tag = data.copyTag();
      return new float[]{tag.getFloat(FORWARD), tag.getFloat(UP), tag.getFloat(SIDE)};
   }

   public static void set(ItemStack stack, float forward, float up, float side) {
      float f = clamp(forward);
      float u = clamp(up);
      float s = clamp(side);
      CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
         tag.putFloat(FORWARD, f);
         tag.putFloat(UP, u);
         tag.putFloat(SIDE, s);
      });
   }

   /** Moves the pose (in head space, after the head's own transform) by the stack's offset. */
   public static void apply(PoseStack poseStack, ItemStack stack) {
      float[] offset = get(stack);
      if (offset[0] != 0.0F || offset[1] != 0.0F || offset[2] != 0.0F) {
         // Head space: -z is the face, -y is up, +x is the wearer's left.
         poseStack.translate(offset[2] / 16.0F, -offset[1] / 16.0F, -offset[0] / 16.0F);
      }
   }

   private static float clamp(float value) {
      return Float.isFinite(value) ? Mth.clamp(value, -RANGE, RANGE) : 0.0F;
   }
}
