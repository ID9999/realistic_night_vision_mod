package com.victoryfirestudios.realisticnightvision;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map.Entry;

public final class NightVisionTuning {
   static final float DEFAULT_OVERLAY_SCALE = 2.2780015F;
   static final float DEFAULT_OVERLAY_OFFSET_X = 0.0F;
   static final float DEFAULT_OVERLAY_OFFSET_Y = 0.0F;
   static final float DEFAULT_SHADER_MASK_SCALE = 2.5285819F;
   static final float DEFAULT_SHADER_MASK_OFFSET_X = 0.0F;
   static final float DEFAULT_SHADER_MASK_OFFSET_Y = 0.0F;
   private NightVisionTuning.Values globalValues;
   private final EnumMap<NightVisionTuningProfile, NightVisionTuning.Overrides> profileOverrides = new EnumMap<>(NightVisionTuningProfile.class);

   private NightVisionTuning(NightVisionTuning.Values globalValues) {
      this.globalValues = globalValues;

      for (NightVisionTuningProfile profile : NightVisionTuningProfile.values()) {
         this.profileOverrides.put(profile, new NightVisionTuning.Overrides());
      }
   }

   public static NightVisionTuning defaults() {
      return new NightVisionTuning(new NightVisionTuning.Values(2.2780015F, 0.0F, 0.0F, 2.5285819F, 0.0F, 0.0F));
   }

   public NightVisionTuning.Values globalValues() {
      return this.globalValues;
   }

   public NightVisionTuning.Values effectiveValues(NightVisionTuningProfile profile) {
      NightVisionTuning.Overrides overrides = this.profileOverrides.get(profile);
      return overrides != null ? overrides.apply(this.globalValues) : this.globalValues;
   }

   public String describeProfileOverride(NightVisionTuningProfile profile) {
      NightVisionTuning.Overrides overrides = this.profileOverrides.get(profile);
      return overrides != null ? overrides.describe() : "none";
   }

   public NightVisionTuning.Values effectiveValues(NightVisionOverlayProfile overlayProfile) {
      NightVisionTuningProfile tuningProfile = NightVisionTuningProfile.fromOverlayProfile(overlayProfile);
      return tuningProfile != null ? this.effectiveValues(tuningProfile) : this.globalValues;
   }

   public float setGlobal(NightVisionTuning.Target target, NightVisionTuning.Axis axis, float value) {
      validate(target, axis, value);
      this.globalValues = this.globalValues.with(target, axis, value);
      return value;
   }

   public float addGlobal(NightVisionTuning.Target target, NightVisionTuning.Axis axis, float delta) {
      return this.setGlobal(target, axis, this.globalValues.get(target, axis) + delta);
   }

   public float setProfile(NightVisionTuningProfile profile, NightVisionTuning.Target target, NightVisionTuning.Axis axis, float value) {
      validate(target, axis, value);
      this.profileOverrides.get(profile).set(target, axis, value);
      return value;
   }

   public float addProfile(NightVisionTuningProfile profile, NightVisionTuning.Target target, NightVisionTuning.Axis axis, float delta) {
      return this.setProfile(profile, target, axis, this.effectiveValues(profile).get(target, axis) + delta);
   }

   public void resetGlobal() {
      this.globalValues = defaults().globalValues;

      for (NightVisionTuning.Overrides overrides : this.profileOverrides.values()) {
         overrides.clear();
      }
   }

   public void resetProfile(NightVisionTuningProfile profile) {
      this.profileOverrides.get(profile).clear();
   }

   public void copyFrom(NightVisionTuning other) {
      this.globalValues = other.globalValues;

      for (Entry<NightVisionTuningProfile, NightVisionTuning.Overrides> entry : this.profileOverrides.entrySet()) {
         entry.getValue().copyFrom(other.profileOverrides.get(entry.getKey()));
      }
   }

   JsonObject toJson() {
      JsonObject root = new JsonObject();
      root.addProperty("version", 2);
      root.add("global", this.globalValues.toJson());
      JsonObject profiles = new JsonObject();

      for (NightVisionTuningProfile profile : NightVisionTuningProfile.values()) {
         JsonObject overrideJson = this.profileOverrides.get(profile).toJson();
         if (overrideJson.size() > 0) {
            profiles.add(profile.id(), overrideJson);
         }
      }

      root.add("profiles", profiles);
      return root;
   }

