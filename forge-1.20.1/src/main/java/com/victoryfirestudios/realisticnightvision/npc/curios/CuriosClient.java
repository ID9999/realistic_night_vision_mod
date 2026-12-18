package com.victoryfirestudios.realisticnightvision.npc.curios;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.client.event.EntityRenderersEvent;
import org.slf4j.Logger;

/** Client-only Curios glue (kept apart so a dedicated server never loads client classes). */
public final class CuriosClient {
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Fracture Point draws its backpack/shoulderpads/uniform/mask curios with its own layers (not Curios renderers)
     * and only adds them to player renderers. They work on any humanoid entity, so they are added to NPCs too.
     * Created by reflection so Fracture Point (and GeckoLib) are not needed to compile or run this mod.
     */
    private static final String[] FRACTUREPOINT_LAYERS = {
            "com.raiiiden.warborn.client.renderer.layer.WarbornBackpackLayer",
            "com.raiiiden.warborn.client.renderer.layer.WarbornShoulderpadsLayer",
            "com.raiiiden.warborn.client.renderer.layer.WarbornUniformLayer",
            "com.raiiiden.warborn.client.renderer.layer.WarbornMaskLayer",
    };

    private CuriosClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(CuriosClient::addRenderLayers);
    }

    /** Curios only adds its render layer to player models; add the same layer to every Custom NPCs renderer. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addRenderLayers(EntityRenderersEvent.AddLayers event) {
        List<Constructor<?>> extraLayers = fracturePointLayers();
        for (EntityType<?> type : net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValues()) {
            if (!"customnpcs".equals(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace())) {
                continue;
            }
            EntityRenderer<?> renderer;
            try {
                renderer = event.getRenderer((EntityType) type);
            } catch (ClassCastException notLiving) {
                continue;
            }
            if (renderer instanceof LivingEntityRenderer living) {
                living.addLayer(new NpcCuriosLayer(living));
                if (living.getModel() instanceof HumanoidModel) {
                    for (Constructor<?> layer : extraLayers) {
                        try {
                            living.addLayer((RenderLayer) layer.newInstance(living));
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            LOGGER.warn("Could not add {} to {}", layer.getDeclaringClass().getName(), type, e);
                        }
                    }
                }
            }
        }
    }

    private static List<Constructor<?>> fracturePointLayers() {
        List<Constructor<?>> layers = new ArrayList<>();
        if (!ModList.get().isLoaded("fracturepoint")) {
            return layers;
        }
        for (String name : FRACTUREPOINT_LAYERS) {
            try {
                layers.add(Class.forName(name).getConstructor(RenderLayerParent.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                LOGGER.warn("Fracture Point layer {} not found; its curios won't render on NPCs", name, e);
            }
        }
        return layers;
    }
}
