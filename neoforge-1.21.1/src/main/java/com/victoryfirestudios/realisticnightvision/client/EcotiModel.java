package com.victoryfirestudios.realisticnightvision.client;

import com.google.gson.JsonParser;
import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.joml.Vector3f;

/**
 * The PAS-29B ECOTI clip-on model (geo/ecoti.geo.json, textures/item/ecoti.png), 54 % of its modelled size. Baked so
 * that the ECOTI group's pivot is the origin: placed on the middle of a lens' front, it sits centred on the lens and
 * touches it, and rolls about it. In head space, -z is forward.
 */
public final class EcotiModel extends SimplePreparableReloadListener<EcotiModel.Baked> {
   static final EcotiModel INSTANCE = new EcotiModel();
   static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("realisticnightvision", "textures/item/ecoti.png");
   private static final ResourceLocation GEOMETRY = ResourceLocation.fromNamespaceAndPath("realisticnightvision", "geo/ecoti.geo.json");
   private Baked baked = new Baked(List.of(), List.of());

   private EcotiModel() {
   }

   public static EcotiModel listener() {
      return INSTANCE;
   }

   /** The imager's faces around its attachment point (empty if it could not be loaded); it rolls about the lens. */
   static List<WornGoggleModels.Face> faces() {
      return INSTANCE.baked.body();
   }

   /** The mounting plate on the lens (the group's largest flat cube): stays put while the imager rolls. */
   static List<WornGoggleModels.Face> mountFaces() {
      return INSTANCE.baked.mount();
   }

   record Baked(List<WornGoggleModels.Face> body, List<WornGoggleModels.Face> mount) {
   }