   static NightVisionTuning fromJson(JsonObject root) {
      root = root.deepCopy();
      if (!root.has("version") || root.get("version").getAsInt() < 2) {
         if (root.has("global") && root.get("global").isJsonObject()) {
            migrateLegacyGeometry(root.getAsJsonObject("global"));
         }

         if (root.has("profiles") && root.get("profiles").isJsonObject()) {
            for (NightVisionTuningProfile profile : NightVisionTuningProfile.values()) {
               JsonElement element = root.getAsJsonObject("profiles").get(profile.id());
               if (element != null && element.isJsonObject()) {
                  migrateLegacyGeometry(element.getAsJsonObject());
               }
            }
         }
      }

      NightVisionTuning tuning = defaults();
      if (root.has("global") && root.get("global").isJsonObject()) {
         tuning.globalValues = NightVisionTuning.Values.fromJson(root.getAsJsonObject("global"), tuning.globalValues);
      }

      if (root.has("profiles") && root.get("profiles").isJsonObject()) {
         JsonObject profiles = root.getAsJsonObject("profiles");

         for (NightVisionTuningProfile profilex : NightVisionTuningProfile.values()) {
            JsonElement element = profiles.get(profilex.id());
            if (element != null && element.isJsonObject()) {
               tuning.profileOverrides.get(profilex).copyFrom(NightVisionTuning.Overrides.fromJson(element.getAsJsonObject()));
            }
         }
      }

      return tuning;
   }

   private static void migrateLegacyGeometry(JsonObject values) {
      migrateLegacyValue(values, "overlayOffsetY", -77.0F, 0.0F);
      migrateLegacyValue(values, "shaderMaskScale", 2.2780015F, 2.5285819F);
   }

   private static void migrateLegacyValue(JsonObject values, String name, float oldValue, float newValue) {
      try {
         if (values.has(name) && values.get(name).getAsFloat() == oldValue) {
            values.addProperty(name, newValue);
         }
      } catch (RuntimeException var5) {
      }
   }

   static void validate(NightVisionTuning.Target target, NightVisionTuning.Axis axis, float value) {
      if (!Float.isFinite(value)) {
         throw new IllegalArgumentException("Value must be finite");
      } else if (axis == NightVisionTuning.Axis.SCALE && value <= 0.0F) {
         throw new IllegalArgumentException("Scale must be greater than 0");
      } else if (target == NightVisionTuning.Target.OVERLAY && axis == NightVisionTuning.Axis.SCALE && value > 10.0F) {
         throw new IllegalArgumentException("Overlay scale must be 10.0 or less");
      } else if (target == NightVisionTuning.Target.SHADER && axis == NightVisionTuning.Axis.SCALE && value > 10.0F) {
         throw new IllegalArgumentException("Shader scale must be 10.0 or less");
      } else if (axis != NightVisionTuning.Axis.SCALE && Math.abs(value) > 10000.0F) {
         throw new IllegalArgumentException("Offset must be between -10000 and 10000");
      }
   }

   private static String propertyName(NightVisionTuning.Target target, NightVisionTuning.Axis axis) {
      String prefix = target == NightVisionTuning.Target.OVERLAY ? "overlay" : "shaderMask";

      return prefix + switch (axis) {
         case SCALE -> "Scale";
         case X -> "OffsetX";
         case Y -> "OffsetY";
      };
   }

   static String format(float value) {
      return String.format(Locale.ROOT, "%.3f", value);
   }

   public static enum Axis {
      SCALE("scale"),
      X("x"),
      Y("y");

      private final String id;

      private Axis(String id) {
         this.id = id;
      }

      public String id() {
         return this.id;
      }
   }

   static final class Overrides {
      private Float overlayScale;
      private Float overlayOffsetX;
      private Float overlayOffsetY;
      private Float shaderMaskScale;
      private Float shaderMaskOffsetX;
      private Float shaderMaskOffsetY;

