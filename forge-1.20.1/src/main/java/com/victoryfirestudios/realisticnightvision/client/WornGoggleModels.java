package com.victoryfirestudios.realisticnightvision.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class WornGoggleModels extends SimplePreparableReloadListener<Map<NightVisionGoggleType, WornGoggleModels.Rig>> {
   static final WornGoggleModels INSTANCE = new WornGoggleModels();
   private static final Map<String, int[]> FACE_CORNERS = Map.of(
      "north",
      new int[]{6, 2, 0, 4},
      "east",
      new int[]{2, 3, 1, 0},
      "south",
      new int[]{3, 7, 5, 1},
      "west",
      new int[]{7, 6, 4, 5},
      "up",
      new int[]{7, 3, 2, 6},
      "down",
      new int[]{4, 0, 1, 5}
   );
   private Map<NightVisionGoggleType, WornGoggleModels.Rig> models = Map.of();

   private WornGoggleModels() {
   }

   public static WornGoggleModels listener() {
      return INSTANCE;
   }

   static WornGoggleModels.Rig get(NightVisionGoggleType type) {
      // White phosphor goggles share the worn model of their green counterpart.
      return type == null ? null : INSTANCE.models.get(type.base());
   }

   public static boolean hasModel(NightVisionGoggleType type) {
      return get(type) != null;
   }

   protected Map<NightVisionGoggleType, WornGoggleModels.Rig> prepare(ResourceManager manager, ProfilerFiller profiler) {
      Map<NightVisionGoggleType, WornGoggleModels.Rig> loaded = new EnumMap<>(NightVisionGoggleType.class);

      for (NightVisionGoggleType type : NightVisionGoggleType.values()) {
         if (type.base() != type) {
            continue;
         }
         String bone = opticBone(type);

         try (
            Reader model = manager.openAsReader(asset(geometryPath(type)));
            Reader motion = manager.openAsReader(asset("rnv_animations/" + animationName(type) + ".animation.json"));
         ) {
            loaded.put(type, bake(type, JsonParser.parseReader(model).getAsJsonObject(), JsonParser.parseReader(motion).getAsJsonObject()));
         } catch (RuntimeException | IOException var17) {
            RealisticNightVision.LOGGER.warn("Could not load worn goggle rig for {}", type.id(), var17);
         }
      }

      return loaded;
   }

   protected void apply(Map<NightVisionGoggleType, WornGoggleModels.Rig> loaded, ResourceManager manager, ProfilerFiller profiler) {
      this.models = Map.copyOf(loaded);
   }

   static String opticBone(NightVisionGoggleType type) {
      return switch (type.base()) {
         case PVS_14_MONOCULAR -> "pvs14";
         case PVS_31_BINOCULARS -> "pvs31";
         case PVS_7_BINOCULAR -> "pvs7";
         case RPNVG_PANNED -> "rpnvg";
         case GPNVG_18, FPANO -> "gpnvg18";
         case NVG_BRIDGE -> "bridge";
         case ENVG_B -> "envg-mount";
      };
   }

   /** Name of the goggles' animation file and clips (animations/<name>.animation.json, animation.<name>.*). */
   static String animationName(NightVisionGoggleType type) {
      return switch (type.base()) {
         case FPANO -> "fpano";
         // The bridge and the ENVG-B flip like a PVS-14 (their mount bone has the same pivot).
         case NVG_BRIDGE, ENVG_B -> "pvs14";
         default -> opticBone(type);
      };
   }

   /** The bone whose pivot the goggles flip about, if not the optic bone's (ENVG-B: its "mount" group). */
   @javax.annotation.Nullable
   static String hingeBone(NightVisionGoggleType type) {
      return type.base() == NightVisionGoggleType.ENVG_B ? "mount" : null;
   }

   /** The bone the flip animation moves, as named in the animation file. */
   static String animationBone(NightVisionGoggleType type) {
      return type.base() == NightVisionGoggleType.NVG_BRIDGE || type.base() == NightVisionGoggleType.ENVG_B ? "pvs14" : opticBone(type);
   }

   static String geometryPath(NightVisionGoggleType type) {
      NightVisionGoggleType base = type.base();
      return "rnv_geo/" + (base == NightVisionGoggleType.RPNVG_PANNED ? "rpnvg_worn" : base.id()) + ".geo.json";
   }

   static WornGoggleModels.Rig bake(NightVisionGoggleType type, JsonObject model, JsonObject animation) {
      String format = model.get("format_version").getAsString();
      if (!"1.12.0".equals(format) && !"1.21.0".equals(format)) {
         throw new IllegalArgumentException("Unsupported goggle geometry format");
      } else {
         String opticName = opticBone(type);
         JsonObject geometry = model.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
         JsonObject description = geometry.getAsJsonObject("description");
         float width = description.get("texture_width").getAsFloat();
         float height = description.get("texture_height").getAsFloat();
         Map<String, JsonObject> bones = new HashMap<>();

         for (JsonElement element : geometry.getAsJsonArray("bones")) {
            JsonObject bone = element.getAsJsonObject();
            bones.put(bone.get("name").getAsString(), bone);
         }

         JsonObject head = bones.get("head");
         JsonObject optic = bones.get(opticName);
         if (head != null && optic != null && "head".equals(optic.get("parent").getAsString())) {
            Vector3f headOrigin = vector(head.getAsJsonArray("pivot"));
            // The flip turns about the optic bone's pivot, or another bone's where that is the real hinge.
            JsonObject hingeBone = hingeBone(type) != null && bones.containsKey(hingeBone(type)) ? bones.get(hingeBone(type)) : optic;
            Vector3f hinge = headSpace(vector(hingeBone.getAsJsonArray("pivot")), headOrigin);
            List<WornGoggleModels.Face> mount = new ArrayList<>();
            List<WornGoggleModels.Face> optics = new ArrayList<>();
            bakeCubes(head, new Matrix4f(), headOrigin, width, height, mount);
            // Other parts fixed to the head (e.g. the FPANO's helmet mount) belong to the mount too.
            for (Map.Entry<String, JsonObject> entry : bones.entrySet()) {
               JsonObject bone = entry.getValue();
               if (!entry.getKey().equals(opticName) && bone.has("parent") && "head".equals(bone.get("parent").getAsString())) {
                  bakeOptics(entry.getKey(), bones, new Matrix4f(), headOrigin, width, height, mount);
               }
            }
            // Articulated parts (PVS-31 pods with their arms): baked apart, each turning on its own hinge.
            java.util.List<WornGoggleModels.PartSpec> specs = articulatedParts(type);
            java.util.Set<String> partBones = new java.util.HashSet<>();
            // Arm cubes of each bone they are taken out of (the optic bone, or e.g. the bridge's frame).
            Map<String, java.util.Set<Integer>> armCubes = new HashMap<>();
            for (WornGoggleModels.PartSpec spec : specs) {
               if (spec.bone() != null) {
                  partBones.add(spec.bone());
               }
               java.util.Set<Integer> cubes = armCubes.computeIfAbsent(spec.armBone() != null ? spec.armBone() : opticName, name -> new java.util.HashSet<>());
               for (int cube : spec.armCubes()) {
                  cubes.add(cube);
               }
            }
            Map<String, JsonObject> opticBones = new HashMap<>(bones);
            armCubes.forEach((name, cubes) -> {
               if (bones.containsKey(name)) {
                  opticBones.put(name, withCubes(bones.get(name), cubes, false));
               }
            });
            bakeOptics(opticName, opticBones, new Matrix4f(), headOrigin, width, height, optics, partBones);
            List<WornGoggleModels.Part> parts = new ArrayList<>();
            Matrix4f opticTransform = rotated(new Matrix4f(), optic, headOrigin);
            for (WornGoggleModels.PartSpec spec : specs) {
               String armBoneName = spec.armBone() != null ? spec.armBone() : opticName;
               if (spec.bone() != null && !bones.containsKey(spec.bone()) || !bones.containsKey(armBoneName)) {
                  continue;
               }
               List<WornGoggleModels.Face> partFaces = new ArrayList<>();
               if (spec.bone() != null) {
                  bakeOptics(spec.bone(), bones, opticTransform, headOrigin, width, height, partFaces);
               }
               java.util.Set<Integer> arm = new java.util.HashSet<>();
               for (int cube : spec.armCubes()) {
                  arm.add(cube);
               }
               JsonObject armBone = bones.get(armBoneName);
               Matrix4f armTransform = armBoneName.equals(opticName) ? opticTransform : rotated(chainTransform(bones, armBone, headOrigin), armBone, headOrigin);
               bakeCubes(withCubes(armBone, arm, true), armTransform, headOrigin, width, height, partFaces);
               if (!partFaces.isEmpty()) {
                  parts.add(new WornGoggleModels.Part(List.copyOf(partFaces), headSpace(new Vector3f(spec.hinge()), headOrigin), spec.sign()));
               }
            }
            if (!mount.isEmpty() && !optics.isEmpty()) {
               String texture = type.base() == NightVisionGoggleType.RPNVG_PANNED ? type.base().id() : type.texturePath();
               return new WornGoggleModels.Rig(
                  asset("textures/item/" + texture + ".png"), hinge, List.copyOf(mount), List.copyOf(optics), List.copyOf(parts),
                  GoggleFlipMotion.read(animation, animationName(type), animationBone(type))
               );
            } else {
               throw new IllegalArgumentException("Empty head mount or optics");
            }
         } else {
            throw new IllegalArgumentException("Missing head mount or optic bone " + opticName);
         }
      }
   }

   /**
    * Every cube of a model's bones below "head" (with their rotations), in head space: for attachments such as the
    * clip-on imager, which have no hinge or animation of their own.
    */
   static WornGoggleModels.Attachment bakeAttachment(JsonObject model) {
      JsonObject geometry = model.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
      JsonObject description = geometry.getAsJsonObject("description");
      float width = description.get("texture_width").getAsFloat();
      float height = description.get("texture_height").getAsFloat();
      Map<String, JsonObject> bones = new HashMap<>();
      for (JsonElement element : geometry.getAsJsonArray("bones")) {
         JsonObject bone = element.getAsJsonObject();
         bones.put(bone.get("name").getAsString(), bone);
      }
      JsonObject head = bones.get("head");
      Vector3f headOrigin = head != null ? vector(head.getAsJsonArray("pivot")) : new Vector3f(0.0F, 24.0F, 0.0F);
      List<WornGoggleModels.Face> faces = new ArrayList<>();
      Vector3f pivot = null;
      for (Map.Entry<String, JsonObject> entry : bones.entrySet()) {
         JsonObject bone = entry.getValue();
         if (bone.has("parent") && "head".equals(bone.get("parent").getAsString())) {
            bakeOptics(entry.getKey(), bones, new Matrix4f(), headOrigin, width, height, faces);
            if (pivot == null && bone.has("pivot")) {
               pivot = headSpace(vector(bone.getAsJsonArray("pivot")), headOrigin);
            }
         }
      }
      return new WornGoggleModels.Attachment(faces, pivot);
   }

   /** An attachment's faces and its group's pivot (head space; null if it has none), where it is attached. */
   record Attachment(List<WornGoggleModels.Face> faces, @javax.annotation.Nullable Vector3f pivot) {
   }
   /**
    * A part that moves on its own: a bone (the pod; null: none), cubes of {@code armBone} that belong to it (its arm;
    * null: the optic bone) and its hinge (model pixels: between the hinge brackets on the bridge; it turns about the
    * forward axis there).
    */
   record PartSpec(@javax.annotation.Nullable String bone, int[] armCubes, Vector3f hinge, float sign, @javax.annotation.Nullable String armBone) {
      PartSpec(String bone, int[] armCubes, Vector3f hinge, float sign) {
         this(bone, armCubes, hinge, sign, null);
      }
   }

   /** Articulated parts (PVS-31 pods with their arms, the bridge's arms), left (wearer's left, +x) first. */
   static java.util.List<WornGoggleModels.PartSpec> articulatedParts(NightVisionGoggleType type) {
      return switch (type.base()) {
         case PVS_31_BINOCULARS -> java.util.List.of(
            new WornGoggleModels.PartSpec("bone2", new int[]{14, 15, 16}, new Vector3f(1.68F, 28.9F, -7.6F), -1.0F),
            new WornGoggleModels.PartSpec("bone3", new int[]{17, 18, 21}, new Vector3f(-1.68F, 28.9F, -7.6F), 1.0F)
         );
         // The bridge's two arms: the frame cubes hanging below each hinge knuckle. The knuckle itself (its axle rod
         // running front to back, the pins at its ends and its bracket) stays with the bridge; the arm turns about the
         // axle rod. The mounted devices are drawn with their arm (see BridgeModels).
         case NVG_BRIDGE -> java.util.List.of(
            // 10 / 109: a small tip at each arm's outer end (listed at the middle, its rotation swings it out there).
            // Each arm turns about the long rod that connects it to the bridge (frame cubes 14 / 105, running front to
            // back): through their pivots (+-2.4125, 28.75 in Blockbench, the frame bone turned 180 degrees).
            new WornGoggleModels.PartSpec(null, with(with(with(with(range(88, 104), 105), 85), 86), 109), new Vector3f(2.4121F, 28.75F, -7.31F), -1.0F, "frame"),
            new WornGoggleModels.PartSpec(null, with(with(with(with(range(15, 31), 14), 33), 34), 10), new Vector3f(-2.4129F, 28.75F, -7.31F), 1.0F, "frame")
         );
         // ENVG-B: each pod turns on its hinge rod at the outer end of the bridge (the pod bones' own pivots); the
         // bridge's arms stay.
         case ENVG_B -> java.util.List.of(
            new WornGoggleModels.PartSpec("envg-left", new int[0], new Vector3f(2.525F, 28.7F, -7.86582F), -1.0F),
            new WornGoggleModels.PartSpec("envg-right", new int[0], new Vector3f(-2.525F, 28.7F, -7.86538F), 1.0F)
         );
         default -> java.util.List.of();
      };
   }

   /** {@code values} plus one more (the arm's long rod on its turning line, and the pins at the rod's outer ends). */
   private static int[] with(int[] values, int extra) {
      int[] all = java.util.Arrays.copyOf(values, values.length + 1);
      all[values.length] = extra;
      return all;
   }

   private static int[] range(int first, int last) {
      int[] values = new int[last - first + 1];
      for (int i = 0; i < values.length; i++) {
         values[i] = first + i;
      }
      return values;
   }

   /**
    * The transform of a bone's parents (from the head down, not the bone's own rotation), so a bone deep in the model
    * can be baked on its own.
    */
   static Matrix4f chainTransform(Map<String, JsonObject> bones, JsonObject bone, Vector3f headOrigin) {
      java.util.Deque<JsonObject> parents = new java.util.ArrayDeque<>();
      JsonObject current = bone;
      while (current.has("parent")) {
         JsonObject parent = bones.get(current.get("parent").getAsString());
         if (parent == null || "head".equals(parent.get("name").getAsString())) {
            break;
         }
         parents.push(parent);
         current = parent;
      }
      Matrix4f transform = new Matrix4f();
      for (JsonObject parent : parents) {
         transform = rotated(transform, parent, headOrigin);
      }
      return transform;
   }

   /**
    * One bone of a model (with its children), in head space, placed as in that model (its parents' rotations
    * included). {@code textureWidth}/{@code Height}: the texture its UVs are for (0: the model's own).
    */
   static List<WornGoggleModels.Face> bakeBone(JsonObject model, String boneName, float textureWidth, float textureHeight) {
      JsonObject geometry = model.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
      JsonObject description = geometry.getAsJsonObject("description");
      float width = textureWidth > 0.0F ? textureWidth : description.get("texture_width").getAsFloat();
      float height = textureHeight > 0.0F ? textureHeight : description.get("texture_height").getAsFloat();
      Map<String, JsonObject> bones = new HashMap<>();
      for (JsonElement element : geometry.getAsJsonArray("bones")) {
         JsonObject bone = element.getAsJsonObject();
         bones.put(bone.get("name").getAsString(), bone);
      }
      JsonObject head = bones.get("head");
      JsonObject bone = bones.get(boneName);
      List<WornGoggleModels.Face> faces = new ArrayList<>();
      if (bone == null) {
         return faces;
      }
      Vector3f headOrigin = head != null ? vector(head.getAsJsonArray("pivot")) : new Vector3f(0.0F, 24.0F, 0.0F);
      bakeOptics(boneName, bones, chainTransform(bones, bone, headOrigin), headOrigin, width, height, faces);
      return faces;
   }

   /** A copy of a bone with only (keep = true) or without (keep = false) the given cubes. */
   private static JsonObject withCubes(JsonObject bone, java.util.Set<Integer> cubes, boolean keep) {
      JsonObject copy = bone.deepCopy();
      JsonArray all = bone.getAsJsonArray("cubes");
      JsonArray kept = new JsonArray();
      if (all != null) {
         for (int i = 0; i < all.size(); i++) {
            if (cubes.contains(i) == keep) {
               kept.add(all.get(i).deepCopy());
            }
         }
      }
      copy.add("cubes", kept);
      return copy;
   }

   private static void bakeOptics(
      String name, Map<String, JsonObject> bones, Matrix4f parent, Vector3f headOrigin, float width, float height, List<WornGoggleModels.Face> faces
   ) {
      bakeOptics(name, bones, parent, headOrigin, width, height, faces, java.util.Set.of());
   }

   /** A bone and its children; bones in {@code skip} (and theirs) are left out. */
   private static void bakeOptics(
      String name, Map<String, JsonObject> bones, Matrix4f parent, Vector3f headOrigin, float width, float height, List<WornGoggleModels.Face> faces,
      java.util.Set<String> skip
   ) {
      JsonObject bone = bones.get(name);
      Matrix4f transform = rotated(parent, bone, headOrigin);
      bakeCubes(bone, transform, headOrigin, width, height, faces);
      bones.forEach((childName, child) -> {
         if (!skip.contains(childName) && child.has("parent") && name.equals(child.get("parent").getAsString())) {
            bakeOptics(childName, bones, transform, headOrigin, width, height, faces, skip);
         }
      });
   }

   /**
    * An articulated part (a pod with its arm) and its hinge: an axis pointing forward through the top of the part's
    * inner edge, where its arm meets the bridge. {@code sign}: which way is "folding up" (the two sides mirror).
    */
   record Part(List<WornGoggleModels.Face> faces, Vector3f axis, float sign) {
      static WornGoggleModels.Part of(List<WornGoggleModels.Face> faces) {
         Vector3f min = new Vector3f(Float.MAX_VALUE);
         Vector3f max = new Vector3f(-Float.MAX_VALUE);
         for (WornGoggleModels.Face face : faces) {
            for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
               min.min(v);
               max.max(v);
            }
         }
         boolean left = min.x + max.x > 0.0F;
         // Head space: +x is the wearer's left, +y is down.
         Vector3f axis = new Vector3f(left ? min.x : max.x, min.y, (min.z + max.z) * 0.5F);
         return new WornGoggleModels.Part(List.copyOf(faces), axis, left ? -1.0F : 1.0F);
      }

      void articulate(PoseStack poses, float degrees) {
         poses.translate(this.axis.x, this.axis.y, this.axis.z);
         poses.mulPose(Axis.ZP.rotationDegrees(this.sign * degrees));
         poses.translate(-this.axis.x, -this.axis.y, -this.axis.z);
      }
   }

   /** In UV units of the model. */
   private static final float UV_INSET = 0.03F;

   private static void bakeCubes(JsonObject bone, Matrix4f parent, Vector3f headOrigin, float width, float height, List<WornGoggleModels.Face> faces) {
      JsonArray cubes = bone.getAsJsonArray("cubes");
      if (cubes != null) {
         for (JsonElement element : cubes) {
            JsonObject cube = element.getAsJsonObject();
            Matrix4f transform = rotated(parent, cube, headOrigin);
            Vector3f min = vector(cube.getAsJsonArray("origin"));
            Vector3f max = new Vector3f(min).add(vector(cube.getAsJsonArray("size")));
            Vector3f[] corners = new Vector3f[8];

            for (int i = 0; i < corners.length; i++) {
               Vector3f point = new Vector3f((i & 4) == 0 ? min.x : max.x, (i & 2) == 0 ? min.y : max.y, (i & 1) == 0 ? min.z : max.z);
               corners[i] = transform.transformPosition(headSpace(point, headOrigin));
            }

            cube.getAsJsonObject("uv").entrySet().forEach(entry -> {
               int[] order = FACE_CORNERS.get(entry.getKey());
               JsonObject face = ((JsonElement)entry.getValue()).getAsJsonObject();
               JsonArray origin = face.getAsJsonArray("uv");
               JsonArray size = face.getAsJsonArray("uv_size");
               float u0 = origin.get(0).getAsFloat() / width;
               float v0 = origin.get(1).getAsFloat() / height;
               float u1 = u0 + size.get(0).getAsFloat() / width;
               float v1 = v0 + size.get(1).getAsFloat() / height;
               // Slightly inside the face's part of the texture: its neighbours (often see-through gaps) must not show at edges.
               float insetU = Math.copySign(Math.min(UV_INSET, Math.abs(u1 - u0) * width * 0.2F) / width, u1 - u0);
               float insetV = Math.copySign(Math.min(UV_INSET, Math.abs(v1 - v0) * height * 0.2F) / height, v1 - v0);
               u0 += insetU;
               u1 -= insetU;
               v0 += insetV;
               v1 -= insetV;
               // Rotated face UVs (Blockbench "uv_rotation", in 90 degree steps): turn which corner gets which UV.
               int turns = face.has("uv_rotation") ? Math.floorMod(Math.round(face.get("uv_rotation").getAsFloat() / 90.0F), 4) : 0;
               Vector3f a = corners[order[turns % 4]];
               Vector3f b = corners[order[(1 + turns) % 4]];
               Vector3f c = corners[order[(2 + turns) % 4]];
               Vector3f d = corners[order[(3 + turns) % 4]];
               Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a));
               if (normal.lengthSquared() > 0.0F) {
                  faces.add(new WornGoggleModels.Face(a, b, c, d, u0, v0, u1, v1, normal.normalize()));
               }
            });
         }
      }
   }

   private static Matrix4f rotated(Matrix4f parent, JsonObject object, Vector3f headOrigin) {
      if (!object.has("rotation")) {
         return parent;
      } else {
         Vector3f pivot = headSpace(vector(object.getAsJsonArray("pivot")), headOrigin);
         Vector3f angles = vector(object.getAsJsonArray("rotation")).mul((float) (Math.PI / 180.0));
         return new Matrix4f(parent).translate(pivot).rotateZYX(angles.z, angles.y, angles.x).translate(pivot.negate());
      }
   }

   private static Vector3f headSpace(Vector3f point, Vector3f headOrigin) {
      return point.sub(headOrigin).mul(0.0625F, -0.0625F, 0.0625F);
   }

   private static Vector3f vector(JsonArray values) {
      return new Vector3f(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat());
   }

   private static ResourceLocation asset(String path) {
      return new ResourceLocation("realisticnightvision", path);
   }

   record Face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float v0, float u1, float v1, Vector3f normal) {
      void render(Pose pose, VertexConsumer vertices, int light) {
         this.vertex(this.a, this.u1, this.v0, pose, vertices, light);
         this.vertex(this.b, this.u0, this.v0, pose, vertices, light);
         this.vertex(this.c, this.u0, this.v1, pose, vertices, light);
         this.vertex(this.d, this.u1, this.v1, pose, vertices, light);
      }

      private void vertex(Vector3f point, float u, float v, Pose pose, VertexConsumer vertices, int light) {
         vertices.vertex(pose.pose(), point.x, point.y, point.z)
            .color(-1)
            .uv(u, v)
            .overlayCoords(OverlayTexture.NO_OVERLAY)
            .uv2(light)
            .normal(pose.normal(), this.normal.x, this.normal.y, this.normal.z)
            .endVertex();
      }
   }

   /** The articulation of the goggles being drawn right now (as shown, after the flip), for attachments; render thread. */
   @javax.annotation.Nullable
   static float[] renderingArticulation;

   record Rig(
      ResourceLocation texture, Vector3f hinge, List<WornGoggleModels.Face> mount, List<WornGoggleModels.Face> optics,
      List<WornGoggleModels.Part> parts, GoggleFlipMotion motion
   ) {
      void render(PoseStack poses, MultiBufferSource buffers, int light, float deployed) {
         this.render(poses, buffers, light, deployed, null);
      }

      void render(PoseStack poses, MultiBufferSource buffers, int light, float deployed, @javax.annotation.Nullable java.util.function.Consumer<PoseStack> onOptics) {
         this.render(poses, buffers, light, deployed, onOptics, null);
      }

      /** All optics faces, the articulated parts included (unmoved): for finding the lenses. */
      List<WornGoggleModels.Face> allOptics() {
         if (this.parts.isEmpty()) {
            return this.optics;
         }
         List<WornGoggleModels.Face> all = new ArrayList<>(this.optics);
         for (WornGoggleModels.Part part : this.parts) {
            all.addAll(part.faces());
         }
         return all;
      }

      /** Which articulated part a pod's lens belongs to (-1: the fixed optics). */
      int lensPart(int slot, int count) {
         WornGoggleModels.Face lens = this.podFront(slot, count);
         for (int i = 0; i < this.parts.size(); i++) {
            for (WornGoggleModels.Face face : this.parts.get(i).faces()) {
               if (face == lens) {
                  return i;
               }
            }
         }
         return -1;
      }

      /** Moves an articulated part as set ({@code articulation}: left, right pod in degrees). */
      void articulate(PoseStack poses, int part, @javax.annotation.Nullable float[] articulation) {
         if (articulation != null && part >= 0 && part < this.parts.size() && part < articulation.length) {
            this.parts.get(part).articulate(poses, articulation[part]);
         }
      }

      /** {@code onOptics} draws extras that move with the optics (e.g. a clip-on), in the optics' transform. */
      /** {@code articulation}: the off pose (left pod, right pod in degrees folded up, mount 1 = stays down); null = none. */
      void render(
         PoseStack poses, MultiBufferSource buffers, int light, float deployed, @javax.annotation.Nullable java.util.function.Consumer<PoseStack> onOptics,
         @javax.annotation.Nullable float[] articulation
      ) {
         VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutout(this.texture));
         renderFaces(this.mount, poses.last(), vertices, light);
         poses.pushPose();
         poses.translate(this.hinge.x, this.hinge.y, this.hinge.z);
         // Articulation is the goggles' "off" pose: pods folded up by the set amounts (as the goggles switch off), and
         // the mount either flipping them up as usual or leaving them down (then nothing else moves).
         boolean mountDown = articulation != null && articulation.length > 2 && articulation[2] > 0.5F;
         boolean pods = articulation != null && articulation.length > 1 && (Math.abs(articulation[0]) > 0.5F || Math.abs(articulation[1]) > 0.5F);
         float offAmount = 1.0F - net.minecraft.util.Mth.clamp(deployed, 0.0F, 1.0F);
         articulation = pods ? new float[]{articulation[0] * offAmount, articulation[1] * offAmount} : null;
         if (mountDown) {
            deployed = 1.0F;
         }
         renderingArticulation = articulation;
         poses.mulPose(Axis.XP.rotationDegrees(this.motion.angle(deployed)));
         float scale = this.motion.scale(deployed);
         poses.scale(scale, scale, scale);
         poses.translate(-this.hinge.x, -this.hinge.y, -this.hinge.z);
         renderFaces(this.optics, poses.last(), vertices, light);
         for (int i = 0; i < this.parts.size(); i++) {
            poses.pushPose();
            this.articulate(poses, i, articulation);
            renderFaces(this.parts.get(i).faces(), poses.last(), vertices, light);
            poses.popPose();
         }
         if (onOptics != null) {
            onOptics.accept(poses);
         }
         poses.popPose();
      }

      /** Centre of the whole model's bounds (head space), for previews. */
      Vector3f center() {
         Vector3f min = new Vector3f(Float.MAX_VALUE);
         Vector3f max = new Vector3f(-Float.MAX_VALUE);
         for (List<WornGoggleModels.Face> faces : List.of(this.mount, this.allOptics())) {
            for (WornGoggleModels.Face face : faces) {
               for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
                  min.min(v);
                  max.max(v);
               }
            }
         }
         return min.x > max.x ? new Vector3f(this.hinge) : min.add(max).mul(0.5F);
      }

      /**
       * Front of the optic pod a clip-on slot belongs to (head space): the optics' front split into {@code count} pods,
       * slot 0 on the wearer's left (+x) to the last on the right.
       */
      Vector3f opticsFront(int slot, int count) {
         // The centre of the pod's own front face (pods aren't evenly spaced, e.g. the angled outer pano pods).
         WornGoggleModels.Face pod = this.podFront(slot, count);
         if (pod != null) {
            return new Vector3f(pod.a()).add(pod.b()).add(pod.c()).add(pod.d()).mul(0.25F);
         }
         float minX = Float.MAX_VALUE;
         float maxX = -Float.MAX_VALUE;
         for (WornGoggleModels.Face face : this.allOptics()) {
            for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
               minX = Math.min(minX, v.x);
               maxX = Math.max(maxX, v.x);
            }
         }
         Vector3f front = this.opticsFront();
         if (minX > maxX) {
            return front;
         }
         front.x = maxX - (slot + 0.5F) / count * (maxX - minX);
         return front;
      }

      /**
       * Which way an optic pod points, turned left/right about the vertical axis (degrees, head space, as Axis.YP): from
       * the normal of the pod's largest forward-facing face. A clip-on on that pod points the same way by default.
       */
      float podYaw(int slot, int count) {
         WornGoggleModels.Face face = this.podFront(slot, count);
         if (face == null) {
            return 0.0F;
         }
         // Axis.YP by φ turns forward (0, 0, -1) into (-sin φ, 0, -cos φ); match the face's normal.
         Vector3f n = face.normal();
         return (float)Math.toDegrees(Math.atan2(-n.x, -n.z));
      }

      /** The largest forward-facing face of an optic pod (slot 0 on the wearer's left, +x), or null. */
      @javax.annotation.Nullable
      private WornGoggleModels.Face podFront(int slot, int count) {
         float minX = Float.MAX_VALUE;
         float maxX = -Float.MAX_VALUE;
         for (WornGoggleModels.Face face : this.allOptics()) {
            for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
               minX = Math.min(minX, v.x);
               maxX = Math.max(maxX, v.x);
            }
         }
         if (minX > maxX) {
            return null;
         }
         float width = (maxX - minX) / Math.max(count, 1);
         float podMax = maxX - slot * width;
         float podMin = podMax - width;
         // The pod's lens: of its forward-facing faces, those at its very front, and of these the largest.
         float frontZ = Float.MAX_VALUE;
         for (WornGoggleModels.Face face : this.allOptics()) {
            float centreX = (face.a().x + face.b().x + face.c().x + face.d().x) * 0.25F;
            if (face.normal().z <= -0.6F && centreX >= podMin && centreX <= podMax) {
               frontZ = Math.min(frontZ, (face.a().z + face.b().z + face.c().z + face.d().z) * 0.25F);
            }
         }
         WornGoggleModels.Face best = null;
         float bestArea = 0.0F;
         for (WornGoggleModels.Face face : this.allOptics()) {
            if (face.normal().z > -0.6F) {
               continue; // not facing forward
            }
            float centreX = (face.a().x + face.b().x + face.c().x + face.d().x) * 0.25F;
            float centreZ = (face.a().z + face.b().z + face.c().z + face.d().z) * 0.25F;
            if (centreX < podMin || centreX > podMax || centreZ > frontZ + LENS_DEPTH) {
               continue;
            }
            float area = new Vector3f(face.b()).sub(face.a()).cross(new Vector3f(face.d()).sub(face.a())).length();
            if (area > bestArea) {
               bestArea = area;
               best = face;
            }
         }
         return best;
      }

      /** Faces this close behind a pod's front-most face still count as its lens (head space, blocks: 0.4 pixels). */
      private static final float LENS_DEPTH = 0.025F;

      /** How far an optic pod is rolled about the forward axis (degrees, head space). Unused for now. */
      float podRoll(int slot, int count) {
         float minX = Float.MAX_VALUE;
         float maxX = -Float.MAX_VALUE;
         for (WornGoggleModels.Face face : this.allOptics()) {
            for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
               minX = Math.min(minX, v.x);
               maxX = Math.max(maxX, v.x);
            }
         }
         if (minX > maxX) {
            return 0.0F;
         }
         // The pod's share of the optics, slot 0 on the wearer's left (+x).
         float width = (maxX - minX) / Math.max(count, 1);
         float podMax = maxX - slot * width;
         float podMin = podMax - width;
         WornGoggleModels.Face best = null;
         float bestArea = 0.0F;
         for (WornGoggleModels.Face face : this.allOptics()) {
            if (face.normal().z > -0.6F) {
               continue; // not facing forward
            }
            float centreX = (face.a().x + face.b().x + face.c().x + face.d().x) * 0.25F;
            if (centreX < podMin || centreX > podMax) {
               continue;
            }
            float area = new Vector3f(face.b()).sub(face.a()).cross(new Vector3f(face.d()).sub(face.a())).length();
            if (area > bestArea) {
               bestArea = area;
               best = face;
            }
         }
         if (best == null) {
            return 0.0F;
         }
         // Of the face's two edges, the more horizontal one; its angle in the x/y plane, folded into -90..90.
         Vector3f edgeA = new Vector3f(best.b()).sub(best.a());
         Vector3f edgeB = new Vector3f(best.d()).sub(best.a());
         Vector3f edge = Math.abs(edgeA.x) >= Math.abs(edgeB.x) ? edgeA : edgeB;
         float angle = (float)Math.toDegrees(Math.atan2(edge.y, edge.x));
         if (angle > 90.0F) {
            angle -= 180.0F;
         } else if (angle < -90.0F) {
            angle += 180.0F;
         }
         return angle;
      }

      /** Centre of the optics' front face (head space): where a clip-on sits. */
      Vector3f opticsFront() {
         float minZ = Float.MAX_VALUE;
         float sumX = 0.0F;
         float sumY = 0.0F;
         int count = 0;
         for (WornGoggleModels.Face face : this.allOptics()) {
            for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
               minZ = Math.min(minZ, v.z);
               sumX += v.x;
               sumY += v.y;
               count++;
            }
         }
         return count == 0 ? new Vector3f(this.hinge) : new Vector3f(sumX / count, sumY / count, minZ);
      }

      private static void renderFaces(List<WornGoggleModels.Face> faces, Pose pose, VertexConsumer vertices, int light) {
         for (int i = 0; i < faces.size(); i++) {
            faces.get(i).render(pose, vertices, light);
         }
      }
   }
}
