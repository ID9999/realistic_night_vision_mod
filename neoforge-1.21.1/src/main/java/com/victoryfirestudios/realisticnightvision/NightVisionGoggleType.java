package com.victoryfirestudios.realisticnightvision;

import javax.annotation.Nullable;
import net.minecraft.world.item.ItemStack;

public enum NightVisionGoggleType {
   PVS_14_MONOCULAR("pvs_14_monocular", "pvs14", NightVisionOverlayProfile.MONOCULAR),
   PVS_31_BINOCULARS("pvs_31_binoculars", "pvs31", NightVisionOverlayProfile.BINOCULAR),
   PVS_7_BINOCULAR("pvs_7_binocular", "pvs7", NightVisionOverlayProfile.PVS7_MONOCULAR),
   RPNVG_PANNED("rpnvg_panned", "rpnvg", NightVisionOverlayProfile.RPNVG_BINOCULAR),
   GPNVG_18("gpnvg_18", "1000292319", NightVisionOverlayProfile.THREE_CIRCLE),
   // L3 F-PANO: panoramic (GPNVG view) with a built-in thermal imager between the tubes, fused into the image.
   FPANO("fpano", "fpano", NightVisionOverlayProfile.THREE_CIRCLE),
   // AN/PSQ-42 ENVG-B: articulated binoculars (like the PVS-31) with a built-in thermal imager fused into the image.
   ENVG_B("envg_b", "psq42", NightVisionOverlayProfile.BINOCULAR),
   // Dual bridge mount: carries two monoculars (PVS-14 night vision or Skeet IR thermal) on articulating arms. Its view
   // depends on what is mounted (see overlayProfile(ItemStack)).
   NVG_BRIDGE("nvg_bridge", "skeet_ir", NightVisionOverlayProfile.BINOCULAR);
   /** Whether these goggles have a built-in thermal fusion imager (instead of clip-on slots). */
   public boolean isFusion() {
      return this == FPANO || this == ENVG_B;
   }

   /**
    * The view of the goggles worn: their type's, except for the bridge, which looks like a monocular with one device
    * mounted and like binoculars with two.
    */
   @Nullable
   public static NightVisionOverlayProfile overlayProfile(ItemStack goggles) {
      NightVisionGoggleType type = fromStack(goggles);
      if (type == null) {
         return null;
      }
      if (type == NVG_BRIDGE) {
         return Bridge.monocularView(goggles) ? NightVisionOverlayProfile.MONOCULAR : NightVisionOverlayProfile.BINOCULAR;
      }
      return type.overlayProfile();
   }

   /** Translation key of the goggles' class: monocular, binocular, biocular, panoramic or panoramic fusion. */
   public String classKey() {
      return "tooltip.realisticnightvision.class." + switch (this.base()) {
         case PVS_14_MONOCULAR -> "monocular";
         case PVS_31_BINOCULARS, RPNVG_PANNED -> "binocular";
         case PVS_7_BINOCULAR -> "biocular";
         case FPANO -> "fusion";
         case ENVG_B -> "binocular_fusion";
         case NVG_BRIDGE -> "bridge";
         default -> "panoramic";
      };
   }

   private final String id;
   private final String texturePath;
   private final NightVisionOverlayProfile overlayProfile;

   private NightVisionGoggleType(String id, String texturePath, NightVisionOverlayProfile overlayProfile) {
      this.id = id;
      this.texturePath = texturePath;
      this.overlayProfile = overlayProfile;
   }

   public String id() {
      return this.id;
   }

   public String texturePath() {
      return this.texturePath;
   }

   public NightVisionOverlayProfile overlayProfile() {
      return this.overlayProfile;
   }

   /** The model these goggles share their housing, worn model and animations with (each model is its own now). */
   public NightVisionGoggleType base() {
      return this;
   }
   @Nullable
   public static NightVisionGoggleType fromStack(ItemStack stack) {
      return stack.getItem() instanceof NightVisionGoggleItem goggleItem ? goggleItem.type() : null;
   }

   /** Image intensifier tube phosphor: the colour of the night vision image. */
   public enum Phosphor {
      // Green phosphor (P43): rich green in the shadows, slightly lighter green in the highlights.
      GREEN("Green", new float[]{0.639215F, 1.0F, 0.0F}, new float[]{0.72F, 1.0F, 0.18F}, 1.15F, 0x3FD64F, 0xC6FFB8),
      // White phosphor, from reference photos of real WP tubes: blue-teal in the shadows, light cyan-white in the
      // highlights, and a little brighter overall.
      WHITE("White", new float[]{0.38F, 1.0F, 1.0F}, new float[]{0.78F, 1.0F, 1.0F}, 1.25F, 0x9EE4F0, 0xFFFFFF);

      private final String label;
      private final float[] shadow;
      private final float[] highlight;
      private final float gain;
      private final int labelColor;
      private final int labelShineColor;

      Phosphor(String label, float[] shadow, float[] highlight, float gain, int labelColor, int labelShineColor) {
         this.label = label;
         this.shadow = shadow;
         this.highlight = highlight;
         this.gain = gain;
         this.labelColor = labelColor;
         this.labelShineColor = labelShineColor;
      }

      /** Highlight tint (red, green, blue). */
      public float[] highlight() {
         return this.highlight.clone();
      }

      /** Overall phosphor brightness multiplier. */
      public float gain() {
         return this.gain;
      }

      public String label() {
         return this.label;
      }

      /** Shadow tint, red component. */
      public float red() {
         return this.shadow[0];
      }

      public float green() {
         return this.shadow[1];
      }

      public float blue() {
         return this.shadow[2];
      }

      public int labelColor() {
         return this.labelColor;
      }

      public int labelShineColor() {
         return this.labelShineColor;
      }
   }
}
