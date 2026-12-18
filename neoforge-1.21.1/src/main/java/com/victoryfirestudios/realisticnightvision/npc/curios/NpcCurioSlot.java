package com.victoryfirestudios.realisticnightvision.npc.curios;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/** One curio slot of an NPC, shown in the Custom NPCs inventory screen. Accepts only items valid for that slot. */
public class NpcCurioSlot extends SlotItemHandler {
    private final LivingEntity owner;
    private final String identifier;

    public NpcCurioSlot(LivingEntity owner, String identifier, IDynamicStackHandler stacks, int index, int x, int y) {
        super(stacks, index, x, y);
        this.owner = owner;
        this.identifier = identifier;
        CuriosApi.getSlot(identifier, owner.level())
                .ifPresent(type -> this.setBackground(InventoryMenu.BLOCK_ATLAS, type.getIcon()));
    }

    private SlotContext context() {
        return new SlotContext(this.identifier, this.owner, this.getSlotIndex(), false, true);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        SlotContext context = this.context();
        return CuriosApi.isStackValid(context, stack)
                && CuriosApi.getCurio(stack).map(curio -> curio.canEquip(context)).orElse(true);
    }

    /** One item per curio slot, like worn equipment (the backing handler itself would take a full stack). */
    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return 1;
    }

    @Override
    public boolean mayPickup(Player player) {
        return true;
    }

    public Component getSlotName() {
        String key = "curios.identifier." + this.identifier;
        return Component.translatableWithFallback(key,
                Character.toUpperCase(this.identifier.charAt(0)) + this.identifier.substring(1));
    }
}