   /** The ECOTI on its own (held, or lying on the ground), centred in the item's space. */
   static void renderStandalone(com.mojang.blaze3d.vertex.PoseStack poses, net.minecraft.client.renderer.MultiBufferSource buffers, int light, float scale) {
      List<WornGoggleModels.Face> faces = new ArrayList<>(faces());
      faces.addAll(mountFaces());
      if (faces.isEmpty()) {
         return;
      }
      Vector3f min = new Vector3f(Float.MAX_VALUE);
      Vector3f max = new Vector3f(-Float.MAX_VALUE);
      for (WornGoggleModels.Face face : faces) {
         for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
            min.min(v);
            max.max(v);
         }
      }
      Vector3f centre = min.add(max).mul(0.5F);
      poses.pushPose();
      // Item space (0..1, y up) to head space (y down, z backward), the model centred in the item's cube.
      poses.translate(0.5F, 0.5F, 0.5F);
      poses.scale(scale, -scale, -scale);
      poses.translate(-centre.x, -centre.y, -centre.z);
      com.mojang.blaze3d.vertex.VertexConsumer out = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(TEXTURE));
      com.mojang.blaze3d.vertex.PoseStack.Pose pose = poses.last();
      for (int i = 0; i < faces.size(); i++) {
         faces.get(i).render(pose, out, light);
      }
      poses.popPose();
   }

   @Override
   protected Baked prepare(ResourceManager manager, ProfilerFiller profiler) {
      try (Reader reader = manager.openAsReader(GEOMETRY)) {
         com.google.gson.JsonObject model = JsonParser.parseReader(reader).getAsJsonObject();
         WornGoggleModels.Attachment whole = WornGoggleModels.bakeAttachment(model);
         Vector3f anchor = anchor(whole.faces(), whole.pivot());
         if (anchor == null) {
            return new Baked(whole.faces(), List.of());
         }
         // Split off the mounting plate: the attachment group's cube with the largest front face.
         com.google.gson.JsonObject withoutMount = model.deepCopy();
         com.google.gson.JsonObject mountOnly = model.deepCopy();
         if (!splitMount(withoutMount, mountOnly)) {
            return new Baked(centred(whole.faces(), anchor), List.of());
         }
         return new Baked(centred(WornGoggleModels.bakeAttachment(withoutMount).faces(), anchor),
            centred(WornGoggleModels.bakeAttachment(mountOnly).faces(), anchor));
      } catch (RuntimeException | IOException exception) {
         RealisticNightVision.LOGGER.warn("Could not load the ECOTI clip-on model", exception);
         return new Baked(List.of(), List.of());
      }
   }

   /**
    * Removes the mounting plate from {@code without} and keeps only it in {@code only} (both copies of the model);
    * false if there is no attachment group with cubes.
    */
   private static boolean splitMount(com.google.gson.JsonObject without, com.google.gson.JsonObject only) {
      com.google.gson.JsonArray bonesWithout = without.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
      com.google.gson.JsonArray bonesOnly = only.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");
      int mountBone = -1;
      int mountCube = -1;
      float largest = 0.0F;
      for (int b = 0; b < bonesWithout.size(); b++) {
         com.google.gson.JsonObject bone = bonesWithout.get(b).getAsJsonObject();
         if (!bone.has("parent") || !"head".equals(bone.get("parent").getAsString()) || !bone.has("cubes")) {
            continue;
         }
         com.google.gson.JsonArray cubes = bone.getAsJsonArray("cubes");
         for (int c = 0; c < cubes.size(); c++) {
            com.google.gson.JsonArray size = cubes.get(c).getAsJsonObject().getAsJsonArray("size");
            float face = size.get(0).getAsFloat() * size.get(1).getAsFloat();
            if (face > largest) {
               largest = face;
               mountBone = b;
               mountCube = c;
            }
         }
      }
      if (mountBone < 0) {
         return false;
      }
      for (int b = 0; b < bonesOnly.size(); b++) {
         com.google.gson.JsonObject bone = bonesOnly.get(b).getAsJsonObject();
         com.google.gson.JsonArray kept = new com.google.gson.JsonArray();
         if (b == mountBone) {
            kept.add(bone.getAsJsonArray("cubes").get(mountCube).deepCopy());
         }
         bone.add("cubes", kept);
      }
      bonesWithout.get(mountBone).getAsJsonObject().getAsJsonArray("cubes").remove(mountCube);
      return true;
   }

   @Override
   protected void apply(Baked loaded, ResourceManager manager, ProfilerFiller profiler) {
      this.baked = new Baked(List.copyOf(loaded.body()), List.copyOf(loaded.mount()));
   }

   /** The model is built larger than the goggles: shrink it to fit (about the attachment point). */
   private static final float SCALE = 0.54F;

   /**
    * Moves the faces so the ECOTI group's pivot (centred on the imager, at the point that touches the lens) is at the
    * origin, and scales the model about it. Without a pivot: the middle of the model's back.
    */
   @javax.annotation.Nullable
   private static Vector3f anchor(List<WornGoggleModels.Face> faces, @javax.annotation.Nullable Vector3f pivot) {
      Vector3f min = new Vector3f(Float.MAX_VALUE);
      Vector3f max = new Vector3f(-Float.MAX_VALUE);
      for (WornGoggleModels.Face face : faces) {
         for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
            min.min(v);
            max.max(v);
         }
      }
      if (min.x > max.x) {
         return null;
      }
      // Left/right: the middle of the model (the group's pivot sits off to one side); up/down and front/back: the pivot.
      return pivot != null
         ? new Vector3f((min.x + max.x) * 0.5F, pivot.y, pivot.z)
         : new Vector3f((min.x + max.x) * 0.5F, (min.y + max.y) * 0.5F, max.z);
   }

   /** Moves the faces so {@code anchor} (of the whole model) is the origin, and scales them about it. */
   private static List<WornGoggleModels.Face> centred(List<WornGoggleModels.Face> faces, Vector3f anchor) {
      List<WornGoggleModels.Face> moved = new ArrayList<>(faces.size());
      for (WornGoggleModels.Face face : faces) {
         moved.add(new WornGoggleModels.Face(
            new Vector3f(face.a()).sub(anchor).mul(SCALE), new Vector3f(face.b()).sub(anchor).mul(SCALE),
            new Vector3f(face.c()).sub(anchor).mul(SCALE), new Vector3f(face.d()).sub(anchor).mul(SCALE),
            face.u0(), face.v0(), face.u1(), face.v1(), face.normal()
         ));
      }
      return moved;
   }
}
