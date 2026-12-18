package com.victoryfirestudios.realisticnightvision.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.victoryfirestudios.realisticnightvision.Bridge;
import com.victoryfirestudios.realisticnightvision.RealisticNightVision;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.Reader;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * The devices on the dual bridge mount, placed as in the reference models: two Skeet IR thermals
 * (geo/bridge_skeet_ir.geo.json) and two PVS-14s (geo/bridge_pvs14.geo.json; without the PVS-14's own helmet mount,
 * which only the plain PVS-14 has). Baked in head space, the bridge's down position; drawn with the bridge's optics and
 * their side's arm.
 */
public final class BridgeModels extends SimplePreparableReloadListener<BridgeModels.Baked> {
   static final BridgeModels INSTANCE = new BridgeModels();
   private static final ResourceLocation SKEET_TEXTURE = asset("textures/item/skeet_ir.png");
   private static final ResourceLocation PVS14_TEXTURE = asset("textures/item/pvs14.png");
   /** Bones of each side (wearer's left, right) in the reference models. */
   private static final String[] SKEET_BONES = {"skeet_ir-left", "skeet_ir-right"};
   private static final String[] PVS14_BONES = {"pvs2", "pvs14"};
   private Baked baked = Baked.EMPTY;

   private BridgeModels() {
   }

   public static BridgeModels listener() {
      return INSTANCE;
   }

   record Baked(List<List<WornGoggleModels.Face>> skeet, List<List<WornGoggleModels.Face>> pvs14, List<Vector3f> pvs14Front,
      List<WornGoggleModels.Face> standalone) {
      static final Baked EMPTY = new Baked(List.of(List.of(), List.of()), List.of(List.of(), List.of()), List.of(new Vector3f(), new Vector3f()), List.of());
   }

