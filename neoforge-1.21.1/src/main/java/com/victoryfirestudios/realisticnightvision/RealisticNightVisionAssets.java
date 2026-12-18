package com.victoryfirestudios.realisticnightvision;

import net.minecraft.resources.ResourceLocation;

public final class RealisticNightVisionAssets {
   private static final ResourceLocation NIGHT_VISION_EFFECT = id("shaders/post/night_vision_green.json");
   private static final ResourceLocation DEFAULT_MODEL = itemModel(NightVisionGoggleType.PVS_31_BINOCULARS.id());

   private RealisticNightVisionAssets() {
   }

   public static ResourceLocation nightVisionEffect() {
      return NIGHT_VISION_EFFECT;
   }

   public static ResourceLocation nightVisionEffect(NightVisionOverlayProfile overlayProfile) {
      return overlayProfile != null ? overlayProfile.nightVisionEffect() : NIGHT_VISION_EFFECT;
   }

   public static ResourceLocation defaultModel() {
      return DEFAULT_MODEL;
   }

   public static ResourceLocation itemModel(String path) {
      return id("item/" + path);
   }

   public static ResourceLocation itemDefinition(String path) {
      return id("items/" + path + ".json");
   }

   private static ResourceLocation id(String path) {
      return ResourceLocation.fromNamespaceAndPath("realisticnightvision", path);
   }
}
