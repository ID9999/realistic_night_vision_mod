package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.ClipOn;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Goggles held in the hand: drawn with the same 3D model that is worn on the head (flipped down, with any fitted
 * clip-on imagers), instead of the flat item sprite. Also draws the inventory icons.
 */
public final class GoggleItemRenderer extends BlockEntityWithoutLevelRenderer {
   /** The worn model is about half a block wide; held, it is shown a little larger. */
   private static final float SCALE = 1.5F;

   /** The icon: seen from the front, a little from above and the side, filling most of its slot. */
   private static final Quaternionf ICON_VIEW = new Quaternionf().rotateX(22.0F * Mth.DEG_TO_RAD).rotateY(-32.0F * Mth.DEG_TO_RAD);
   private static final float ICON_SIZE = 0.96F;

   /** Where the icon's model is in the slot: its middle as seen, and the scale that makes it fit. */
   private record IconFit(Object model, Vector3f centre, float scale) {
      void apply(PoseStack poses) {
         poses.scale(this.scale, this.scale, this.scale);
         poses.translate(-this.centre.x, -this.centre.y, -this.centre.z);
         poses.mulPose(ICON_VIEW);
         poses.scale(1.0F, -1.0F, -1.0F);
      }
   }

   /** Per goggle type (and which devices are on the bridge); made anew when the models are reloaded. */
   private static final Map<Integer, IconFit> ICON_FITS = new HashMap<>();

   private static IconFit iconFit(NightVisionGoggleType type, WornGoggleModels.Rig rig, ItemStack stack) {
      int key = type.ordinal() * 16;
      for (int side = 0; side < com.victoryfirestudios.realisticnightvision.Bridge.SIDES; side++) {
         ItemStack device = com.victoryfirestudios.realisticnightvision.Bridge.device(stack, side);
         key += (com.victoryfirestudios.realisticnightvision.Bridge.isThermal(device) ? 1 : com.victoryfirestudios.realisticnightvision.Bridge.isNightVision(device) ? 2 : 0) << side * 2;
      }
      return iconFit(key, rig, () -> {
         List<List<WornGoggleModels.Face>> parts = new java.util.ArrayList<>(BridgeModels.deviceFaces(stack));
         parts.add(rig.mount());
         parts.add(rig.allOptics());
         return parts;
      });
   }

   /** {@code model}: what was measured (another object once the models are reloaded). */
   private static IconFit iconFit(int key, Object model, java.util.function.Supplier<List<List<WornGoggleModels.Face>>> parts) {
      IconFit fit = ICON_FITS.get(key);
      if (fit != null && fit.model() == model) {
         return fit;
      }
      Vector3f min = new Vector3f(Float.MAX_VALUE);
      Vector3f max = new Vector3f(-Float.MAX_VALUE);
      for (List<WornGoggleModels.Face> faces : parts.get()) {
         measure(faces, min, max);
      }
      float size = Math.max(max.x - min.x, max.y - min.y);
      fit = new IconFit(model, min.add(max).mul(0.5F), size > 1.0E-4F && Float.isFinite(size) ? ICON_SIZE / size : 1.0F);
      ICON_FITS.put(key, fit);
      return fit;
   }

   /** Extends the bounds by the faces as the icon shows them. */
   private static void measure(List<WornGoggleModels.Face> faces, Vector3f min, Vector3f max) {
      for (WornGoggleModels.Face face : faces) {
         for (Vector3f v : new Vector3f[]{face.a(), face.b(), face.c(), face.d()}) {
            Vector3f seen = ICON_VIEW.transform(new Vector3f(v.x, -v.y, -v.z));
            min.min(seen);
            max.max(seen);
         }
      }
   }

   public GoggleItemRenderer() {
      super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
   }

   private static void icon(PoseStack poses, com.mojang.blaze3d.vertex.VertexConsumer out, int light, IconFit fit, List<List<WornGoggleModels.Face>> parts) {
      poses.pushPose();
      poses.translate(0.5F, 0.5F, 0.5F);
      fit.apply(poses);
      for (List<WornGoggleModels.Face> faces : parts) {
         for (WornGoggleModels.Face face : faces) {
            face.render(poses.last(), out, light);
         }
      }
      poses.popPose();
   }

   @Override
   public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
      if (com.victoryfirestudios.realisticnightvision.Bridge.isThermal(stack)) {
         // The Skeet IR on its own.
         if (context == ItemDisplayContext.GUI) {
            List<WornGoggleModels.Face> faces = BridgeModels.standaloneFaces();
            icon(poses, buffers.getBuffer(BridgeModels.standaloneRenderType()), light, iconFit(-1, faces, () -> List.of(faces)), List.of(faces));
            return;
         }
         BridgeModels.renderStandaloneThermal(poses, buffers, light, SCALE);
         return;
      }
      if (ClipOn.isClipOn(stack)) {
         if (context == ItemDisplayContext.GUI) {
            List<List<WornGoggleModels.Face>> parts = List.of(EcotiModel.faces(), EcotiModel.mountFaces());
            icon(poses, buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(EcotiModel.TEXTURE)), light,
               iconFit(-2, EcotiModel.faces(), () -> parts), parts);
            return;
         }
         // The ECOTI on its own (the same model as fitted to goggles, shown a little larger).
         EcotiModel.renderStandalone(poses, buffers, light, SCALE * 2.0F);
         return;
      }
      WornGoggleModels.Rig rig = WornGoggleModels.get(NightVisionGoggleType.fromStack(stack));
      if (rig == null) {
         return;
      }
      poses.pushPose();
      // Item space (0..1, y up) to head space (y down, z backward), the model centred in the item's cube.
      poses.translate(0.5F, 0.5F, 0.5F);
      if (context == ItemDisplayContext.GUI) {
         iconFit(NightVisionGoggleType.fromStack(stack), rig, stack).apply(poses);
      } else {
         Vector3f centre = rig.center();
         poses.scale(SCALE, -SCALE, -SCALE);
         poses.translate(-centre.x, -centre.y, -centre.z);
      }
      rig.render(poses, buffers, light, 1.0F, ClipOn.hasAny(stack) || com.victoryfirestudios.realisticnightvision.Bridge.isBridge(stack) ? p -> ClipOnRenderer.renderAll(p, buffers, light, rig, stack) : null,
         com.victoryfirestudios.realisticnightvision.GoggleArticulation.get(stack));
      poses.popPose();
   }

   /** Whether goggles are drawn as the 3D model in this display context (held in a hand, or lying on the ground). */
   public static boolean usesModel(ItemDisplayContext context) {
      return context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
         || context == ItemDisplayContext.GROUND;
   }
}
