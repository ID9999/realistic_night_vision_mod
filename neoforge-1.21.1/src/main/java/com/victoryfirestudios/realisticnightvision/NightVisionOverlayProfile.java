package com.victoryfirestudios.realisticnightvision;

import net.minecraft.resources.ResourceLocation;

public enum NightVisionOverlayProfile {
   MONOCULAR("transparent_mono_ui.png", "transparent_mono_mask.png", "night_vision_pvs14.json", 1.0F, 1),
   BINOCULAR("transparent_bino_ui.png", "transparent_bino_mask.png", "night_vision_pvs31.json", 2.0F, 2),
   PVS7_MONOCULAR("pvs7_ui.png", "transparent_mono_mask.png", "night_vision_green.json", 1.0F, 1),
   RPNVG_BINOCULAR("transparent_rpnvg_ui.png", "transparent_rpnvg_mask.png", "night_vision_rpnvg.json", 3.0F, 2),
   THREE_CIRCLE("transparent_three_circle_ui.png", "transparent_three_circle_mask.png", "night_vision_gpnvg.json", 4.0F, 3);

   private final ResourceLocation overlayTexture;
   private final ResourceLocation maskTexture;
   private final ResourceLocation nightVisionEffect;
   private final float maskMode;
   private final int openingCount;
   static final float OPTICAL_CENTER_Y = 170.5F;

   private NightVisionOverlayProfile(String overlayTextureFile, String maskTextureFile, String nightVisionEffectFile, float maskMode, int openingCount) {
      this.overlayTexture = ResourceLocation.fromNamespaceAndPath("realisticnightvision", "textures/gui/overlays/" + overlayTextureFile);
      this.maskTexture = maskTextureFile != null
         ? ResourceLocation.fromNamespaceAndPath("realisticnightvision", "textures/effect/night_vision/" + maskTextureFile)
         : null;
      this.nightVisionEffect = ResourceLocation.fromNamespaceAndPath("realisticnightvision", "shaders/post/" + nightVisionEffectFile);
      this.maskMode = maskMode;
      this.openingCount = openingCount;
   }

   public int circleCount() {
      return this.openingCount;
   }

   public ResourceLocation overlayTexture() {
      return this.overlayTexture;
   }

   public ResourceLocation maskTexture() {
      return this.maskTexture;
   }

   public ResourceLocation nightVisionEffect() {
      return this.nightVisionEffect;
   }

   public float maskMode() {
      return this.maskMode;
   }

   public boolean usesTextureMask() {
      return this.maskTexture != null;
   }

   public boolean masksEffectToProfile() {
      return this.usesTextureMask();
   }

   float overlayCenterX() {
      return switch (this) {
         case RPNVG_BINOCULAR -> 164.0F;
         case THREE_CIRCLE -> 165.0F;
         default -> 164.5F;
      };
   }

   /** How many clip-on imagers these goggles take: one per optic pod (mono/bino/biocular 1, RPNVG 2, panoramic 4). */
   public int clipOnSlots() {
      return switch (this) {
         case RPNVG_BINOCULAR -> 2;
         case THREE_CIRCLE -> 4;
         default -> 1;
      };
   }

   /**
    * Where a clip-on's field sits in the mask texture (x, texture pixels), by slot (left to right): RPNVG left/right
    * circle; panoramic: outer pods in the left/right circle, inner pods in the centre. Measured from the masks.
    */
   public float clipOnFieldX(int slot) {
      return switch (this) {
         case RPNVG_BINOCULAR -> slot == 0 ? 155.5F : 171.5F;
         case THREE_CIRCLE -> switch (slot) {
            case 0 -> 137.5F;
            case 3 -> 190.5F;
            default -> 164.0F;
         };
         default -> this.maskCenterX();
      };
   }

   float maskCenterX() {
      return this == RPNVG_BINOCULAR ? 164.0F : 164.5F;
   }

   float maskWidthScale() {
      return switch (this) {
         case BINOCULAR -> 1.009009F;
         default -> 1.0F;
         case RPNVG_BINOCULAR -> 0.963964F;
         case THREE_CIRCLE -> 0.9459459F;
      };
   }

   float maskHeightScale() {
      return switch (this) {
         case RPNVG_BINOCULAR -> 1.036036F;
         case THREE_CIRCLE -> 1.1171172F;
         default -> 1.0F;
      };
   }
}
