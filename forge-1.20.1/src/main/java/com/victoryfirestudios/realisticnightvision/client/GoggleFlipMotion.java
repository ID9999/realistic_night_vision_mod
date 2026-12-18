package com.victoryfirestudios.realisticnightvision.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.util.Mth;

record GoggleFlipMotion(GoggleFlipMotion.Clip up, GoggleFlipMotion.Clip down) {
   static GoggleFlipMotion read(JsonObject export, String bone) {
      return read(export, bone, bone);
   }

   /** {@code name}: the clips' name (animation.<name>.*); {@code bone}: the optics bone they move. */
   static GoggleFlipMotion read(JsonObject export, String name, String bone) {
      if (!"1.8.0".equals(export.get("format_version").getAsString())) {
         throw new IllegalArgumentException("Unsupported goggle animation format");
      } else {
         JsonObject clips = export.getAsJsonObject("animations");
         String prefix = "animation." + name + ".";
         GoggleFlipMotion.Clip up = GoggleFlipMotion.Clip.read(clips.getAsJsonObject(prefix + "off_state"), bone);
         GoggleFlipMotion.Clip down = GoggleFlipMotion.Clip.read(clips.getAsJsonObject(prefix + "on_state"), bone);
         if (up.startDegrees == down.endDegrees && up.endDegrees == down.startDegrees) {
            return new GoggleFlipMotion(up, down);
         } else {
            throw new IllegalArgumentException("Goggle flip clips do not share their endpoint angles");
         }
      }
   }

   float angle(float deployed) {
      return Mth.lerp(deployed, this.up.endDegrees, this.down.endDegrees);
   }

   float scale(float deployed) {
      return Mth.lerp(deployed, this.up.scale, this.down.scale);
   }

   record Clip(float startDegrees, float endDegrees, float durationMillis, float scale) {
      static GoggleFlipMotion.Clip read(JsonObject clip, String bone) {
         float seconds = clip.get("animation_length").getAsFloat();
         JsonObject optic = clip.getAsJsonObject("bones").getAsJsonObject(bone);
         JsonObject keys = optic.getAsJsonObject("rotation");
         if ("hold_on_last_frame".equals(clip.get("loop").getAsString()) && !(seconds <= 0.0F) && keys.size() == 2) {
            float start = xRotation(keys.getAsJsonArray("0.0"));
            float end = xRotation(keys.getAsJsonArray(Float.toString(seconds)));
            return new GoggleFlipMotion.Clip(start, end, seconds * 1000.0F, optic.get("scale").getAsFloat());
         } else {
            throw new IllegalArgumentException("Expected a two-key, one-shot goggle flip");
         }
      }

      private static float xRotation(JsonArray key) {
         if (key.size() == 3 && key.get(1).getAsFloat() == 0.0F && key.get(2).getAsFloat() == 0.0F) {
            return key.get(0).getAsFloat();
         } else {
            throw new IllegalArgumentException("Expected a rotation about the goggle hinge");
         }
      }
   }
}