      NightVisionTuning.Values apply(NightVisionTuning.Values globalValues) {
         return new NightVisionTuning.Values(
            this.overlayScale != null ? this.overlayScale : globalValues.overlayScale,
            this.overlayOffsetX != null ? this.overlayOffsetX : globalValues.overlayOffsetX,
            this.overlayOffsetY != null ? this.overlayOffsetY : globalValues.overlayOffsetY,
            this.shaderMaskScale != null ? this.shaderMaskScale : globalValues.shaderMaskScale,
            this.shaderMaskOffsetX != null ? this.shaderMaskOffsetX : globalValues.shaderMaskOffsetX,
            this.shaderMaskOffsetY != null ? this.shaderMaskOffsetY : globalValues.shaderMaskOffsetY
         );
      }

      void set(NightVisionTuning.Target target, NightVisionTuning.Axis axis, float value) {
         switch (target) {
            case OVERLAY:
               switch (axis) {
                  case SCALE:
                     this.overlayScale = value;
                     return;
                  case X:
                     this.overlayOffsetX = value;
                     return;
                  case Y:
                     this.overlayOffsetY = value;
                     return;
                  default:
                     return;
               }
            case SHADER:
               switch (axis) {
                  case SCALE:
                     this.shaderMaskScale = value;
                     break;
                  case X:
                     this.shaderMaskOffsetX = value;
                     break;
                  case Y:
                     this.shaderMaskOffsetY = value;
               }
         }
      }

      void clear() {
         this.overlayScale = null;
         this.overlayOffsetX = null;
         this.overlayOffsetY = null;
         this.shaderMaskScale = null;
         this.shaderMaskOffsetX = null;
         this.shaderMaskOffsetY = null;
      }

      void copyFrom(NightVisionTuning.Overrides other) {
         this.overlayScale = other.overlayScale;
         this.overlayOffsetX = other.overlayOffsetX;
         this.overlayOffsetY = other.overlayOffsetY;
         this.shaderMaskScale = other.shaderMaskScale;
         this.shaderMaskOffsetX = other.shaderMaskOffsetX;
         this.shaderMaskOffsetY = other.shaderMaskOffsetY;
      }

      JsonObject toJson() {
         JsonObject json = new JsonObject();
         addNullable(json, "overlayScale", this.overlayScale);
         addNullable(json, "overlayOffsetX", this.overlayOffsetX);
         addNullable(json, "overlayOffsetY", this.overlayOffsetY);
         addNullable(json, "shaderMaskScale", this.shaderMaskScale);
         addNullable(json, "shaderMaskOffsetX", this.shaderMaskOffsetX);
         addNullable(json, "shaderMaskOffsetY", this.shaderMaskOffsetY);
         return json;
      }

      String describe() {
         return String.format(
            Locale.ROOT,
            "overlay scale/x/y=%s/%s/%s, shader scale/x/y=%s/%s/%s",
            describe(this.overlayScale),
            describe(this.overlayOffsetX),
            describe(this.overlayOffsetY),
            describe(this.shaderMaskScale),
            describe(this.shaderMaskOffsetX),
            describe(this.shaderMaskOffsetY)
         );
      }

      private static String describe(Float value) {
         return value != null ? NightVisionTuning.format(value) : "inherit";
      }

      static NightVisionTuning.Overrides fromJson(JsonObject json) {
         NightVisionTuning.Overrides overrides = new NightVisionTuning.Overrides();

         for (NightVisionTuning.Target target : NightVisionTuning.Target.values()) {
            for (NightVisionTuning.Axis axis : NightVisionTuning.Axis.values()) {
               String name = NightVisionTuning.propertyName(target, axis);
               if (json.has(name) && json.get(name).isJsonPrimitive()) {
                  try {
                     float value = json.get(name).getAsFloat();
                     NightVisionTuning.validate(target, axis, value);
                     overrides.set(target, axis, value);
                  } catch (RuntimeException var12) {
                  }
               }
            }
         }

         return overrides;
      }

      private static void addNullable(JsonObject json, String name, Float value) {
         if (value != null) {
            json.addProperty(name, value);
         }
      }
   }

   public static enum Target {
      OVERLAY("overlay"),
      SHADER("shader");

