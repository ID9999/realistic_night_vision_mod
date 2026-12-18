package com.victoryfirestudios.realisticnightvision.client;

import javax.annotation.Nullable;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class EnvironmentalDarkness {
   private EnvironmentalDarkness() {
   }

   /** Fraction of normal brightness kept in total darkness, set per world with the darkness controller (default 0.1). */
   public static float minRetention() {
      return 1.0F - com.victoryfirestudios.realisticnightvision.WorldDarkness.darkness();
   }

   /** Usable light (0-1) from which nothing is darkened any more (default 0.7, light level 10.5). */
   public static float wellLit() {
      return com.victoryfirestudios.realisticnightvision.WorldDarkness.fullLight() / 15.0F;
   }

   /** Whether the darkness is switched on at all in this world. */
   public static boolean enabled() {
      return minRetention() < 0.999F;
   }

   /** Night vision / conduit power switch the darkness off (the full-screen potion view takes over). */
   public static boolean hasVisionEffect(@Nullable LivingEntity player) {
      return player != null && (player.hasEffect(MobEffects.NIGHT_VISION) || player.hasEffect(MobEffects.CONDUIT_POWER));
   }

   public static boolean shouldApply(boolean worldPresent, boolean supportedDimension, boolean activePostEffect, boolean visionEffect) {
      return worldPresent && supportedDimension && !activePostEffect && !visionEffect && enabled();
   }

   /** Overworld-like dimensions only: the Nether, End and fixed-light dimensions are never darkened. */
   public static boolean supportsDimension(@Nullable ClientLevel level) {
      return level != null
         && level.dimensionType().natural()
         && level.dimensionType().hasSkyLight()
         && !level.dimensionType().hasFixedTime()
         && level.dimensionType().ambientLight() == 0.0F
         && !level.effects().forceBrightLightmap();
   }

   public static float retention(float blockLight, float skyLight, float skyBrightness) {
      if (Float.isFinite(blockLight) && Float.isFinite(skyLight) && Float.isFinite(skyBrightness)) {
         // Lamp light opens the darkness up quickly, so the whole area a lamp lights shows; sky light more slowly.
         float block = unit(unit(blockLight / 15.0F) / wellLit());
         float lampLit = 1.0F - (1.0F - block) * (1.0F - block);
         float minRetention = minRetention();
         return Math.max(minRetention + (1.0F - minRetention) * lampLit, retentionForLight(unit(skyLight / 15.0F) * unit(skyBrightness)));
      } else {
         return 1.0F;
      }
   }

   /** Brightness kept for a normalized usable light level (0 = pitch black, 1 = full light). */
   public static float retentionForLight(float usableLight) {
      if (!Float.isFinite(usableLight)) {
         return 1.0F;
      }
      float minRetention = minRetention();
      float t = unit(usableLight / wellLit());
      float smooth = t * t * (3.0F - 2.0F * t);
      return minRetention + (1.0F - minRetention) * smooth;
   }

   public static int apply(int abgr, float blockLight, float skyLight, float skyBrightness, boolean enabled) {
      if (!enabled) {
         return abgr;
      } else {
         float scale = retention(blockLight, skyLight, skyBrightness);
         if (scale == 1.0F) {
            return abgr;
         } else {
            int red = Math.round((abgr & 0xFF) * scale);
            int green = Math.round((abgr >>> 8 & 0xFF) * scale);
            int blue = Math.round((abgr >>> 16 & 0xFF) * scale);
            return abgr & 0xFF000000 | blue << 16 | green << 8 | red;
         }
      }
   }

   private static float unit(float value) {
      return net.minecraft.util.Mth.clamp(value, 0.0F, 1.0F);
   }
}
