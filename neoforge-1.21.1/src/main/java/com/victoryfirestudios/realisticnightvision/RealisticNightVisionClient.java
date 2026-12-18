package com.victoryfirestudios.realisticnightvision;

import com.victoryfirestudios.realisticnightvision.client.ContextAwareGoggleItemModel;
import com.victoryfirestudios.realisticnightvision.client.DarknessVolume;
import com.victoryfirestudios.realisticnightvision.client.IrTextures;
import com.victoryfirestudios.realisticnightvision.client.ShaderPackCompat;
import com.victoryfirestudios.realisticnightvision.client.ThermalScope;
import com.victoryfirestudios.realisticnightvision.client.GoggleClientPoses;
import com.victoryfirestudios.realisticnightvision.client.NightVisionGoggleHeadLayer;
import com.victoryfirestudios.realisticnightvision.client.WornGoggleModels;
import com.victoryfirestudios.realisticnightvision.mixin.GameRendererInvoker;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.blaze3d.shaders.Uniform;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent.Render.Background;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;
import net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class RealisticNightVisionClient {
   private static final KeyMapping TOGGLE_KEY = new KeyMapping("key.realisticnightvision.toggle", Type.KEYSYM, 78, "key.categories.realisticnightvision");
   private static final ResourceLocation INVENTORY_TEXTURE = ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");
   static final int OVERLAY_TEXTURE_SIZE = 328;
   private static final ResourceLocation ENVIRONMENT_DARKNESS_EFFECT = ResourceLocation.fromNamespaceAndPath(
      "realisticnightvision", "shaders/post/environment_darkness.json"
   );
   /** Only the weapon light (no night vision, no darkness pass needed): see Flashlight. */
   private static final ResourceLocation FLASHLIGHT_EFFECT = ResourceLocation.fromNamespaceAndPath(
      "realisticnightvision", "shaders/post/flashlight.json"
   );
   private static final String MAIN_PASS ="realisticnightvision:night_vision";
   private static final String OVERLAY_PASS = "realisticnightvision:night_vision_overlay";
   private static final RealisticNightVisionClient.OptiFineWarningGate OPTIFINE_WARNING_GATE = new RealisticNightVisionClient.OptiFineWarningGate();
   private static final RealisticNightVisionClient.GoggleModelContext[] GOGGLE_MODEL_CONTEXTS = new RealisticNightVisionClient.GoggleModelContext[]{
      RealisticNightVisionClient.GoggleModelContext.create("pvs_14_monocular"),
      RealisticNightVisionClient.GoggleModelContext.create("pvs_31_binoculars"),
      RealisticNightVisionClient.GoggleModelContext.create("pvs_7_binocular"),
      RealisticNightVisionClient.GoggleModelContext.create("rpnvg_panned"),
      RealisticNightVisionClient.GoggleModelContext.create("gpnvg_18"),
      RealisticNightVisionClient.GoggleModelContext.create("fpano"),
      RealisticNightVisionClient.GoggleModelContext.create("envg_b"),
      RealisticNightVisionClient.GoggleModelContext.create("nvg_bridge"),
      RealisticNightVisionClient.GoggleModelContext.create("skeet_ir"),
      RealisticNightVisionClient.GoggleModelContext.create("pas29b_ecoti")
   };
   @Nullable
   private static RealisticNightVisionClient instance;
   private final NightVisionTuningStore tuningStore;
   private final NightVisionTuning tuning;
   private final NightVisionEffectLoadState effectLoadState = new NightVisionEffectLoadState();
   /** Whether the goggles are switched on; off whenever a world is joined. */
   private boolean systemEnabled;
   /** The night vision effect's view (without goggles) switched off by hand, until the effect ends. */
   private boolean effectViewOff;
   @Nullable
   private LocalPlayer lastPosePlayer;
   private float smoothedAmbientLight = 1.0F;
   private float smoothedAmbientIllumination = 1.0F;
   private float shownAmbientLight = 1.0F;
   private float shownAmbientIllumination = 1.0F;
   private long shownAmbientNanos;
   private boolean lastOverlayPassFound;
   private boolean lastShaderMaskBoundsUniformFound;
   private boolean lastOverlayBoundsUniformFound;
   private NightVisionTuning.Values lastSentShaderValues = NightVisionTuning.defaults().globalValues();
   private boolean debugLoggedOnce;
   @Nullable
   private NightVisionOverlayProfile activeOverlayProfile;
   /** Phosphor of the active goggles (green for potion night vision). */
   private NightVisionGoggleType.Phosphor activePhosphor = NightVisionGoggleType.Phosphor.GREEN;
   /** The goggles giving night vision (empty for potion night vision): their tubes colour the image. */
   private ItemStack activeGoggles = ItemStack.EMPTY;
   /** Goggles off but in front of the eyes: the goggle view with no image. */
   private boolean eyesBlocked;
   @Nullable
   private NightVisionOverlayProfile loadedEffectProfile;

   public RealisticNightVisionClient(IEventBus modEventBus) {
      instance = this;
      NightVisionAccess.setClientHooks(
         RealisticNightVisionClient::nightVisionShown,
         () -> {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft.isSameThread() ? minecraft.player : null;
         }
      );
      this.tuningStore = new NightVisionTuningStore(FMLPaths.CONFIGDIR.get().resolve("realisticnightvision-ui-tuning.json"));
      this.tuning = this.tuningStore.load();
      modEventBus.addListener(this::onRegisterKeyMappings);
      modEventBus.addListener(this::onBuildCreativeModeTabContents);
      modEventBus.addListener(this::onAddEntityRendererLayers);
      modEventBus.addListener(this::onRegisterAdditionalModels);
      modEventBus.addListener(this::onModifyBakingResult);
      modEventBus.addListener(this::onRegisterClientReloadListeners);
      // The flashlight and the IR laser show that they are switched on (lit lens, indicator light).
      modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
         for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[]{
            RealisticNightVisionItems.FLASHLIGHT.get(), RealisticNightVisionItems.IR_LASER.get()}) {
            net.minecraft.client.renderer.item.ItemProperties.register(item,
               ResourceLocation.fromNamespaceAndPath(RealisticNightVision.MODID, "lit"),
               (stack, level, entity, seed) -> com.victoryfirestudios.realisticnightvision.FlashlightItem.isOn(stack) ? 1.0F : 0.0F);
         }
      }));
      NeoForge.EVENT_BUS.addListener(GoggleClientPoses::onEntityLeave);
      NeoForge.EVENT_BUS.addListener(GoggleClientPoses::onLogout);
      modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) ->
         event.register(com.victoryfirestudios.realisticnightvision.GoggleSettingsMenu.TYPE.get(),
            com.victoryfirestudios.realisticnightvision.client.GoggleSettingsScreen::new));
      modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) ->
         event.register(com.victoryfirestudios.realisticnightvision.NvgWorkbenchMenu.TYPE.get(),
            com.victoryfirestudios.realisticnightvision.client.NvgWorkbenchScreen::new));
      modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) ->
         event.register(com.victoryfirestudios.realisticnightvision.TubeCalibratorMenu.TYPE.get(),
            com.victoryfirestudios.realisticnightvision.client.TubeCalibratorScreen::new));
      // Goggles held in the hand are drawn as the 3D goggle model.
      modEventBus.addListener((net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) -> {
         net.neoforged.neoforge.client.extensions.common.IClientItemExtensions held = new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            private com.victoryfirestudios.realisticnightvision.client.GoggleItemRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
               if (this.renderer == null) {
                  this.renderer = new com.victoryfirestudios.realisticnightvision.client.GoggleItemRenderer();
               }
               return this.renderer;
            }
         };
         event.registerItem(held, RealisticNightVisionItems.goggles());
         // How the flashlight and the IR laser are held.
         event.registerItem(new com.victoryfirestudios.realisticnightvision.client.HeldLights.Holding(),
            RealisticNightVisionItems.FLASHLIGHT.get(), RealisticNightVisionItems.IR_LASER.get());
         // The bridge mount (with what is mounted on it) and the Skeet IR too.
         event.registerItem(held, RealisticNightVisionItems.NVG_BRIDGE.get(), RealisticNightVisionItems.SKEET_IR.get(),
            RealisticNightVisionItems.PAS29B_ECOTI.get());
      });
      // Settings button on the goggle slot.
      NeoForge.EVENT_BUS.addListener(com.victoryfirestudios.realisticnightvision.client.GoggleSlotButton::onRender);
      NeoForge.EVENT_BUS.addListener(com.victoryfirestudios.realisticnightvision.client.GoggleSlotButton::onClick);
      NeoForge.EVENT_BUS.register(this);
   }

   static boolean shouldWarnForOptiFine(boolean optiFinePresent, String forgeVersion) {
      return optiFinePresent && "52.1.14".equals(forgeVersion);
   }

   private static boolean isOptiFinePresent() {
      return isOptiFinePresent(RealisticNightVision.class.getClassLoader());
   }

   static boolean isOptiFinePresent(ClassLoader classLoader) {
      try {
         Class.forName("optifine.OptiFineTransformer", false, classLoader);
         return true;
      } catch (LinkageError | SecurityException | ClassNotFoundException var2) {
         return false;
      }
   }

   private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
      event.register(TOGGLE_KEY);
      event.register(com.victoryfirestudios.realisticnightvision.client.Flashlight.TOGGLE_KEY);
   }

   /** The best tubes there are (top grade, best specs): what the fusion goggles come with. */
   private static final com.victoryfirestudios.realisticnightvision.TubeSpecs BEST_TUBE = new com.victoryfirestudios.realisticnightvision.TubeSpecs(
      3000, 75, 40.0F, 70000, 0.6F, com.victoryfirestudios.realisticnightvision.TubeGrade.ELITE.ordinal());

   private static boolean isFusionItem(net.minecraft.world.item.Item item) {
      return item instanceof com.victoryfirestudios.realisticnightvision.NightVisionGoggleItem goggles && goggles.type().isFusion();
   }

   private void onBuildCreativeModeTabContents(BuildCreativeModeTabContentsEvent event) {
      if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
         event.accept(RealisticNightVisionItems.UNFINISHED_IMAGE_INTENSIFIER.get());
         event.accept(RealisticNightVisionItems.UNFINISHED_IMAGE_INTENSIFIER_WHITE.get());
         event.accept(RealisticNightVisionItems.IMAGE_INTENSIFIER.get());
         event.accept(RealisticNightVisionItems.IMAGE_INTENSIFIER_WHITE.get());
         event.accept(RealisticNightVisionItems.PAS29B_ECOTI.get());
         event.accept(RealisticNightVisionItems.THERMAL_SENSOR_256.get());
         event.accept(RealisticNightVisionItems.THERMAL_SENSOR_384.get());
         event.accept(RealisticNightVisionItems.THERMAL_SENSOR_640.get());
      } else {
         if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            // Empty housings, then each model ready-made with green and with white tubes. The fusion goggles (F-PANO,
            // ENVG-B) come only ready-made, with the best white phosphor tubes (3000 FOM).
            for (net.minecraft.world.item.Item goggles : RealisticNightVisionItems.goggles()) {
               if (!isFusionItem(goggles)) {
                  event.accept(goggles);
               }
            }
            for (net.minecraft.world.item.Item tube : new net.minecraft.world.item.Item[]{
               RealisticNightVisionItems.IMAGE_INTENSIFIER.get(), RealisticNightVisionItems.IMAGE_INTENSIFIER_WHITE.get()}) {
               for (net.minecraft.world.item.Item goggles : RealisticNightVisionItems.goggles()) {
                  if (isFusionItem(goggles)) {
                     continue;
                  }
                  ItemStack assembled = new ItemStack(goggles);
                  net.minecraft.core.NonNullList<ItemStack> tubes = net.minecraft.core.NonNullList.withSize(com.victoryfirestudios.realisticnightvision.Tubes.MAX_SLOTS, ItemStack.EMPTY);
                  for (int slot = 0; slot < com.victoryfirestudios.realisticnightvision.Tubes.slots(assembled); slot++) {
                     tubes.set(slot, new ItemStack(tube));
                  }
                  com.victoryfirestudios.realisticnightvision.Tubes.fitAll(assembled, tubes);
                  event.accept(assembled);
               }
            }
            for (net.minecraft.world.item.Item goggles : RealisticNightVisionItems.goggles()) {
               if (!isFusionItem(goggles)) {
                  continue;
               }
               ItemStack assembled = new ItemStack(goggles);
               net.minecraft.core.NonNullList<ItemStack> tubes = net.minecraft.core.NonNullList.withSize(com.victoryfirestudios.realisticnightvision.Tubes.MAX_SLOTS, ItemStack.EMPTY);
               for (int slot = 0; slot < com.victoryfirestudios.realisticnightvision.Tubes.slots(assembled); slot++) {
                  ItemStack tube = new ItemStack(RealisticNightVisionItems.IMAGE_INTENSIFIER_WHITE.get());
                  BEST_TUBE.store(tube);
                  tubes.set(slot, tube);
               }
               com.victoryfirestudios.realisticnightvision.Tubes.fitAll(assembled, tubes);
               event.accept(assembled);
            }
            // The dual bridge mount and the thermal monocular that goes on it.
            event.accept(RealisticNightVisionItems.NVG_BRIDGE.get());
            event.accept(RealisticNightVisionItems.SKEET_IR.get());
         } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(RealisticNightVisionItems.FLASHLIGHT.get());
            event.accept(RealisticNightVisionItems.IR_LASER.get());
            // Creative only: there is no recipe for it.
            event.accept(RealisticNightVisionItems.DARKNESS_CONTROLLER.get());
            event.accept(RealisticNightVisionItems.NVG_QUALITY_CONTROLLER.get());
         } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(RealisticNightVisionItems.NVG_WORKBENCH_ITEM.get());
            event.accept(RealisticNightVisionItems.TUBE_CALIBRATOR_ITEM.get());
         }
      }
   }

   private void onAddEntityRendererLayers(AddLayers event) {
      for (Model skin : event.getSkins()) {
         PlayerRenderer renderer = (PlayerRenderer)event.getSkin(skin);
         if (renderer != null) {
            renderer.addLayer(new NightVisionGoggleHeadLayer<>(renderer, event.getContext().getItemInHandRenderer()));
         }
      }
      // Every other humanoid (NPCs from Custom NPCs, zombies, ...) can wear goggles too: on the head, or in the
      // Curios "nvg" slot when a datapack gives that entity type one.
      for (net.minecraft.world.entity.EntityType<?> type : event.getEntityTypes()) {
         addGoggleLayer(event, type);
      }
   }

   @SuppressWarnings({"unchecked", "rawtypes"})
   private static void addGoggleLayer(AddLayers event, net.minecraft.world.entity.EntityType<?> type) {
      net.minecraft.client.renderer.entity.EntityRenderer<?> renderer;
      try {
         renderer = event.getRenderer((net.minecraft.world.entity.EntityType) type);
      } catch (ClassCastException notLiving) {
         return;
      }
      if (renderer instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer living
         && living.getModel() instanceof net.minecraft.client.model.HumanoidModel) {
         living.addLayer(new NightVisionGoggleHeadLayer(living, event.getContext().getItemInHandRenderer()));
         NightVisionGoggleHeadLayer.markAttached(type);
      }
   }

   private void onRegisterAdditionalModels(RegisterAdditional event) {
      for (RealisticNightVisionClient.GoggleModelContext context : GOGGLE_MODEL_CONTEXTS) {
         event.register(context.runtimeModelLocation());
      }
   }

   private void onModifyBakingResult(ModifyBakingResult event) {
      for (RealisticNightVisionClient.GoggleModelContext context : GOGGLE_MODEL_CONTEXTS) {
         BakedModel guiModel = (BakedModel)event.getModels().get(context.inventoryModelLocation());
         BakedModel runtimeModel = (BakedModel)event.getModels().get(context.runtimeModelLocation());
         if (guiModel != null && runtimeModel != null) {
            event.getModels().put(context.inventoryModelLocation(), new ContextAwareGoggleItemModel(guiModel, runtimeModel));
         } else {
            RealisticNightVision.LOGGER
               .warn(
                  "[RNV] Could not separate item render contexts for {}: guiModel={}, runtimeModel={}",
                  new Object[]{context.itemId(), guiModel != null, runtimeModel != null}
               );
         }
      }
   }

   private void onRegisterClientReloadListeners(RegisterClientReloadListenersEvent event) {
      event.registerReloadListener(WornGoggleModels.listener());
      event.registerReloadListener(com.victoryfirestudios.realisticnightvision.client.EcotiModel.listener());
      event.registerReloadListener(com.victoryfirestudios.realisticnightvision.client.BridgeModels.listener());
      event.registerReloadListener(IrTextures.listener());
      event.registerReloadListener(
         new PreparableReloadListener() {
            public CompletableFuture<Void> reload(
               PreparationBarrier barrier,
               ResourceManager resourceManager,
               ProfilerFiller preparationProfiler,
               ProfilerFiller reloadProfiler,
               Executor backgroundExecutor,
               Executor gameExecutor
            ) {
               return barrier.wait(null).thenRunAsync(RealisticNightVisionClient.this.effectLoadState::resetFailure, gameExecutor);
            }

            public String getName() {
               return "realisticnightvision:night_vision_effect_state";
            }
         }
      );
   }

   @SubscribeEvent
   public void onRegisterClientCommands(RegisterClientCommandsEvent event) {
      NightVisionTuningCommands.register(
         event.getDispatcher(),
         this.tuning,
         this.tuningStore,
         RealisticNightVisionClient::sendFeedback,
         this::refreshNightVisionEffect,
         this::applyTuningNow,
         this::debugTuningState
      );
   }

   @SubscribeEvent
   public void onInventoryScreenBackground(Background event) {
      if (event.getContainerScreen() instanceof InventoryScreen screen) {
         int var6 = screen.getGuiLeft() + 77 - 1;
         int y = screen.getGuiTop() + 44 - 1;
         event.getGuiGraphics().blit(INVENTORY_TEXTURE, var6, y, 76, 61, 18, 18);
      }
   }

   /**
    * With a shader pack active (and goggles off) the environmental darkness runs as a full-screen post effect,
    * unless some other post effect (e.g. a spectator mob view) is already using the slot.
    */
   private static boolean wantsEnvironmentDarkness(Minecraft minecraft, @Nullable LocalPlayer player) {
      return ShaderPackCompat.isShaderPackInUse()
         && com.victoryfirestudios.realisticnightvision.client.EnvironmentalDarkness.enabled()
         && DarknessVolume.shouldDarken(minecraft.level, player)
         && (minecraft.gameRenderer.currentEffect() == null || hasEffectNow());
   }

   /** The world's darkness comes from the server; leaving it goes back to the defaults. */
   @SubscribeEvent
   public void onLoggingOut(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
      com.victoryfirestudios.realisticnightvision.WorldDarkness.resetClient();
      com.victoryfirestudios.realisticnightvision.WorldNvgQuality.resetClient();
      // The goggles are off when the next world is joined.
      this.systemEnabled = false;
      this.effectViewOff = false;
   }

   @SubscribeEvent
   public void onDarknessTick(ClientTickEvent.Post event) {
      // Keep the light volume current whenever goggles are worn, so switching them on is seamless.
      Minecraft minecraft = Minecraft.getInstance();
      boolean needed = this.activeOverlayProfile != null || wantsEnvironmentDarkness(minecraft, minecraft.player)
         || com.victoryfirestudios.realisticnightvision.client.Flashlight.active();
      DarknessVolume.tick(needed && DarknessVolume.shouldDarken(minecraft.level, minecraft.player));
      // Heat-giving blocks for the thermal scope, scanned only while one is in use.
      com.victoryfirestudios.realisticnightvision.client.HeatSources.tick(
         ThermalScope.recentlyUsed() || com.victoryfirestudios.realisticnightvision.client.HeatMask.recentlyUsed());
      // Infrared textures (e.g. IR laser beams) are only visible through night vision.
      IrTextures.tick(nightVisionShown() && !this.eyesBlocked);
      // Strong light burns blemishes into the tube while it is on.
      com.victoryfirestudios.realisticnightvision.client.BlemishTracker.tick(nightVisionShown() && !this.eyesBlocked);
      com.victoryfirestudios.realisticnightvision.client.Flashlight.tick(Minecraft.getInstance());
   }

   @SubscribeEvent
   public void onRenderLevelStage(RenderLevelStageEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      // Thermal imagers see the bare terrain, not the light beams drawn later.
      if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
         com.victoryfirestudios.realisticnightvision.client.ThermalSurface.begin(ThermalScope.isAuxPass());
      }
      if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS
         && (ThermalScope.isAuxPass() ? ThermalScope.isThermalAuxPass() : com.victoryfirestudios.realisticnightvision.client.HeatMask.recentlyUsed())) {
         com.victoryfirestudios.realisticnightvision.client.ThermalSurface.capture(ThermalScope.isAuxPass());
      }
      // A thermal scope's magnified view (rendered by Point Blank before the main view) needs its own camera.
      if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && ThermalScope.isThermalAuxPass()) {
         ThermalScope.captureLevel(
            event.getModelViewMatrix(),
            event.getProjectionMatrix(),
            event.getCamera().getPosition(),
            event.getPartialTick().getGameTimeDeltaPartialTick(false)
         );
      }
      if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && !ThermalScope.isAuxPass()) {
         com.victoryfirestudios.realisticnightvision.client.BlemishTracker.captureView(event.getModelViewMatrix(), event.getProjectionMatrix());
      }
      // Clip-on imager: heat mask of the main view (not of a scope's magnified view), only while it is in use.
      if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && !ThermalScope.isAuxPass()) {
         if (nightVisionShown() && !this.eyesBlocked && minecraft.player != null && this.updateClipOnFields(NightVisionGoggleSlot.wornStack(minecraft.player)) > 0) {
            com.victoryfirestudios.realisticnightvision.client.HeatMask.build(
               event.getModelViewMatrix(),
               event.getProjectionMatrix(),
               event.getCamera().getPosition(),
               event.getPartialTick().getGameTimeDeltaPartialTick(false),
               CLIP_ON_FIELDS,
               clipOnFieldCount,
               fusionField
            );
         } else {
            com.victoryfirestudios.realisticnightvision.client.HeatMask.invalidate();
         }
      }
      // Depth is needed by the darkness pass and by the near-focus blur, in every dimension.
      if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && hasEffectNow() && minecraft.level != null) {
         DarknessVolume.captureLevel(
            event.getModelViewMatrix(),
            event.getProjectionMatrix(),
            event.getCamera().getPosition(),
            event.getPartialTick().getGameTimeDeltaPartialTick(false)
         );
      }
   }

   @SubscribeEvent
   public void onClientTick(ClientTickEvent.Post event) {
      {
         Minecraft minecraft = Minecraft.getInstance();
         forceZeroGamma(minecraft);
         LocalPlayer player = minecraft.player;
         if (player == null) {
            this.lastPosePlayer = null;
            if (hasEffectNow()) {
               toggle(false);
            }

            this.loadedEffectProfile = null;
         } else {
            boolean previousEnabled = this.systemEnabled;
            // The switch only clicks when it switches something: worn goggles with a tube in them, or the night vision
            // effect. Without worn goggles the key does nothing at all.
            ItemStack worn = findActiveGoggleStack(player, false);
            boolean wearing = !worn.isEmpty();
            boolean switchesSomething = wearing && com.victoryfirestudios.realisticnightvision.Tubes.hasAny(worn) || player.hasEffect(MobEffects.NIGHT_VISION);
            while (TOGGLE_KEY.consumeClick()) {
               if (!wearing && !player.hasEffect(MobEffects.NIGHT_VISION)) {
                  continue;
               }
               if (!wearing) {
                  // The night vision effect without goggles: shown by itself, the key only hides or shows it.
                  this.effectViewOff = !this.effectViewOff;
                  player.playSound((SoundEvent)RealisticNightVisionSounds.SWITCH_MODE.get(), 0.35F, this.effectViewOff ? 0.92F : 1.05F);
                  continue;
               }
               this.systemEnabled = !this.systemEnabled;
               if (this.systemEnabled) {
                  this.effectLoadState.resetFailure();
               }
               if (switchesSomething) {
                  player.playSound((SoundEvent)RealisticNightVisionSounds.SWITCH_MODE.get(), 0.35F, this.systemEnabled ? 1.05F : 0.92F);
               }
            }

            if (!player.hasEffect(MobEffects.NIGHT_VISION)) {
               this.effectViewOff = false;
            }

            GoggleClientPoses.updateLocal(player, this.systemEnabled);
            boolean samePlayer = this.lastPosePlayer == player;
            if (!samePlayer || previousEnabled != this.systemEnabled) {
               GogglePoseNetwork.sendToggle(player.connection,this.systemEnabled, samePlayer);
               this.lastPosePlayer = player;
            }

            // Only worn goggles work (not ones just held in a hand).
            NightVisionGoggleType activeGoggle = findActiveGoggle(player, false);
            this.activeGoggles = findActiveGoggleStack(player, false);
            // An empty bridge mount has nothing to look through: no view at all.
            if (com.victoryfirestudios.realisticnightvision.Bridge.isBridge(this.activeGoggles) && com.victoryfirestudios.realisticnightvision.Bridge.count(this.activeGoggles) == 0) {
               activeGoggle = null;
            }
            // The bridge's view depends on what is mounted on it.
            this.activeOverlayProfile = activeGoggle != null ? NightVisionGoggleType.overlayProfile(this.activeGoggles) : null;

            this.updateAmbientState(player);
            // Switched off but left down with a pod in front of the eyes (articulated binoculars): looking into the dark
            // goggles, so the goggle view stays, without any image.
            this.eyesBlocked = !this.systemEnabled && activeGoggle != null
               && com.victoryfirestudios.realisticnightvision.GoggleArticulation.blocksEyesWhenOff(this.activeGoggles);
            // Only one pod in front of an eye: the view through one (dark) tube, like a monocular.
            if (this.eyesBlocked && com.victoryfirestudios.realisticnightvision.GoggleArticulation.podsOverEyes(this.activeGoggles) == 1) {
               this.activeOverlayProfile = NightVisionOverlayProfile.MONOCULAR;
            }
            boolean shouldHaveEffect = (wearing ? this.systemEnabled && (activeGoggle != null || player.hasEffect(MobEffects.NIGHT_VISION))
               : player.hasEffect(MobEffects.NIGHT_VISION) && !this.effectViewOff) || this.eyesBlocked;
            if (!shouldHaveEffect) {
               if (wantsEnvironmentDarkness(minecraft, player)) {
                  // Shader packs ignore the lightmap darkening, so apply the darkness as a post effect instead.
                  if (!hasEffectNow(ENVIRONMENT_DARKNESS_EFFECT)) {
                     this.loadNightVisionEffect(ENVIRONMENT_DARKNESS_EFFECT);
                  }
               } else if (com.victoryfirestudios.realisticnightvision.client.Flashlight.active()) {
                  // Only the weapon light is needed (the darkness and night vision passes carry it otherwise).
                  if (!hasEffectNow(FLASHLIGHT_EFFECT) && (minecraft.gameRenderer.currentEffect() == null || hasEffectNow())) {
                     this.loadNightVisionEffect(FLASHLIGHT_EFFECT);
                  }
               } else if (hasEffectNow()) {
                  toggle(false);
               }

               this.loadedEffectProfile = null;
            } else {
               ResourceLocation desiredEffect = RealisticNightVisionAssets.nightVisionEffect(this.activeOverlayProfile);
               if (!hasEffectNow(desiredEffect) || this.loadedEffectProfile != this.activeOverlayProfile) {
                  if (!this.loadNightVisionEffect(desiredEffect)) {
                     this.loadedEffectProfile = null;
                     return;
                  }

                  this.loadedEffectProfile = this.activeOverlayProfile;
               }
            }
         }
      }
   }

   private static void forceZeroGamma(Minecraft minecraft) {
      if (shouldForceZeroGamma((Double)minecraft.options.gamma().get())) {
         minecraft.options.gamma().set(forcedGammaValue());
         minecraft.options.save();
      }
   }

   static boolean shouldForceZeroGamma(double gamma) {
      return Double.compare(gamma, forcedGammaValue()) != 0;
   }

   static double forcedGammaValue() {
      return 0.0;
   }

   private void updateAmbientState(LocalPlayer player) {
      BlockPos feetPos = player.blockPosition();
      BlockPos eyePos = BlockPos.containing(player.getEyePosition());
      Minecraft minecraft = Minecraft.getInstance();
      // Outdoors at night, sky light counts a bit less for the noise, so dark forests are somewhat noisier.
      float nightFactor = minecraft.level != null ? NightVisionRuntimeState.nightSkyNoiseFactor(minecraft.level.getSkyDarken(1.0F)) : 1.0F;
      float sampledBrightness = (rawBrightness(player, feetPos, nightFactor) + rawBrightness(player, eyePos, nightFactor)) / 2.0F;
      float targetAmbientLight = NightVisionRuntimeState.normalizedAmbientLight(sampledBrightness);
      this.smoothedAmbientLight = NightVisionRuntimeState.smoothValue(this.smoothedAmbientLight, targetAmbientLight);
      float blockLight = (player.level().getBrightness(LightLayer.BLOCK, feetPos) + player.level().getBrightness(LightLayer.BLOCK, eyePos)) / 2.0F;
      float skyLight = (player.level().getBrightness(LightLayer.SKY, feetPos) + player.level().getBrightness(LightLayer.SKY, eyePos)) / 2.0F;
      float skyBrightness = minecraft.level != null ? minecraft.level.getSkyDarken(1.0F) * nightFactor : 0.0F;
      float targetIllumination = NightVisionRuntimeState.normalizedIllumination(blockLight, skyLight, skyBrightness);
      this.smoothedAmbientIllumination = NightVisionRuntimeState.smoothIllumination(this.smoothedAmbientIllumination, targetIllumination);
   }

   /** Like {@code Level.getMaxLocalRawBrightness}, with the sky part scaled by {@code skyFactor}. */
   private static float rawBrightness(LocalPlayer player, BlockPos pos, float skyFactor) {
      float sky = Math.max(0, player.level().getBrightness(LightLayer.SKY, pos) - player.level().getSkyDarken()) * skyFactor;
      return Math.max(sky, player.level().getBrightness(LightLayer.BLOCK, pos));
   }

   /**
    * Thermal fields this frame: screen x, y (0..1), mode, half width and half height (fractions of the screen height);
    * one per distinct place (two inner pano pods share one). Clip-ons have round fields, fusion goggles a rectangle.
    */
   static final float[][] CLIP_ON_FIELDS = new float[com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS][5];
   static int clipOnFieldCount;
   /** Whether this frame's thermal field is a fusion goggle's built-in one (golden, rectangular, with a compass). */
   static boolean fusionField;
   /** Half size of a clip-on's round field and of a fusion goggle's rectangular one (fractions of the screen height). */
   private static final float CLIP_ON_HALF = 0.143F;
   private static final float FUSION_HALF_WIDTH = 0.17F;
   private static final float FUSION_HALF_HEIGHT = 0.145F;
   /** Which fields are a thermal monocular's whole display (bridge mount), not a clip-on's outlines. */
   static final boolean[] FIELD_THERMAL = new boolean[com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS];
   /**
    * A thermal monocular's display in its circle: its field of view against a PVS-14's 40 degrees (the circle), and
    * the sensor's 4:3 shape.
    */
   private static final float THERMAL_WIDTH_OF_CIRCLE = com.victoryfirestudios.realisticnightvision.SkeetIrItem.FIELD_OF_VIEW / 40.0F;
   private static final float THERMAL_ASPECT = 512.0F / 640.0F;

   /**
    * The bridge mount's fields: each thermal monocular's display (a rectangle in its circle) and each night vision
    * monocular's clip-on (a round field). One per side, in the side's circle.
    */
   private int updateBridgeFields(ItemStack bridge) {
      NightVisionOverlayProfile profile = NightVisionGoggleType.overlayProfile(bridge);
      Minecraft minecraft = Minecraft.getInstance();
      RealisticNightVisionClient.MaskBounds bounds = shaderMaskBounds(
         minecraft.getWindow().getGuiScaledWidth(),
         minecraft.getWindow().getGuiScaledHeight(),
         (float)(minecraft.getWindow().getWidth() / minecraft.getWindow().getGuiScale()),
         (float)(minecraft.getWindow().getHeight() / minecraft.getWindow().getGuiScale()),
         this.tuning.effectiveValues(profile),
         profile
      );
      for (int side = 0; side < com.victoryfirestudios.realisticnightvision.Bridge.SIDES; side++) {
         com.victoryfirestudios.realisticnightvision.Tubes.Area thermal = com.victoryfirestudios.realisticnightvision.Tubes.thermalArea(bridge, side);
         boolean clipOn = com.victoryfirestudios.realisticnightvision.ClipOn.hasClipOn(bridge, side);
         if (thermal == null && !clipOn) {
            continue;
         }
         float maskX = com.victoryfirestudios.realisticnightvision.Bridge.circleX(bridge, side);
         int i = clipOnFieldCount;
         CLIP_ON_FIELDS[i][0] = bounds.x() + maskX / 328.0F * bounds.width();
         CLIP_ON_FIELDS[i][1] = bounds.y() + NightVisionOverlayProfile.OPTICAL_CENTER_Y / 328.0F * bounds.height();
         CLIP_ON_FIELDS[i][2] = com.victoryfirestudios.realisticnightvision.ClipOn.mode(bridge, side);
         if (thermal != null) {
            float radius = thermal.radius() / 328.0F * bounds.height();
            CLIP_ON_FIELDS[i][3] = radius * THERMAL_WIDTH_OF_CIRCLE;
            CLIP_ON_FIELDS[i][4] = radius * THERMAL_WIDTH_OF_CIRCLE * THERMAL_ASPECT;
            FIELD_THERMAL[i] = true;
         } else {
            CLIP_ON_FIELDS[i][3] = CLIP_ON_HALF;
            CLIP_ON_FIELDS[i][4] = CLIP_ON_HALF;
         }
         clipOnFieldCount++;
      }
      return clipOnFieldCount;
   }

   /**
    * Where each fitted clip-on shows its field: in the tube circle of its optic pod (the overlay's own mask placement,
    * so it follows the tube image exactly). Returns how many fields.
    */
   private int updateClipOnFields(ItemStack goggles) {
      clipOnFieldCount = 0;
      fusionField = false;
      java.util.Arrays.fill(FIELD_THERMAL, false);
      NightVisionGoggleType type = NightVisionGoggleType.fromStack(goggles);
      if (type == NightVisionGoggleType.NVG_BRIDGE) {
         return this.updateBridgeFields(goggles);
      }
      if (type == null || !type.isFusion() && !com.victoryfirestudios.realisticnightvision.ClipOn.hasAny(goggles)) {
         return 0;
      }
      NightVisionOverlayProfile profile = type.overlayProfile();
      Minecraft minecraft = Minecraft.getInstance();
      RealisticNightVisionClient.MaskBounds bounds = shaderMaskBounds(
         minecraft.getWindow().getGuiScaledWidth(),
         minecraft.getWindow().getGuiScaledHeight(),
         (float)(minecraft.getWindow().getWidth() / minecraft.getWindow().getGuiScale()),
         (float)(minecraft.getWindow().getHeight() / minecraft.getWindow().getGuiScale()),
         this.tuning.effectiveValues(profile),
         profile
      );
      if (type.isFusion()) {
         // Built-in thermal imager between the tubes: one rectangular field in the centre.
         CLIP_ON_FIELDS[0][0] = bounds.x() + profile.clipOnFieldX(1) / 328.0F * bounds.width();
         CLIP_ON_FIELDS[0][1] = bounds.y() + NightVisionOverlayProfile.OPTICAL_CENTER_Y / 328.0F * bounds.height();
         CLIP_ON_FIELDS[0][2] = com.victoryfirestudios.realisticnightvision.ClipOn.mode(goggles, 0);
         CLIP_ON_FIELDS[0][3] = FUSION_HALF_WIDTH;
         CLIP_ON_FIELDS[0][4] = FUSION_HALF_HEIGHT;
         clipOnFieldCount = 1;
         fusionField = true;
         return 1;
      }
      for (int slot = 0; slot < profile.clipOnSlots(); slot++) {
         if (!com.victoryfirestudios.realisticnightvision.ClipOn.hasClipOn(goggles, slot)) {
            continue;
         }
         float x = bounds.x() + profile.clipOnFieldX(slot) / 328.0F * bounds.width();
         float y = bounds.y() + NightVisionOverlayProfile.OPTICAL_CENTER_Y / 328.0F * bounds.height();
         boolean shared = false;
         for (int i = 0; i < clipOnFieldCount; i++) {
            shared |= Math.abs(CLIP_ON_FIELDS[i][0] - x) < 0.002F;
         }
         if (!shared) {
            CLIP_ON_FIELDS[clipOnFieldCount][0] = x;
            CLIP_ON_FIELDS[clipOnFieldCount][1] = y;
            CLIP_ON_FIELDS[clipOnFieldCount][2] = com.victoryfirestudios.realisticnightvision.ClipOn.mode(goggles, slot);
            CLIP_ON_FIELDS[clipOnFieldCount][3] = CLIP_ON_HALF;
            CLIP_ON_FIELDS[clipOnFieldCount][4] = CLIP_ON_HALF;
            clipOnFieldCount++;
         }
      }
      return clipOnFieldCount;
   }

   public static void preparePostPass(EffectInstance pass) {
      RealisticNightVisionClient client = instance;
      if (client != null) {
         client.prepareActivePostPass(pass);
      }
   }

   private void prepareActivePostPass(EffectInstance pass) {
      if ("realisticnightvision:flashlight".equals(pass.getName())) {
         com.victoryfirestudios.realisticnightvision.client.Flashlight.apply(pass);
      } else if ("realisticnightvision:night_vision_focus".equals(pass.getName())) {
         DarknessVolume.applyFocus(pass);
         this.applyVisibleBox(pass, 10.0F);
      } else if ("realisticnightvision:night_vision_brightness".equals(pass.getName())) {
         // Afterglow (temporary burn-in after bright light): lingers ~6 s on the lowest grade tubes, down to ~1 s on the best.
         setFloat(pass, "speed", com.victoryfirestudios.realisticnightvision.WorldNvgQuality.client().has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.AFTERGLOW) ? afterglowRate(this.activeGoggles) : 1000.0F);
      } else if ("realisticnightvision:night_vision_abc".equals(pass.getName())) {
         // Each tube's automatic brightness control measures its own part of the view.
         this.applyTubeAreas(pass, false);
      } else if ("realisticnightvision:night_vision_darkness".equals(pass.getName())) {
         DarknessVolume.apply(pass);
         this.applyHiddenBox(pass);
      } else if ("realisticnightvision:night_vision".equals(pass.getName())) {
         this.applyVisibleBox(pass, 3.0F);
         // The light around the player changes once per tick: follow it every frame, so the image never steps.
         long now = System.nanoTime();
         float seconds = this.shownAmbientNanos == 0L ? 1.0F : (now - this.shownAmbientNanos) / 1.0E9F;
         this.shownAmbientNanos = now;
         if (seconds > 0.5F) {
            this.shownAmbientLight = this.smoothedAmbientLight;
            this.shownAmbientIllumination = this.smoothedAmbientIllumination;
         } else {
            this.shownAmbientLight += (this.smoothedAmbientLight - this.shownAmbientLight) * (1.0F - (float)Math.exp(-seconds / 0.3F));
            this.shownAmbientIllumination += (this.smoothedAmbientIllumination - this.shownAmbientIllumination) * (1.0F - (float)Math.exp(-seconds / 0.6F));
         }
         applyMainPass(pass, this.shownAmbientLight, this.shownAmbientIllumination);
         // The world's image quality.
         com.victoryfirestudios.realisticnightvision.NvgQuality quality = com.victoryfirestudios.realisticnightvision.WorldNvgQuality.client();
         setFloat(pass, "NoiseLevel", quality.noise());
         setFloat(pass, "SparkleLevel", quality.has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.SPARKLES) ? 1.0F : 0.0F);
         setFloat(pass, "LocalContrastLevel", quality.has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.CONTRAST) ? 1.0F : 0.0F);
         setFloat(pass, "LaserGlowLevel", quality.has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.LASER_GLOW) ? 1.0F : 0.0F);
         // Distance of each pixel (high-gain tubes' contrast in the distance).
         DarknessVolume.applySceneDepth(pass);
         // A thermal monocular's image: how warm the surroundings are (time of day, biome), as the thermal scope.
         setFloat(pass, "ThermalEnvironment", ThermalScope.environmentWarmthNow());
         // Green or white phosphor, from the goggles being worn.
         Uniform phosphorColor = pass.getUniform("phosphorColor");
         if (phosphorColor != null) {
            phosphorColor.set(this.activePhosphor.red(), this.activePhosphor.green(), this.activePhosphor.blue());
         }
         Uniform phosphorHighlight = pass.getUniform("phosphorHighlight");
         if (phosphorHighlight != null) {
            float[] highlight = this.activePhosphor.highlight();
            phosphorHighlight.set(highlight[0], highlight[1], highlight[2]);
         }
         setFloat(pass, "phosphorGain", this.activePhosphor.gain());
         // Each tube's part of the view, in its own phosphor colour (black where no tube is fitted).
         this.applyTubeAreas(pass);
         setFloat(pass, "shaderPackActive", ShaderPackCompat.isShaderPackInUse() ? 1.0F : 0.0F);
         // Clip-on imager: thermal outlines in a circle at the centre of the view.
         int heatMask = com.victoryfirestudios.realisticnightvision.client.HeatMask.textureId();
         if (heatMask >= 0) {
            pass.setSampler("HeatMaskSampler", () -> heatMask);
         }
         boolean surface = heatMask >= 0 && com.victoryfirestudios.realisticnightvision.client.ThermalSurface.ready(false);
         if (surface) {
            pass.setSampler("SurfaceSampler", () -> com.victoryfirestudios.realisticnightvision.client.ThermalSurface.colour(false));
            int handDepth = Minecraft.getInstance().getMainRenderTarget().getDepthTextureId();
            pass.setSampler("HandDepthSampler", () -> handDepth);
         }
         setFloat(pass, "SurfaceReady", surface ? 1.0F : 0.0F);
         setFloat(pass, "ClipOnActive", heatMask >= 0 ? 1.0F : 0.0F);
         // Each clip-on's field: x, y, on, mode.
         for (int i = 0; i < com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS; i++) {
            boolean on = heatMask >= 0 && i < clipOnFieldCount;
            setFloat4(pass, "ClipOnField" + i, on ? CLIP_ON_FIELDS[i][0] : 0.5F, on ? CLIP_ON_FIELDS[i][1] : 0.5F, on ? 1.0F : 0.0F,
               on ? CLIP_ON_FIELDS[i][2] : 0.0F);
            setFloat4(pass, "ClipOnSize" + i, on ? CLIP_ON_FIELDS[i][3] : CLIP_ON_HALF, on ? CLIP_ON_FIELDS[i][4] : CLIP_ON_HALF,
               on && fusionField ? 1.0F : 0.0F, on && FIELD_THERMAL[i] ? 1.0F : 0.0F);
         }
         // Fusion goggles: compass heading (degrees, 0 = north, clockwise).
         net.minecraft.client.player.LocalPlayer headingPlayer = Minecraft.getInstance().player;
         float heading = headingPlayer == null ? 0.0F : net.minecraft.util.Mth.positiveModulo(headingPlayer.getYRot() + 180.0F, 360.0F);
         setFloat(pass, "FusionHeading", heading);
         setFloat(pass, "FusionCompass", com.victoryfirestudios.realisticnightvision.ClipOn.compassShown(this.activeGoggles) ? 1.0F : 0.0F);
         // The ENVG-B shows a heading tape instead of the F-PANO's round compass.
         setFloat(pass, "FusionCompassStyle", NightVisionGoggleType.fromStack(this.activeGoggles) == NightVisionGoggleType.ENVG_B ? 1.0F : 0.0F);
         // Blemishes burnt into these goggles' tube.
         int blemishTexture = com.victoryfirestudios.realisticnightvision.client.BlemishTracker.textureId();
         pass.setSampler("BlemishSampler", () -> blemishTexture);
         setFloat(pass, "BlemishCount", quality.has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.BLEMISHES) ? com.victoryfirestudios.realisticnightvision.client.BlemishTracker.count() : 0.0F);
         pass.markDirty();
      } else if ("realisticnightvision:night_vision_overlay".equals(pass.getName())) {
         NightVisionTuning.Values effectiveValues = this.tuning.effectiveValues(this.activeOverlayProfile);
         Minecraft minecraft = Minecraft.getInstance();
         RealisticNightVisionClient.ShaderUniformStatus status = applyOverlayPass(
            pass,
            this.activeOverlayProfile,
            effectiveValues,
            minecraft.getWindow().getGuiScaledWidth(),
            minecraft.getWindow().getGuiScaledHeight(),
            (float)(minecraft.getWindow().getWidth() / minecraft.getWindow().getGuiScale()),
            (float)(minecraft.getWindow().getHeight() / minecraft.getWindow().getGuiScale())
         );
         this.lastOverlayPassFound = status.passFound();
         this.lastShaderMaskBoundsUniformFound = status.shaderMaskBoundsUniformFound();
         this.lastOverlayBoundsUniformFound = status.overlayBoundsUniformFound();
         this.lastSentShaderValues = effectiveValues;
         if (!this.debugLoggedOnce) {
            this.debugLoggedOnce = true;
            PostChain effect = minecraft.gameRenderer.currentEffect();
            RealisticNightVision.LOGGER
               .info(
                  "[RNV] Shader debug: postChain={}, overlayPassFound={}, maskBoundsUniform={}, overlayBoundsUniform={}, overlaySampler={}, effectiveScale={}, effectiveOffsetX={}, effectiveOffsetY={}, maskMode={}",
                  new Object[]{
                     effect != null ? effect.getName() : "none",
                     status.passFound(),
                     status.shaderMaskBoundsUniformFound(),
                     status.overlayBoundsUniformFound(),
                     this.activeOverlayProfile != null ? this.activeOverlayProfile.overlayTexture() : "none",
                     NightVisionTuning.format(effectiveValues.shaderMaskScale()),
                     NightVisionTuning.format(effectiveValues.shaderMaskOffsetX()),
                     NightVisionTuning.format(effectiveValues.shaderMaskOffsetY()),
                     this.activeOverlayProfile != null ? NightVisionTuning.format(this.activeOverlayProfile.maskMode()) : "none"
                  }
               );
         }
      }
   }

   /**
    * Afterglow fade rate (per second) for the fitted tubes; 95 % gone after 3 / rate seconds. By figure of merit (~6 s
    * on the lowest grade tubes, ~1 s on the best), except Gen 2+ and OMNI IX and better tubes, which have none.
    */
   private static float afterglowRate(ItemStack goggles) {
      float sum = 0.0F;
      int count = 0;
      for (int slot = 0; slot < com.victoryfirestudios.realisticnightvision.Tubes.slots(goggles); slot++) {
         if (com.victoryfirestudios.realisticnightvision.Tubes.hasTube(goggles, slot)) {
            sum += afterglowSeconds(com.victoryfirestudios.realisticnightvision.TubeSpecs.of(com.victoryfirestudios.realisticnightvision.Tubes.fitted(goggles, slot)));
            count++;
         }
      }
      if (count == 0) {
         return 1.5F;
      }
      float seconds = sum / count;
      // No afterglow: the history follows the image at once.
      return seconds <= 0.0F ? 1000.0F : 3.0F / seconds;
   }

   /** How long a tube's afterglow lingers (seconds; 0 = none). */
   private static float afterglowSeconds(com.victoryfirestudios.realisticnightvision.TubeSpecs specs) {
      if (specs.grade() >= 0) {
         com.victoryfirestudios.realisticnightvision.TubeGrade grade = com.victoryfirestudios.realisticnightvision.TubeGrade.byIndex(specs.grade());
         if (grade == com.victoryfirestudios.realisticnightvision.TubeGrade.GEN_2_PLUS
            || grade.ordinal() >= com.victoryfirestudios.realisticnightvision.TubeGrade.OMNI_IX.ordinal()) {
            return 0.0F;
         }
      }
      float quality = net.minecraft.util.Mth.clamp((specs.fom() - 600.0F) / 2400.0F, 0.0F, 1.0F);
      return 6.0F - 5.0F * quality;
   }
   /**
    * The part of the screen the goggles' view takes up at most (the overlay masks' extent plus a margin, in mask
    * pixels): the costly passes skip the rest, which the overlay covers with the plain scene anyway.
    */
   private void applyVisibleBox(EffectInstance pass, float margin) {
      NightVisionOverlayProfile profile = this.activeOverlayProfile;
      Uniform box = pass.getUniform("VisibleBox");
      if (box == null) {
         return;
      }
      if (profile == null) {
         box.set(-1.0F, -1.0F, 2.0F, 2.0F);
         return;
      }
      float[] bounds = maskBounds(profile);
      int mode = Math.round(profile.maskMode());
      float left = mode <= 1 ? 145.0F : mode == 2 ? 141.0F : mode == 3 ? 136.0F : 118.0F;
      float right = mode <= 1 ? 183.0F : mode == 2 ? 187.0F : mode == 3 ? 191.0F : 210.0F;
      // Vertically the masks are 40 high around the tubes' centre (Tubes.CENTRE_Y).
      box.set(bounds[0] + (left - margin) / 328.0F * bounds[2], bounds[1] + (150.0F - margin) / 328.0F * bounds[3],
         bounds[0] + (right + margin) / 328.0F * bounds[2], bounds[1] + (191.0F + margin) / 328.0F * bounds[3]);
   }

   /** A part of the screen that is certainly inside the tubes: the plain scene (and its darkness) isn't seen there. */
   private void applyHiddenBox(EffectInstance pass) {
      Uniform box = pass.getUniform("HiddenBox");
      if (box == null) {
         return;
      }
      NightVisionOverlayProfile profile = this.activeOverlayProfile;
      if (profile == null || !nightVisionShown()) {
         box.set(2.0F, 2.0F, -1.0F, -1.0F);
         return;
      }
      float[] bounds = maskBounds(profile);
      int mode = Math.round(profile.maskMode());
      float left = mode <= 1 ? 145.0F : mode == 2 ? 141.0F : mode == 3 ? 136.0F : 118.0F;
      float right = mode <= 1 ? 183.0F : mode == 2 ? 187.0F : mode == 3 ? 191.0F : 210.0F;
      float centre = com.victoryfirestudios.realisticnightvision.Tubes.CENTRE_Y;
      box.set(bounds[0] + (left + 7.0F) / 328.0F * bounds[2], bounds[1] + (centre - 9.0F) / 328.0F * bounds[3],
         bounds[0] + (right - 7.0F) / 328.0F * bounds[2], bounds[1] + (centre + 9.0F) / 328.0F * bounds[3]);
   }

   private static final int MAX_TUBE_AREAS = 4;
   /** One tube for one eye: this much more noise, and this much extra softness (see TubeSpecs.softness, 0..1). */
   private static final float ONE_EYE_NOISE = 2.0F;
   private static final float ONE_EYE_SOFTNESS = 0.3F;

   private void applyTubeAreas(EffectInstance pass) {
      this.applyTubeAreas(pass, true);
   }

   /** The tube parts of the view; {@code full}: also their colours and specs (the gain pass only needs where they are). */
   private void applyTubeAreas(EffectInstance pass, boolean full) {
      ItemStack goggles = this.activeGoggles;
      NightVisionGoggleType type = NightVisionGoggleType.fromStack(goggles);
      java.util.List<com.victoryfirestudios.realisticnightvision.Tubes.Area> areas = com.victoryfirestudios.realisticnightvision.Tubes.areas(goggles);
      float[] bounds = maskBounds(type == null ? null : NightVisionGoggleType.overlayProfile(goggles));
      setFloat4(pass, "TubeBounds", bounds[0], bounds[1], bounds[2], bounds[3]);
      setFloat(pass, "TubeAreaCount", Math.min(areas.size(), MAX_TUBE_AREAS));
      // Panoramic goggles: each tube's image ends at the line between the circles instead of mixing with the next.
      // The lines are drawn on the overlay, which sits a little differently on screen than the mask (the image reaches
      // under the housing): their place on screen, in mask pixels.
      float[] seams = type == null || type == NightVisionGoggleType.NVG_BRIDGE || areas.size() != 3 ? null : com.victoryfirestudios.realisticnightvision.Tubes.seams(type);
      if (seams != null) {
         float[] overlay = overlayBoundsNow(NightVisionGoggleType.overlayProfile(goggles));
         for (int i = 0; i < seams.length; i++) {
            seams[i] = (overlay[0] + seams[i] / 328.0F * overlay[2] - bounds[0]) / bounds[2] * 328.0F;
         }
      }
      setFloat4(pass, "TubeSeams", seams == null ? 0.0F : seams[0], seams == null ? 0.0F : seams[1], seams == null ? 0.0F : 1.0F, 0.0F);
      // A single tube seen with one eye only (a monocular, or binoculars with one tube left): the brain can't average two
      // images, so it looks noticeably noisier and a little softer than two tubes. The PVS-7 shows its one tube to both
      // eyes, so it doesn't count.
      java.util.Set<Integer> tubesSeen = new java.util.HashSet<>();
      for (com.victoryfirestudios.realisticnightvision.Tubes.Area area : areas) {
         if (!area.isThermal()) {
            for (int slot : area.tubes()) {
               tubesSeen.add(slot);
            }
         }
      }
      boolean oneEye = tubesSeen.size() == 1 && type != null && type.base() != NightVisionGoggleType.PVS_7_BINOCULAR;
      boolean softnessOn = com.victoryfirestudios.realisticnightvision.WorldNvgQuality.client().has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.SOFTNESS);
      for (int i = 0; i < MAX_TUBE_AREAS; i++) {
         if (i >= areas.size()) {
            setFloat4(pass, "TubeArea" + i, 0.0F, 0.0F, 0.0F, 0.0F);
            continue;
         }
         com.victoryfirestudios.realisticnightvision.Tubes.Area area = areas.get(i);
         // Tubes sharing a part of the view (the inner pano tubes) mix their colours there.
         float[] shadow = new float[4];
         float[] highlight = new float[3];
         // The tubes' specs: noise, gain, softness, halo (mm).
         float[] spec = new float[4];
         for (int slot : area.tubes()) {
            ItemStack tube = com.victoryfirestudios.realisticnightvision.Tubes.fitted(goggles, slot);
            NightVisionGoggleType.Phosphor phosphor = com.victoryfirestudios.realisticnightvision.Tubes.phosphor(tube);
            if (phosphor == null) {
               continue;
            }
            com.victoryfirestudios.realisticnightvision.TubeSpecs specs = com.victoryfirestudios.realisticnightvision.TubeSpecs.of(tube);
            spec[0] += specs.noiseScale() / area.tubes().length;
            spec[1] += specs.gainScale() / area.tubes().length;
            spec[2] += com.victoryfirestudios.realisticnightvision.WorldNvgQuality.client().has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.SOFTNESS) ? specs.softness() / area.tubes().length : 0.0F;
            spec[3] += com.victoryfirestudios.realisticnightvision.WorldNvgQuality.client().has(com.victoryfirestudios.realisticnightvision.NvgQuality.Feature.HALO) ? specs.halo() / area.tubes().length : 0.0F;
            float[] tint = phosphor.highlight();
            shadow[0] += phosphor.red() / area.tubes().length;
            shadow[1] += phosphor.green() / area.tubes().length;
            shadow[2] += phosphor.blue() / area.tubes().length;
            shadow[3] += phosphor.gain() / area.tubes().length;
            for (int c = 0; c < 3; c++) {
               highlight[c] += tint[c] / area.tubes().length;
            }
         }
         // A thermal monocular's circle (bridge mount): -1, no tube image there (its display is drawn on its own, and
         // lies over a night vision circle where they overlap). Black while the eyes look into switched-off goggles.
         if (oneEye && area.lit() && !area.isThermal()) {
            spec[0] = Math.min(spec[0] * ONE_EYE_NOISE, 4.0F);
            spec[2] = softnessOn ? Math.min(spec[2] + ONE_EYE_SOFTNESS, 1.2F) : spec[2];
         }
         float lit = area.isThermal() ?(this.eyesBlocked ? 0.0F : -1.0F) : (area.lit() && !this.eyesBlocked ? 1.0F : 0.0F);
         setFloat4(pass, "TubeArea" + i, area.x(), area.y(), area.radius(), lit);
         if (!full) {
            continue;
         }
         setFloat4(pass, "TubeShadow" + i, shadow[0], shadow[1], shadow[2], shadow[3]);
         setFloat4(pass, "TubeHighlight" + i, highlight[0], highlight[1], highlight[2], 0.0F);
         setFloat4(pass, "TubeSpec" + i, spec[0], spec[1], spec[2], spec[3]);
      }
   }

   /** The overlay mask's place on screen now (x, y, width, height; fractions of the screen) for these goggles. */
   public static float[] maskBounds(@Nullable NightVisionOverlayProfile profile) {
      RealisticNightVisionClient client = instance;
      if (client == null || profile == null) {
         return new float[]{0.0F, 0.0F, 1.0F, 1.0F};
      }
      Minecraft minecraft = Minecraft.getInstance();
      RealisticNightVisionClient.MaskBounds bounds = shaderMaskBounds(
         minecraft.getWindow().getGuiScaledWidth(),
         minecraft.getWindow().getGuiScaledHeight(),
         (float)(minecraft.getWindow().getWidth() / minecraft.getWindow().getGuiScale()),
         (float)(minecraft.getWindow().getHeight() / minecraft.getWindow().getGuiScale()),
         client.tuning.effectiveValues(profile),
         profile
      );
      return new float[]{bounds.x(), bounds.y(), bounds.width(), bounds.height()};
   }

   /** The goggle overlay's place on screen now (x, y, width, height; fractions of the screen) for these goggles. */
   private static float[] overlayBoundsNow(@Nullable NightVisionOverlayProfile profile) {
      RealisticNightVisionClient client = instance;
      if (client == null || profile == null) {
         return new float[]{0.0F, 0.0F, 1.0F, 1.0F};
      }
      Minecraft minecraft = Minecraft.getInstance();
      RealisticNightVisionClient.MaskBounds bounds = overlayBounds(
         minecraft.getWindow().getGuiScaledWidth(),
         minecraft.getWindow().getGuiScaledHeight(),
         (float)(minecraft.getWindow().getWidth() / minecraft.getWindow().getGuiScale()),
         (float)(minecraft.getWindow().getHeight() / minecraft.getWindow().getGuiScale()),
         client.tuning.effectiveValues(profile),
         profile
      );
      return new float[]{bounds.x(), bounds.y(), bounds.width(), bounds.height()};
   }

   /** The goggles stack giving night vision (same order as {@link #findActiveGoggle}); empty for none. */
   private static ItemStack findActiveGoggleStack(LocalPlayer player, boolean allowHandFallback) {
      ItemStack[] candidates = allowHandFallback
         ? new ItemStack[]{NightVisionGoggleSlot.slotStack(player), player.getItemBySlot(EquipmentSlot.HEAD), player.getMainHandItem(), player.getOffhandItem()}
         : new ItemStack[]{NightVisionGoggleSlot.slotStack(player), player.getItemBySlot(EquipmentSlot.HEAD)};
      for (ItemStack candidate : candidates) {
         if (NightVisionGoggleSlot.isValidStack(candidate)) {
            return candidate;
         }
      }
      return ItemStack.EMPTY;
   }

   @Nullable
   private static NightVisionGoggleType findActiveGoggle(LocalPlayer player, boolean allowHandFallback) {
      ItemStack customSlot = NightVisionGoggleSlot.slotStack(player);
      return NightVisionGoggleSlot.findActiveGoggle(
         customSlot, player.getItemBySlot(EquipmentSlot.HEAD), player.getMainHandItem(), player.getOffhandItem(), allowHandFallback
      );
   }

   static void applyMainPass(@Nullable EffectInstance mainPass, float ambientLight, float ambientIllumination) {
      if (mainPass != null) {
         setFloat(mainPass, "ambientLight", ambientLight);
         setFloat(mainPass, "ambientIllumination", ambientIllumination);
         setFloat(mainPass, "noiseSeed", noiseSeed());
         mainPass.markDirty();
      }
   }

   /** Night vision noise refreshes ~30 times per second, independent of frame rate; wraps well within float precision. */
   private static float noiseSeed() {
      return (float)((System.nanoTime() / 33_333_333L) % 1_000_000L);
   }

   static void applyOverlayPass(@Nullable EffectInstance overlayPass, @Nullable NightVisionOverlayProfile overlayProfile) {
      applyOverlayPass(overlayPass, overlayProfile, NightVisionTuning.defaults().effectiveValues(overlayProfile));
   }

   static RealisticNightVisionClient.ShaderUniformStatus applyOverlayPass(
      @Nullable EffectInstance overlayPass, @Nullable NightVisionOverlayProfile overlayProfile, NightVisionTuning.Values values
   ) {
      return applyOverlayPass(overlayPass, overlayProfile, values, 1, 1);
   }

   static RealisticNightVisionClient.ShaderUniformStatus applyOverlayPass(
      @Nullable EffectInstance overlayPass,
      @Nullable NightVisionOverlayProfile overlayProfile,
      NightVisionTuning.Values values,
      int screenWidth,
      int screenHeight
   ) {
      return applyOverlayPass(overlayPass, overlayProfile, values, screenWidth, screenHeight, screenWidth, screenHeight);
   }

   private static RealisticNightVisionClient.ShaderUniformStatus applyOverlayPass(
      @Nullable EffectInstance overlayPass,
      @Nullable NightVisionOverlayProfile overlayProfile,
      NightVisionTuning.Values values,
      int screenWidth,
      int screenHeight,
      float viewportWidth,
      float viewportHeight
   ) {
      if (overlayPass == null) {
         return new RealisticNightVisionClient.ShaderUniformStatus(false, false, false);
      } else {
         setFloat(overlayPass, "maskMode", overlayProfile != null ? overlayProfile.maskMode() : 0.0F);
         RealisticNightVisionClient.MaskBounds maskBounds = shaderMaskBounds(screenWidth, screenHeight, viewportWidth, viewportHeight, values, overlayProfile);
         boolean maskBoundsFound = setFloat4(overlayPass, "shaderMaskBounds", maskBounds.x(), maskBounds.y(), maskBounds.width(), maskBounds.height());
         RealisticNightVisionClient.MaskBounds overlayBounds = overlayBounds(screenWidth, screenHeight, viewportWidth, viewportHeight, values, overlayProfile);
         boolean overlayBoundsFound = setFloat4(
            overlayPass, "overlayBounds", overlayBounds.x(), overlayBounds.y(), overlayBounds.width(), overlayBounds.height()
         );
         if (overlayProfile != null) {
            AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(overlayProfile.overlayTexture());
            overlayPass.setSampler("OverlaySampler", texture::getId);
         }

         overlayPass.markDirty();
         return new RealisticNightVisionClient.ShaderUniformStatus(true, maskBoundsFound, overlayBoundsFound);
      }
   }

   static float overlayVisualScale() {
      return 2.2780015F;
   }

   static RealisticNightVisionClient.MaskBounds shaderMaskBounds(int screenWidth, int screenHeight, NightVisionTuning.Values values) {
      return shaderMaskBounds(screenWidth, screenHeight, screenWidth, screenHeight, values, NightVisionOverlayProfile.MONOCULAR);
   }

   static RealisticNightVisionClient.MaskBounds shaderMaskBounds(
      int screenWidth,
      int screenHeight,
      float viewportWidth,
      float viewportHeight,
      NightVisionTuning.Values values,
      @Nullable NightVisionOverlayProfile profile
   ) {
      NightVisionOverlayProfile geometry = profile != null ? profile : NightVisionOverlayProfile.MONOCULAR;
      float size = Math.max(viewportWidth, viewportHeight) * values.shaderMaskScale();
      float width = size * geometry.maskWidthScale();
      float height = size * geometry.maskHeightScale();
      return opticalBounds(
         screenWidth,
         screenHeight,
         viewportWidth,
         viewportHeight,
         width,
         height,
         geometry.maskCenterX(),
         values.overlayOffsetX() + values.shaderMaskOffsetX() * width / 328.0F,
         values.overlayOffsetY() + values.shaderMaskOffsetY() * height / 328.0F
      );
   }

   static RealisticNightVisionClient.MaskBounds overlayBounds(int screenWidth, int screenHeight, NightVisionTuning.Values values) {
      return overlayBounds(screenWidth, screenHeight, screenWidth, screenHeight, values, NightVisionOverlayProfile.MONOCULAR);
   }

   static RealisticNightVisionClient.MaskBounds overlayBounds(
      int screenWidth,
      int screenHeight,
      float viewportWidth,
      float viewportHeight,
      NightVisionTuning.Values values,
      @Nullable NightVisionOverlayProfile profile
   ) {
      NightVisionOverlayProfile geometry = profile != null ? profile : NightVisionOverlayProfile.MONOCULAR;
      float size = Math.max(viewportWidth, viewportHeight) * values.overlayScale();
      return opticalBounds(
         screenWidth, screenHeight, viewportWidth, viewportHeight, size, size, geometry.overlayCenterX(), values.overlayOffsetX(), values.overlayOffsetY()
      );
   }

   private static RealisticNightVisionClient.MaskBounds opticalBounds(
      int screenWidth,
      int screenHeight,
      float viewportWidth,
      float viewportHeight,
      float width,
      float height,
      float textureCenterX,
      float offsetX,
      float offsetY
   ) {
      if (screenWidth > 0
         && screenHeight > 0
         && Float.isFinite(viewportWidth)
         && Float.isFinite(viewportHeight)
         && !(viewportWidth <= 0.0F)
         && !(viewportHeight <= 0.0F)) {
         float centerX = crosshairCenter(screenWidth) + offsetX;
         float centerY = viewportHeight - crosshairCenter(screenHeight) - offsetY;
         return new RealisticNightVisionClient.MaskBounds(
            (centerX - textureCenterX * width / 328.0F) / viewportWidth,
            (centerY - 170.5F * height / 328.0F) / viewportHeight,
            width / viewportWidth,
            height / viewportHeight
         );
      } else {
         return new RealisticNightVisionClient.MaskBounds(0.0F, 0.0F, 1.0F, 1.0F);
      }
   }

   static float crosshairCenter(int guiSize) {
      return (guiSize - 15) / 2 + 7.5F;
   }

   static RealisticNightVisionClient.OverlayRectangle overlayRectangle(int screenWidth, int screenHeight, NightVisionTuning.Values values) {
      float size = overlaySquareSize(screenWidth, screenHeight, values);
      return new RealisticNightVisionClient.OverlayRectangle(overlayX(screenWidth, size, values), overlayY(screenHeight, size, values), size);
   }

   static float overlaySquareSize(int screenWidth, int screenHeight) {
      return overlaySquareSize(screenWidth, screenHeight, NightVisionTuning.defaults().globalValues());
   }

   static float overlaySquareSize(int screenWidth, int screenHeight, NightVisionTuning.Values values) {
      return Math.max(screenWidth, screenHeight) * values.overlayScale();
   }

   static float overlayX(int screenWidth, float overlaySize) {
      return overlayX(screenWidth, overlaySize, NightVisionTuning.defaults().globalValues());
   }

   static float overlayX(int screenWidth, float overlaySize, NightVisionTuning.Values values) {
      return crosshairCenter(screenWidth) - NightVisionOverlayProfile.MONOCULAR.overlayCenterX() * overlaySize / 328.0F + values.overlayOffsetX();
   }

   static float overlayY(int screenHeight, float overlaySize) {
      return overlayY(screenHeight, overlaySize, NightVisionTuning.defaults().globalValues());
   }

   static float overlayY(int screenHeight, float overlaySize, NightVisionTuning.Values values) {
      return screenHeight - crosshairCenter(screenHeight) - 170.5F * overlaySize / 328.0F - values.overlayOffsetY();
   }

   private void applyTuningNow() {
      this.debugLoggedOnce = false;
   }

   private String debugTuningState() {
      Minecraft minecraft = Minecraft.getInstance();
      PostChain effect = minecraft.gameRenderer.currentEffect();
      NightVisionTuningProfile profile = NightVisionTuningProfile.fromOverlayProfile(this.activeOverlayProfile);
      NightVisionTuning.Values effectiveValues = this.tuning.effectiveValues(this.activeOverlayProfile);
      String effectName = effect != null ? effect.getName() : "none";
      String profileName = profile != null ? profile.displayName() : "none";
      String jar = RealisticNightVision.class.getProtectionDomain().getCodeSource() != null
         ? RealisticNightVision.class.getProtectionDomain().getCodeSource().getLocation().getPath()
         : "unknown";
      return "activeProfile="
         + profileName
         + ", activeEffect="
         + effectName
         + ", effectActive="
         + hasEffectNow()
         + ", overlayPass="
         + this.lastOverlayPassFound
         + ", shaderMaskBoundsUniform="
         + this.lastShaderMaskBoundsUniformFound
         + ", overlayBoundsUniform="
         + this.lastOverlayBoundsUniformFound
         + ", overlayTexture="
         + (this.activeOverlayProfile != null ? this.activeOverlayProfile.overlayTexture() : "none")
         + ", maskMode="
         + (this.activeOverlayProfile != null ? NightVisionTuning.format(this.activeOverlayProfile.maskMode()) : "none")
         + ", globalShader="
         + describeShader(this.tuning.globalValues())
         + ", profileOverride="
         + (profile != null ? this.tuning.describeProfileOverride(profile) : "none")
         + ", effectiveShader="
         + describeShader(effectiveValues)
         + ", lastSentShader="
         + describeShader(this.lastSentShaderValues)
         + ", modSource="
         + jar;
   }

   private String refreshNightVisionEffect() {
      if (!hasEffectNow()) {
         return "no active RNV post effect";
      } else {
         this.effectLoadState.resetFailure();
         if (!this.loadNightVisionEffect(RealisticNightVisionAssets.nightVisionEffect(this.activeOverlayProfile))) {
            this.loadedEffectProfile = null;
            return "failed to reload active post chain; see log for shader load error";
         } else {
            this.loadedEffectProfile = this.activeOverlayProfile;
            this.debugLoggedOnce = false;
            return "reloaded active post chain";
         }
      }
   }

   private boolean loadNightVisionEffect(ResourceLocation effect) {
      if (!this.effectLoadState.shouldAttemptLoad(effect)) {
         if (hasEffectNow()) {
            toggle(false);
         }

         return false;
      } else {
         toggle(true, effect);
         if (hasEffectNow(effect)) {
            this.effectLoadState.recordSuccess(effect);
            this.debugLoggedOnce = false;
            return true;
         } else {
            toggle(false);
            this.effectLoadState.recordFailure(effect);
            RealisticNightVision.LOGGER
               .warn("[RNV] Night vision post effect '{}' failed to activate; suppressing retries until the effect changes or resources reload", effect);
            return false;
         }
      }
   }

   static void toggle(boolean on) {
      toggle(on, RealisticNightVisionAssets.nightVisionEffect());
   }

   static void toggle(boolean on, ResourceLocation effect) {
      if (on) {
         GameRenderer gameRenderer = Minecraft.getInstance().gameRenderer;
         gameRenderer.shutdownEffect();
         ((GameRendererInvoker)gameRenderer).realisticnightvision$loadEffect(effect);
      } else {
         Minecraft.getInstance().gameRenderer.shutdownEffect();
      }
   }

   /** Whether a night vision view is shown now (not just the darkness or the weapon light pass). */
   static boolean nightVisionShown() {
      return hasEffectNow() && !hasEffectNow(ENVIRONMENT_DARKNESS_EFFECT) && !hasEffectNow(FLASHLIGHT_EFFECT);
   }

   static boolean hasEffectNow() {
      PostChain effect = Minecraft.getInstance().gameRenderer.currentEffect();
      return effect == null ? false : effect.getName().startsWith("realisticnightvision");
   }

   private static boolean hasEffectNow(ResourceLocation expectedEffect) {
      PostChain effect = Minecraft.getInstance().gameRenderer.currentEffect();
      return effect == null ? false : expectedEffect.toString().equals(effect.getName());
   }

   private static void sendFeedback(CommandSourceStack source, String message) {
      source.sendSuccess(() -> Component.literal(message), false);
   }

   private static boolean setFloat(EffectInstance effect, String name, float value) {
      Uniform uniform = effect.getUniform(name);
      if (uniform != null) {
         uniform.set(value);
         return true;
      } else {
         RealisticNightVision.LOGGER.warn("Night vision shader uniform '{}' was not found on pass '{}'", name, effect.getName());
         return false;
      }
   }

   private static boolean setFloat4(EffectInstance effect, String name, float x, float y, float z, float w) {
      Uniform uniform = effect.getUniform(name);
      if (uniform != null) {
         uniform.set(x, y, z, w);
         return true;
      } else {
         RealisticNightVision.LOGGER.warn("Night vision shader uniform '{}' was not found on pass '{}'", name, effect.getName());
         return false;
      }
   }

   private static String describeShader(NightVisionTuning.Values values) {
      return "scale/x/y="
         + NightVisionTuning.format(values.shaderMaskScale())
         + "/"
         + NightVisionTuning.format(values.shaderMaskOffsetX())
         + "/"
         + NightVisionTuning.format(values.shaderMaskOffsetY());
   }

   private record GoggleModelContext(String itemId, ModelResourceLocation inventoryModelLocation, ModelResourceLocation runtimeModelLocation) {
      static RealisticNightVisionClient.GoggleModelContext create(String itemId) {
         ResourceLocation itemModel = ResourceLocation.fromNamespaceAndPath("realisticnightvision", itemId);
         ResourceLocation runtimeModel = ResourceLocation.fromNamespaceAndPath("realisticnightvision", "item/" + itemId + "_runtime");
         return new RealisticNightVisionClient.GoggleModelContext(
            itemId, new ModelResourceLocation(itemModel, "inventory"), new ModelResourceLocation(runtimeModel, "standalone")
         );
      }
   }

   record MaskBounds(float x, float y, float width, float height) {
   }

   static final class OptiFineWarningGate {
      private boolean warned;

      synchronized boolean claim(boolean warningRequested) {
         if (warningRequested && !this.warned) {
            this.warned = true;
            return true;
         } else {
            return false;
         }
      }
   }

   record OverlayRectangle(float x, float y, float size) {
   }

   record ShaderUniformStatus(boolean passFound, boolean shaderMaskBoundsUniformFound, boolean overlayBoundsUniformFound) {
   }
}
