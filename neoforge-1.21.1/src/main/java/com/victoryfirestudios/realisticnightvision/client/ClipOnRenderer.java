package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.ClipOn;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

/**
 * Draws a fitted clip-on imager in front of the goggles' optics, at its adjusted place. Drawn directly as a box in the
 * optics' transform (like the goggle model itself), so it stays fixed to the goggles. Placeholder shape and texture.
 */
final class ClipOnRenderer {
   private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("realisticnightvision", "textures/item/pas29b_ecoti.png");
   /** Half size of the box (head space, blocks): 5 x 5 x 7.5 pixels. */
   private static final float HALF_WIDTH = 2.5F / 16.0F;
   private static final float HALF_HEIGHT = 2.5F / 16.0F;
   private static final float HALF_DEPTH = 3.75F / 16.0F;

   private ClipOnRenderer() {
   }

   /** All clip-ons fitted to the goggles, each in front of its optic pod. {@code poses}: the optics' transform. */
   static void renderAll(PoseStack poses, MultiBufferSource buffers, int light, WornGoggleModels.Rig rig, ItemStack goggles) {
      if (com.victoryfirestudios.realisticnightvision.Bridge.isBridge(goggles)) {
         // The bridge's monoculars first (their clip-ons sit on them).
         BridgeModels.renderDevices(poses, buffers, light, rig, goggles, articulation(goggles));
      }
      int slots = ClipOn.slots(goggles);
      for (int slot = 0; slot < slots; slot++) {
         if (ClipOn.hasClipOn(goggles, slot)) {
            render(poses, buffers, light, rig, goggles, slot, slots);
         }
      }
   }

   /** One slot's clip-on, at its adjusted place. */
   static void render(PoseStack poses, MultiBufferSource buffers, int light, WornGoggleModels.Rig rig, ItemStack goggles, int slot, int slots) {
      float[] placement = ClipOn.placement(goggles, slot);
      boolean bridge = com.victoryfirestudios.realisticnightvision.Bridge.isBridge(goggles);
      Vector3f front = bridge ? BridgeModels.lensFront(goggles, slot) : rig.opticsFront(slot, slots);
      if (front == null) {
         return;
      }
      poses.pushPose();
      // On an articulated pod (or a bridge arm): move with it.
      rig.articulate(poses, bridge ? slot : rig.lensPart(slot, slots), articulation(goggles));
      // Head space: -z is forward, -y is up, +x is the wearer's left. Starts at the pod's front centre.
      poses.translate(front.x, front.y, front.z);
      // Fixed place: pointing the way its pod points (e.g. the angled outer pano pods).
      poses.mulPose(Axis.YP.rotationDegrees(bridge ? 0.0F : rig.podYaw(slot, slots)));
      // The mounting plate on the lens stays as it is; only the imager rolls.
      java.util.List<WornGoggleModels.Face> mount = EcotiModel.mountFaces();
      if (!mount.isEmpty()) {
         VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(EcotiModel.TEXTURE));
         PoseStack.Pose pose = poses.last();
         for (int i = 0; i < mount.size(); i++) {
            mount.get(i).render(pose, out, light);
         }
      }
      // The only adjustment: roll about the forward axis.
      poses.mulPose(Axis.ZP.rotationDegrees(placement[4] + defaultRoll(goggles)));
      java.util.List<WornGoggleModels.Face> model = EcotiModel.faces();
      if (!model.isEmpty()) {
         // The ECOTI model: the middle of its back on the middle of the lens, touching it.
         VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(EcotiModel.TEXTURE));
         PoseStack.Pose pose = poses.last();
         for (int i = 0; i < model.size(); i++) {
            model.get(i).render(pose, out, light);
         }
      } else {
         // No model: a placeholder box, its back flush on the pod's front.
         poses.translate(0.0F, 0.0F, -HALF_DEPTH);
         box(poses.last(), buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light);
      }
      poses.popPose();
   }

   /** Default roll of the clip-on (degrees, before the player's own Roll setting): turned 90 degrees on monoculars. */
   private static float defaultRoll(ItemStack goggles) {
      com.victoryfirestudios.realisticnightvision.NightVisionGoggleType type = com.victoryfirestudios.realisticnightvision.NightVisionGoggleType.fromStack(goggles);
      if (type == com.victoryfirestudios.realisticnightvision.NightVisionGoggleType.PVS_14_MONOCULAR) {
         return 90.0F;
      }
      // On the bridge the PVS-14s sit turned by 75 degrees: keep the clip-on in the same place on them.
      return type == com.victoryfirestudios.realisticnightvision.NightVisionGoggleType.NVG_BRIDGE ? 15.0F : 0.0F;
   }

   /** The articulation being drawn (as shown, after the flip), or the goggles' set off pose. */
   private static float[] articulation(ItemStack goggles) {
      return WornGoggleModels.renderingArticulation != null
         ? WornGoggleModels.renderingArticulation : com.victoryfirestudios.realisticnightvision.GoggleArticulation.get(goggles);
   }

   private static void box(PoseStack.Pose pose, VertexConsumer out, int light) {
      float x = HALF_WIDTH;
      float y = HALF_HEIGHT;
      float z = HALF_DEPTH;
      // Front (lens, facing forward -z) and back show the whole texture; the sides a band of it.
      quad(pose, out, light, -x, -y, -z, x, -y, -z, x, y, -z, -x, y, -z, 0.0F, 0.0F, 1.0F, 1.0F, 0, 0, -1);
      quad(pose, out, light, x, -y, z, -x, -y, z, -x, y, z, x, y, z, 0.0F, 0.0F, 1.0F, 1.0F, 0, 0, 1);
      quad(pose, out, light, -x, -y, z, -x, -y, -z, -x, y, -z, -x, y, z, 0.0F, 0.25F, 1.0F, 0.75F, -1, 0, 0);
      quad(pose, out, light, x, -y, -z, x, -y, z, x, y, z, x, y, -z, 0.0F, 0.25F, 1.0F, 0.75F, 1, 0, 0);
      quad(pose, out, light, -x, -y, z, x, -y, z, x, -y, -z, -x, -y, -z, 0.25F, 0.0F, 0.75F, 1.0F, 0, -1, 0);
      quad(pose, out, light, -x, y, -z, x, y, -z, x, y, z, -x, y, z, 0.25F, 0.0F, 0.75F, 1.0F, 0, 1, 0);
   }

   private static void quad(PoseStack.Pose pose, VertexConsumer out, int light,
      float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
      float u0, float v0, float u1, float v1, float nx, float ny, float nz) {
      vertex(pose, out, light, x0, y0, z0, u0, v0, nx, ny, nz);
      vertex(pose, out, light, x1, y1, z1, u1, v0, nx, ny, nz);
      vertex(pose, out, light, x2, y2, z2, u1, v1, nx, ny, nz);
      vertex(pose, out, light, x3, y3, z3, u0, v1, nx, ny, nz);
   }

   private static void vertex(PoseStack.Pose pose, VertexConsumer out, int light, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
      out.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
   }
}
