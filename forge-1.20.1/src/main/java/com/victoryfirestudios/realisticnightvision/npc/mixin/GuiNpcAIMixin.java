package com.victoryfirestudios.realisticnightvision.npc.mixin;

import com.victoryfirestudios.realisticnightvision.npc.nightvision.NpcNightVisionSettings;
import noppes.npcs.client.gui.mainmenu.GuiNpcAI;
import noppes.npcs.entity.data.DataAI;
import noppes.npcs.shared.client.gui.components.GuiBasic;
import noppes.npcs.shared.client.gui.components.GuiButtonNop;
import noppes.npcs.shared.client.gui.components.GuiButtonYesNo;
import noppes.npcs.shared.client.gui.components.GuiLabel;
import noppes.npcs.shared.client.gui.components.GuiTextFieldNop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the night vision option to the NPC's AI tab, in the free rows of the right column: an on/off button and the
 * reduced range in the dark without goggles. They edit the AI data, which the tab already saves.
 */
@Mixin(value = GuiNpcAI.class, remap = false)
public abstract class GuiNpcAIMixin {
    @Unique
    private static final int npccompat$BUTTON = 70;
    @Unique
    private static final int npccompat$DARK_FIELD = 72;

    @Shadow(remap = false)
    private DataAI ai;

    @Inject(method = {"init()V", "m_7856_()V"}, at = @At("TAIL"), remap = false)
    private void npccompat$addNightVisionOptions(CallbackInfo ci) {
        GuiNpcAI self = (GuiNpcAI) (Object) this;
        GuiBasic gui = self;
        NpcNightVisionSettings settings = (NpcNightVisionSettings) this.ai;
        int left = gui.guiLeft;
        int top = gui.guiTop;

        gui.addLabel(new GuiLabel(70, "npccompat.ai.nightvision", left + 150, top + 115, "npccompat.ai.nightvision.hint"));
        gui.addButton(new GuiButtonYesNo(self, npccompat$BUTTON, left + 230, top + 110, 60, 20, settings.npccompat$nightVision()));

        gui.addLabel(new GuiLabel(72, "npccompat.ai.darkrange", left + 150, top + 140, "npccompat.ai.darkrange.hint"));
        gui.addTextField(new GuiTextFieldNop(npccompat$DARK_FIELD, self, left + 230, top + 135, 60, 20, String.valueOf(settings.npccompat$darkRange()))
                .setNumbersOnly()
                .setMinMaxDefault(1, NpcNightVisionSettings.MAX_RANGE, NpcNightVisionSettings.DEFAULT_DARK_RANGE));
    }

    @Inject(method = "buttonEvent(Lnoppes/npcs/shared/client/gui/components/GuiButtonNop;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void npccompat$onButton(GuiButtonNop button, CallbackInfo ci) {
        if (button.id == npccompat$BUTTON) {
            ((NpcNightVisionSettings) this.ai).npccompat$setNightVision(((GuiButtonYesNo) button).getBoolean());
            ci.cancel();
        }
    }

    @Inject(method = "unFocused(Lnoppes/npcs/shared/client/gui/components/GuiTextFieldNop;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void npccompat$onField(GuiTextFieldNop field, CallbackInfo ci) {
        NpcNightVisionSettings settings = (NpcNightVisionSettings) this.ai;
        if (field.id == npccompat$DARK_FIELD) {
            settings.npccompat$setDarkRange(field.getInteger());
            ci.cancel();
        }
    }
}
