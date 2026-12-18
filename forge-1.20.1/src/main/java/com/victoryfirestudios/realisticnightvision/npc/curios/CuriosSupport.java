package com.victoryfirestudios.realisticnightvision.npc.curios;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.common.MinecraftForge;
import noppes.npcs.entity.EntityNPCInterface;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.event.DropRulesEvent;
import top.theillusivec4.curios.api.type.ISlotType;
import top.theillusivec4.curios.api.type.capability.ICurio;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/** Everything that touches Curios classes. Only reached when Curios is installed. */
public final class CuriosSupport {
    /** Where the Curios column starts in the NPC inventory screen (the empty strip right of the drop chances). */
    public static final int SLOTS_X = 372;
    public static final int SLOTS_Y = 16;
    public static final int ROWS = 10;

    private CuriosSupport() {
    }

    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(CuriosSupport::keepNpcCurios);
        if (FMLEnvironment.dist.isClient()) {
            CuriosClient.init(modBus);
        }
    }

    /**
     * Custom NPCs die and respawn, so curios must stay on them like their armor does (Curios would otherwise drop
     * and clear them, as it does for players).
     */
    private static void keepNpcCurios(DropRulesEvent event) {
        if (event.getEntity() instanceof EntityNPCInterface) {
            event.addOverride(stack -> true, ICurio.DropRule.ALWAYS_KEEP);
        }
    }

    /**
     * Adds a slot for every curio slot the NPC has, in Curios' slot order, laid out in columns of {@link #ROWS}.
     * Runs on both sides with the same (synced) curios inventory, so both sides get the same slots.
     */
    public static void addSlots(LivingEntity npc, Function<Slot, Slot> addSlot) {
        CuriosApi.getCuriosInventory(npc).ifPresent(handler -> {
            List<Map.Entry<String, ICurioStacksHandler>> entries = new ArrayList<>(handler.getCurios().entrySet());
            entries.sort(Comparator.<Map.Entry<String, ICurioStacksHandler>>comparingInt(e -> order(e.getKey(), npc))
                    .thenComparing(Map.Entry::getKey));
            int n = 0;
            for (Map.Entry<String, ICurioStacksHandler> entry : entries) {
                IDynamicStackHandler stacks = entry.getValue().getStacks();
                for (int i = 0; i < stacks.getSlots(); i++) {
                    int x = SLOTS_X + (n / ROWS) * 18;
                    int y = SLOTS_Y + (n % ROWS) * 18;
                    addSlot.apply(new NpcCurioSlot(npc, entry.getKey(), stacks, i, x, y));
                    n++;
                }
            }
        });
    }

    private static int order(String identifier, LivingEntity npc) {
        return CuriosApi.getSlot(identifier, npc.level()).map(ISlotType::getOrder).orElse(Integer.MAX_VALUE);
    }

    public static boolean isCurioSlot(Slot slot) {
        return slot instanceof NpcCurioSlot;
    }

    public static Component slotName(Slot slot) {
        return ((NpcCurioSlot) slot).getSlotName();
    }
}
