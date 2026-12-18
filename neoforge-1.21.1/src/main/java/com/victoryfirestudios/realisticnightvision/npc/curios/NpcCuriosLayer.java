package com.victoryfirestudios.realisticnightvision.npc.curios;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Draws an entity's curios with their registered Curios renderers. Same behaviour as Curios' own player layer
 * (cosmetic slot wins, render toggle respected); Curios just never adds that layer to non-player renderers.
 */
public class NpcCuriosLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private final RenderLayerParent<T, M> parent;

    public NpcCuriosLayer(RenderLayerParent<T, M> parent) {
        super(parent);
        this.parent = parent;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, T entity, float limbSwing,
            float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        poseStack.pushPose();
        CuriosApi.getCuriosInventory(entity).ifPresent(handler -> handler.getCurios().forEach((id, stacksHandler) -> {
            IDynamicStackHandler stacks = stacksHandler.getStacks();
            IDynamicStackHandler cosmetics = stacksHandler.getCosmeticStacks();
            NonNullList<Boolean> renders = stacksHandler.getRenders();
            for (int i = 0; i < stacks.getSlots(); i++) {
                boolean renderable = renders.size() > i && renders.get(i);
                ItemStack stack = i < cosmetics.getSlots() ? cosmetics.getStackInSlot(i) : ItemStack.EMPTY;
                boolean cosmetic = true;
                if (stack.isEmpty() && renderable) {
                    stack = stacks.getStackInSlot(i);
                    cosmetic = false;
                }
                if (stack.isEmpty()) {
                    continue;
                }
                SlotContext context = new SlotContext(id, entity, i, cosmetic, renderable);
                ItemStack shown = stack;
                CuriosRendererRegistry.getRenderer(shown.getItem()).ifPresent(renderer -> renderer.render(shown,
                        context, poseStack, this.parent, buffer, light, limbSwing, limbSwingAmount, partialTicks,
                        ageInTicks, netHeadYaw, headPitch));
            }
        }));
        poseStack.popPose();
    }
}
