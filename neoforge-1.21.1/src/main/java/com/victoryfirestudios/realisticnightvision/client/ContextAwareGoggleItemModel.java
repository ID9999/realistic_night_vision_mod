package com.victoryfirestudios.realisticnightvision.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

/**
 * Goggle item model: the 3D model as the inventory icon, the runtime model elsewhere, and in the hands the 3D goggle model
 * (drawn by GoggleItemRenderer, through the item's custom renderer).
 */
public final class ContextAwareGoggleItemModel implements BakedModel {
   private final BakedModel guiModel;
   private final BakedModel runtimeModel;
   private final BakedModel heldModel;

   public ContextAwareGoggleItemModel(BakedModel guiModel, BakedModel runtimeModel) {
      this.guiModel = guiModel;
      this.runtimeModel = runtimeModel;
      this.heldModel = new BakedModelWrapper<>(runtimeModel) {
         @Override
         public boolean isCustomRenderer() {
            return true;
         }
      };
   }

   public BakedModel applyTransform(ItemDisplayContext transformType, PoseStack poseStack, boolean applyLeftHandTransform) {
      if (transformType == ItemDisplayContext.GUI) {
         return this.heldModel; // placed by GoggleItemRenderer
      }
      this.runtimeModel.applyTransform(transformType, poseStack, applyLeftHandTransform);
      return GoggleItemRenderer.usesModel(transformType) ? this.heldModel : this.runtimeModel;
   }

   public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction direction, RandomSource random) {
      return this.guiModel.getQuads(state, direction, random);
   }

   public boolean useAmbientOcclusion() {
      return this.guiModel.useAmbientOcclusion();
   }

   public boolean isGui3d() {
      return this.guiModel.isGui3d();
   }

   public boolean usesBlockLight() {
      return false; // lit flat, from the front: block lighting makes the dark housings unreadable
   }

   public boolean isCustomRenderer() {
      return false;
   }

   public TextureAtlasSprite getParticleIcon() {
      return this.guiModel.getParticleIcon();
   }

   public ItemTransforms getTransforms() {
      return this.guiModel.getTransforms();
   }

   public ItemOverrides getOverrides() {
      return this.guiModel.getOverrides();
   }
}
