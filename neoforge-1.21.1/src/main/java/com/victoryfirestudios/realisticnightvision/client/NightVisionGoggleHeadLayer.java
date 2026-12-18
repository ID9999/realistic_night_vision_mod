package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlotOwner;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws worn goggles on the head: the animated rig (flips up/down) when the goggle type has one, otherwise the goggle
 * item model. Added to player renderers and to every other humanoid renderer (so NPCs and mobs can wear them too).
 */
public final class NightVisionGoggleHeadLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
   /** Non-player entity types that got this layer; their vanilla head-item rendering of rigged goggles is skipped. */
   private static final Set<EntityType<?>> ATTACHED = Collections.newSetFromMap(new IdentityHashMap<>());

   private final ItemInHandRenderer itemInHandRenderer;

   public NightVisionGoggleHeadLayer(RenderLayerParent<T, M> parent, ItemInHandRenderer itemInHandRenderer) {
      super(parent);
      this.itemInHandRenderer = itemInHandRenderer;
   }

   public static void markAttached(EntityType<?> type) {
      ATTACHED.add(type);
   }

   /** Whether this entity's renderer draws worn goggles itself (players always do). */
   public static boolean drawsGoggles(LivingEntity entity) {
      return entity instanceof Player || ATTACHED.contains(entity.getType());
   }

   @Override
   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      T wearer,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      // The model can change at runtime (e.g. Custom NPCs rendering as another mob): only draw on a model with a head.
      if (!(this.getParentModel() instanceof HeadedModel headed)) {
         return;
      }
      WornGoggleModels.Rig rig = WornGoggleModels.get(GoggleClientPoses.wornType(wearer));
      if (rig != null) {
         ItemStack worn = com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot.wornStack(wearer);
         if (!(wearer instanceof Player) && worn.isEmpty()) {
            return;
         }
         poseStack.pushPose();
         headed.getHead().translateAndRotate(poseStack);
         com.victoryfirestudios.realisticnightvision.GoggleOffset.apply(poseStack, worn);
         // Articulated goggles left down move into their off pose on their own smooth timer; others flip as usual.
         float shown = com.victoryfirestudios.realisticnightvision.GoggleArticulation.mountStaysDown(worn)
            ? 1.0F - GoggleClientPoses.articulationOff(wearer) : GoggleClientPoses.position(wearer, rig);
         rig.render(poseStack, bufferSource, packedLight, shown,
            com.victoryfirestudios.realisticnightvision.ClipOn.hasAny(worn) || com.victoryfirestudios.realisticnightvision.Bridge.isBridge(worn) ? poses -> ClipOnRenderer.renderAll(poses, bufferSource, packedLight, rig, worn) : null,
            com.victoryfirestudios.realisticnightvision.GoggleArticulation.get(worn));
         poseStack.popPose();
      } else {
         ItemStack goggles = goggleStackForRendering(wearer);
         if (!goggles.isEmpty()) {
            poseStack.pushPose();
            headed.getHead().translateAndRotate(poseStack);
            com.victoryfirestudios.realisticnightvision.GoggleOffset.apply(poseStack, goggles);
            CustomHeadLayer.translateToHead(poseStack, false);
            this.itemInHandRenderer.renderItem(wearer, goggles, ItemDisplayContext.HEAD, false, poseStack, bufferSource, packedLight);
            poseStack.popPose();
         }
      }
   }

   /** Goggles worn in a goggle slot (not on the head - the vanilla head layer already draws those), or empty. */
   private static ItemStack goggleStackForRendering(LivingEntity wearer) {
      if (wearer instanceof Player && !(wearer instanceof NightVisionGoggleSlotOwner)) {
         return ItemStack.EMPTY;
      }
      ItemStack goggles = com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot.slotStack(wearer);
      if (NightVisionGoggleType.fromStack(goggles) == null) {
         return ItemStack.EMPTY;
      }
      ItemStack helmet = wearer.getItemBySlot(EquipmentSlot.HEAD);
      return NightVisionGoggleType.fromStack(helmet) != null && ItemStack.isSameItemSameComponents(goggles, helmet) ? ItemStack.EMPTY : goggles;
   }

   /** Whether an articulation (off pose) is set at all. */
   private static boolean hasArticulation(ItemStack goggles) {
      for (float value : com.victoryfirestudios.realisticnightvision.GoggleArticulation.get(goggles)) {
         if (Math.abs(value) > 0.5F) {
            return true;
         }
      }
      return false;
   }
}
