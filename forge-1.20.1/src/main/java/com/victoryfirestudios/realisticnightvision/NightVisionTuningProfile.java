package com.victoryfirestudios.realisticnightvision;

import javax.annotation.Nullable;

public enum NightVisionTuningProfile {
   PVS14("pvs14", "PVS14", NightVisionOverlayProfile.MONOCULAR),
   PVS31("pvs31", "PVS31", NightVisionOverlayProfile.BINOCULAR),
   PVS7("pvs7", "PVS7", NightVisionOverlayProfile.PVS7_MONOCULAR),
   RPNVG("rpnvg", "RPNVG", NightVisionOverlayProfile.RPNVG_BINOCULAR),
   GPNVG("gpnvg", "GPNVG", NightVisionOverlayProfile.THREE_CIRCLE);

   private final String id;
   private final String displayName;
   private final NightVisionOverlayProfile overlayProfile;

   private NightVisionTuningProfile(String id, String displayName, NightVisionOverlayProfile overlayProfile) {
      this.id = id;
      this.displayName = displayName;
      this.overlayProfile = overlayProfile;
   }

   public String id() {
      return this.id;
   }

   public String displayName() {
      return this.displayName;
   }

   public NightVisionOverlayProfile overlayProfile() {
      return this.overlayProfile;
   }

   @Nullable
   public static NightVisionTuningProfile fromOverlayProfile(@Nullable NightVisionOverlayProfile overlayProfile) {
      if (overlayProfile == null) {
         return null;
      } else {
         for (NightVisionTuningProfile profile : values()) {
            if (profile.overlayProfile == overlayProfile) {
               return profile;
            }
         }

         return null;
      }
   }

   @Nullable
   public static NightVisionTuningProfile byId(String id) {
      for (NightVisionTuningProfile profile : values()) {
         if (profile.id.equals(id)) {
            return profile;
         }
      }

      return null;
   }
}
