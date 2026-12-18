package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * The "off" pose of articulated binoculars (PVS-31): how far each pod is folded up on its arm, and whether the mount
 * flips the goggles up or leaves them down in front of the eyes. Switched on, the goggles are always in their normal
 * position. Stored on the goggles item: left pod, right pod (degrees folded up), mount (1 = stays down, 0 = flips up).
 * Left down and off with a pod still in front of an eye, the wearer looks into the switched-off goggles (black).
 */
public final class GoggleArticulation {
   public static final int LEFT = 0;
   public static final int RIGHT = 1;
   public static final int MOUNT = 2;
   public static final int VALUES = 3;
   /** How far a pod folds: a little inward (negative) up to fully stowed. */
   public static final float POD_MIN = -15.0F;
   public static final float POD_MAX = 165.0F;
   /** A pod folded up more than this no longer covers its eye. */
   public static final float POD_CLEAR_ANGLE = 45.0F;
   private static final String[] KEYS = {"RnvArtLeft", "RnvArtRight", "RnvArtMountDown"};

   private GoggleArticulation() {
   }

   /** Whether these goggles have articulated pods. */
   public static boolean isArticulated(ItemStack goggles) {
      NightVisionGoggleType type = NightVisionGoggleType.fromStack(goggles);
      return type == NightVisionGoggleType.PVS_31_BINOCULARS || type == NightVisionGoggleType.NVG_BRIDGE
         || type == NightVisionGoggleType.ENVG_B;
   }

   public static float[] get(ItemStack goggles) {
      float[] values = new float[VALUES];
      CustomData data = goggles.get(DataComponents.CUSTOM_DATA);
      if (data != null && isArticulated(goggles)) {
         CompoundTag tag = data.copyTag();
         for (int i = 0; i < VALUES; i++) {
            values[i] = tag.getFloat(KEYS[i]);
         }
      }
      return values;
   }

   public static void set(ItemStack goggles, float[] values) {
      if (values.length < VALUES) {
         return;
      }
      float[] clamped = new float[VALUES];
      for (int i = 0; i < VALUES; i++) {
         float v = Float.isFinite(values[i]) ? values[i] : 0.0F;
         clamped[i] = i == MOUNT ? (v > 0.5F ? 1.0F : 0.0F) : Mth.clamp(v, POD_MIN, POD_MAX);
      }
      CustomData.update(DataComponents.CUSTOM_DATA, goggles, tag -> {
         for (int i = 0; i < VALUES; i++) {
            tag.putFloat(KEYS[i], clamped[i]);
         }
         tag.remove("RnvArtTilt");
      });
   }

   /** Off pose: the mount leaves the goggles down in front of the eyes (instead of flipping them up). */
   public static boolean mountStaysDown(ItemStack goggles) {
      return isArticulated(goggles) && get(goggles)[MOUNT] > 0.5F;
   }

   /** Any off pose set (pods folded, or the mount staying down). */
   public static boolean hasOffPose(ItemStack goggles) {
      float[] values = get(goggles);
      return Math.abs(values[LEFT]) > 0.5F || Math.abs(values[RIGHT]) > 0.5F || values[MOUNT] > 0.5F;
   }

   /** How many pods are in front of an eye (0 to 2), in the off pose. */
   public static int podsOverEyes(ItemStack goggles) {
      float[] values = get(goggles);
      return (values[LEFT] < POD_CLEAR_ANGLE ? 1 : 0) + (values[RIGHT] < POD_CLEAR_ANGLE ? 1 : 0);
   }

   /** Switched off, left down, with at least one pod still in front of an eye: the wearer looks into the dark goggles. */
   public static boolean blocksEyesWhenOff(ItemStack goggles) {
      if (!mountStaysDown(goggles)) {
         return false;
      }
      float[] values = get(goggles);
      return values[LEFT] < POD_CLEAR_ANGLE || values[RIGHT] < POD_CLEAR_ANGLE;
   }
}