   /** The Skeet IR on its own (held, or lying on the ground), centred in the item's space. */
   static void renderStandaloneThermal(PoseStack poses, MultiBufferSource buffers, int light, float scale) {
      List<WornGoggleModels.Face> faces = INSTANCE.baked.standalone();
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
      VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(SKEET_TEXTURE));
      PoseStack.Pose pose = poses.last();
      for (int i = 0; i < faces.size(); i++) {
         faces.get(i).render(pose, out, light);
      }
      poses.popPose();
   }

   @Override
   protected Baked prepare(ResourceManager manager, ProfilerFiller profiler) {
      try (Reader skeet = manager.openAsReader(asset("geo/bridge_skeet_ir.geo.json"));
         Reader pvs = manager.openAsReader(asset("geo/bridge_pvs14.geo.json"));
         Reader single = manager.openAsReader(asset("geo/skeet_ir.geo.json"))) {
         JsonObject skeetModel = JsonParser.parseReader(skeet).getAsJsonObject();
         JsonObject pvsModel = JsonParser.parseReader(pvs).getAsJsonObject();
         List<WornGoggleModels.Face> standalone = WornGoggleModels.bakeBone(JsonParser.parseReader(single).getAsJsonObject(), "skeet_ir-right", 0.0F, 0.0F);
         List<WornGoggleModels.Face> skeetLeft = WornGoggleModels.bakeBone(skeetModel, SKEET_BONES[0], 0.0F, 0.0F);
         List<WornGoggleModels.Face> skeetRight = WornGoggleModels.bakeBone(skeetModel, SKEET_BONES[1], 0.0F, 0.0F);
         // The PVS-14 parts use the PVS-14's own 32 x 32 texture.
         List<WornGoggleModels.Face> pvsLeft = WornGoggleModels.bakeBone(pvsModel, PVS14_BONES[0], 32.0F, 32.0F);
         List<WornGoggleModels.Face> pvsRight = WornGoggleModels.bakeBone(pvsModel, PVS14_BONES[1], 32.0F, 32.0F);
         return new Baked(List.of(skeetLeft, skeetRight), List.of(pvsLeft, pvsRight), List.of(lensFront(pvsLeft), lensFront(pvsRight)), standalone);
      } catch (RuntimeException | IOException exception) {
         RealisticNightVision.LOGGER.warn("Could not load the bridge mount's device models", exception);
         return Baked.EMPTY;
      }
   }

   @Override
   protected void apply(Baked loaded, ResourceManager manager, ProfilerFiller profiler) {
      this.baked = loaded;
   }

   /** Centre of a monocular's lens (its front-most, largest forward-facing face), where a clip-on goes. */
   private static Vector3f lensFront(List<WornGoggleModels.Face> faces) {
      float frontZ = Float.MAX_VALUE;
      for (WornGoggleModels.Face face : faces) {
         if (face.normal().z <= -0.6F) {
            frontZ = Math.min(frontZ, (face.a().z + face.b().z + face.c().z + face.d().z) * 0.25F);
         }
      }
      WornGoggleModels.Face best = null;
      float bestArea = 0.0F;
      for (WornGoggleModels.Face face : faces) {
         float centreZ = (face.a().z + face.b().z + face.c().z + face.d().z) * 0.25F;
         if (face.normal().z > -0.6F || centreZ > frontZ + 0.025F) {
            continue;
         }
         float area = new Vector3f(face.b()).sub(face.a()).cross(new Vector3f(face.d()).sub(face.a())).length();
         if (area > bestArea) {
            bestArea = area;
            best = face;
         }
      }
      return best == null ? new Vector3f() : new Vector3f(best.a()).add(best.b()).add(best.c()).add(best.d()).mul(0.25F);
   }

   /** Where a clip-on sits on a side's night vision monocular (head space), or null if none is mounted there. */
   @Nullable
   static Vector3f lensFront(ItemStack bridge, int side) {
      return Bridge.isNightVision(Bridge.device(bridge, side)) ? new Vector3f(INSTANCE.baked.pvs14Front().get(side)) : null;
   }

   /** The loose Skeet IR's faces (head space). */
   static List<WornGoggleModels.Face> standaloneFaces() {
      return INSTANCE.baked.standalone();
   }

   static RenderType standaloneRenderType() {
      return RenderType.entityCutout(SKEET_TEXTURE);
   }

   /** The faces of the devices mounted on this bridge (unarticulated). */
   static List<List<WornGoggleModels.Face>> deviceFaces(ItemStack bridge) {
      List<List<WornGoggleModels.Face>> all = new java.util.ArrayList<>();
      for (int side = 0; side < Bridge.SIDES; side++) {
         ItemStack device = Bridge.device(bridge, side);
         if (Bridge.isThermal(device)) {
            all.add(INSTANCE.baked.skeet().get(side));
         } else if (Bridge.isNightVision(device)) {
            all.add(INSTANCE.baked.pvs14().get(side));
         }
      }
      return all;
   }

   /** Draws the bridge's devices, each with its side's arm. {@code poses}: the bridge optics' transform. */
   static void renderDevices(PoseStack poses, MultiBufferSource buffers, int light, WornGoggleModels.Rig rig, ItemStack bridge,
      @Nullable float[] articulation) {
      for (int side = 0; side < Bridge.SIDES; side++) {
         ItemStack device = Bridge.device(bridge, side);
         List<WornGoggleModels.Face> faces;
         ResourceLocation texture;
         if (Bridge.isThermal(device)) {
            faces = INSTANCE.baked.skeet().get(side);
            texture = SKEET_TEXTURE;
         } else if (Bridge.isNightVision(device)) {
            faces = INSTANCE.baked.pvs14().get(side);
            texture = PVS14_TEXTURE;
         } else {
            continue;
         }
         poses.pushPose();
         rig.articulate(poses, side, articulation);
         VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(texture));
         PoseStack.Pose pose = poses.last();
         for (int i = 0; i < faces.size(); i++) {
            faces.get(i).render(pose, out, light);
         }
         poses.popPose();
      }
   }

   private static ResourceLocation asset(String path) {
      return ResourceLocation.fromNamespaceAndPath("realisticnightvision", path);
   }
}
