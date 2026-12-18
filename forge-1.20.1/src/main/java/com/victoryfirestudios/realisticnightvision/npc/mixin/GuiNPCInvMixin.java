package com.victoryfirestudios.realisticnightvision.npc.mixin;

import com.victoryfirestudios.realisticnightvision.npc.NpcCompat;
import com.victoryfirestudios.realisticnightvision.npc.curios.CuriosSupport;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import noppes.npcs.client.gui.mainmenu.GuiNPCInv;
import noppes.npcs.containers.ContainerNPCInv;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the Curios slots that {@link ContainerNPCInvMixin} adds: a "Curios" heading, a slot frame per slot (the
 * empty-slot icons come from the slots themselves), and the slot type as a tooltip on empty slots.
 */
@Mixin(value = GuiNPCInv.class, remap = false)
public abstract class GuiNPCInvMixin extends AbstractContainerScreen<ContainerNPCInv> {
    protected GuiNPCInvMixin(ContainerNPCInv menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = {"renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V", "m_7286_(Lnet/minecraft/client/gui/GuiGraphics;FII)V"}, at = @At("TAIL"), remap = false)
    private void npccompat$drawCurioSlots(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY, CallbackInfo ci) {
        if (!NpcCompat.CURIOS) {
            return;
        }
        boolean any = false;
        for (Slot slot : this.menu.slots) {
            if (CuriosSupport.isCurioSlot(slot)) {
                npccompat$drawSlotFrame(graphics, this.leftPos + slot.x, this.topPos + slot.y);
                any = true;
            }
        }
        if (any) {
            graphics.drawString(this.font, Component.literal("Curios"),
                    this.leftPos + CuriosSupport.SLOTS_X, this.topPos + 5, 0x404040, false);
        }
    }

    @Inject(method = {"render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"}, at = @At("TAIL"), remap = false)
    private void npccompat$curioSlotTooltip(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (!NpcCompat.CURIOS) {
            return;
        }
        Slot hovered = this.hoveredSlot;
        if (hovered != null && !hovered.hasItem() && this.menu.getCarried().isEmpty()
                && CuriosSupport.isCurioSlot(hovered)) {
            graphics.renderTooltip(this.font, CuriosSupport.slotName(hovered), mouseX, mouseY);
        }
    }

    /** A vanilla-style inventory slot: dark top/left edge, light bottom/right edge, grey inside. */
    @Unique
    private static void npccompat$drawSlotFrame(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x - 1, y - 1, x + 16, y, 0xFF373737);
        graphics.fill(x - 1, y - 1, x, y + 16, 0xFF373737);
        graphics.fill(x, y + 16, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(x + 16, y, x + 17, y + 17, 0xFFFFFFFF);
    }
}