      private final String id;

      private Target(String id) {
         this.id = id;
      }

      public String id() {
         return this.id;
      }
   }

   public record Values(float overlayScale, float overlayOffsetX, float overlayOffsetY, float shaderMaskScale, float shaderMaskOffsetX, float shaderMaskOffsetY) {
      public float get(NightVisionTuning.Target target, NightVisionTuning.Axis axis) {
         return switch (target) {
            case OVERLAY -> {
               switch (axis) {
                  case SCALE:
                     yield this.overlayScale;
                  case X:
                     yield this.overlayOffsetX;
                  case Y:
                     yield this.overlayOffsetY;
                  default:
                     throw new MatchException(null, null);
               }
            }
            case SHADER -> {
               switch (axis) {
                  case SCALE:
                     yield this.shaderMaskScale;
                  case X:
                     yield this.shaderMaskOffsetX;
                  case Y:
                     yield this.shaderMaskOffsetY;
                  default:
                     throw new MatchException(null, null);
               }
            }
         };
      }

      NightVisionTuning.Values with(NightVisionTuning.Target target, NightVisionTuning.Axis axis, float value) {
         return switch (target) {
            case OVERLAY -> {
               switch (axis) {
                  case SCALE:
                     yield new NightVisionTuning.Values(
                        value, this.overlayOffsetX, this.overlayOffsetY, this.shaderMaskScale, this.shaderMaskOffsetX, this.shaderMaskOffsetY
                     );
                  case X:
                     yield new NightVisionTuning.Values(
                        this.overlayScale, value, this.overlayOffsetY, this.shaderMaskScale, this.shaderMaskOffsetX, this.shaderMaskOffsetY
                     );
                  case Y:
                     yield new NightVisionTuning.Values(
                        this.overlayScale, this.overlayOffsetX, value, this.shaderMaskScale, this.shaderMaskOffsetX, this.shaderMaskOffsetY
                     );
                  default:
                     throw new MatchException(null, null);
               }
            }
            case SHADER -> {
               switch (axis) {
                  case SCALE:
                     yield new NightVisionTuning.Values(
                        this.overlayScale, this.overlayOffsetX, this.overlayOffsetY, value, this.shaderMaskOffsetX, this.shaderMaskOffsetY
                     );
                  case X:
                     yield new NightVisionTuning.Values(
                        this.overlayScale, this.overlayOffsetX, this.overlayOffsetY, this.shaderMaskScale, value, this.shaderMaskOffsetY
                     );
                  case Y:
                     yield new NightVisionTuning.Values(
                        this.overlayScale, this.overlayOffsetX, this.overlayOffsetY, this.shaderMaskScale, this.shaderMaskOffsetX, value
                     );
                  default:
                     throw new MatchException(null, null);
               }
            }
         };
      }

      JsonObject toJson() {
         JsonObject json = new JsonObject();
         json.addProperty("overlayScale", this.overlayScale);
         json.addProperty("overlayOffsetX", this.overlayOffsetX);
         json.addProperty("overlayOffsetY", this.overlayOffsetY);
         json.addProperty("shaderMaskScale", this.shaderMaskScale);
         json.addProperty("shaderMaskOffsetX", this.shaderMaskOffsetX);
         json.addProperty("shaderMaskOffsetY", this.shaderMaskOffsetY);
         return json;
      }

      static NightVisionTuning.Values fromJson(JsonObject json, NightVisionTuning.Values fallback) {
         NightVisionTuning.Values values = fallback;

         for (NightVisionTuning.Target target : NightVisionTuning.Target.values()) {
            for (NightVisionTuning.Axis axis : NightVisionTuning.Axis.values()) {
               String name = NightVisionTuning.propertyName(target, axis);
               if (json.has(name) && json.get(name).isJsonPrimitive()) {
                  try {
                     float value = json.get(name).getAsFloat();
                     NightVisionTuning.validate(target, axis, value);
                     values = values.with(target, axis, value);
                  } catch (RuntimeException var13) {
                     values = values.with(target, axis, fallback.get(target, axis));
                  }
               }
            }
         }

         return values;
      }
   }
}
