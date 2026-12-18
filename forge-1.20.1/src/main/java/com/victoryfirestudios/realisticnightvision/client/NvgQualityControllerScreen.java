package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.NvgQuality;
import com.victoryfirestudios.realisticnightvision.WorldNvgQuality;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** The NVG quality controller: what the night vision image shows for everyone, changed live (beside the goggle view). */
public final class NvgQualityControllerScreen extends Screen {
   private static final String KEY = "screen.realisticnightvision.nvg_quality.";
   private static final int LEFT = 8;
   private static final int WIDTH = 132;
   private static final int ROW = 15;
   private static final int GAP = 2;
   private static final int ROWS = 4 + NvgQuality.Feature.values().length;

   private NvgQuality quality = NvgQuality.HIGH;
   private final List<Runnable> refresh = new ArrayList<>();

   private NvgQualityControllerScreen() {
      super(Component.translatable("screen.realisticnightvision.nvg_quality"));
   }

   public static void open() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null) {
         return;
      }
      if (!player.isCreative() || !player.hasPermissions(2) && !minecraft.hasSingleplayerServer()) {
         player.displayClientMessage(Component.translatable(KEY + "denied"), true);
         return;
      }
      minecraft.setScreen(new NvgQualityControllerScreen());
   }

   private int top() {
      return Math.max(28, (this.height - ROWS * (ROW + GAP) + 26) / 2);
   }

   @Override
   protected void init() {
      this.quality = WorldNvgQuality.client();
      this.refresh.clear();
      int y = this.top();
      this.slider(y, Kind.PRESET);
      this.slider(y += ROW + GAP, Kind.BLUR);
      this.slider(y += ROW + GAP, Kind.NOISE);
      for (NvgQuality.Feature feature : NvgQuality.Feature.values()) {
         Button button = this.addRenderableWidget(Button.builder(Component.empty(), pressed -> this.change(this.quality.toggled(feature)))
            .bounds(LEFT, y += ROW + GAP, WIDTH, ROW)
            .tooltip(Tooltip.create(Component.translatable(feature.key() + ".hint"))).build());
         this.refresh.add(() -> button.setMessage(CommonComponents.optionStatus(Component.translatable(feature.key()), this.quality.has(feature))));
      }
      int half = (WIDTH - GAP) / 2;
      y += ROW + GAP;
      this.addRenderableWidget(Button.builder(Component.translatable("screen.realisticnightvision.goggle_settings.reset"),
         pressed -> this.change(NvgQuality.HIGH)).bounds(LEFT, y, half, ROW).build());
      this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), pressed -> this.onClose())
         .bounds(LEFT + half + GAP, y, half, ROW).build());
      this.refresh.forEach(Runnable::run);
   }

   private void slider(int y, Kind kind) {
      Slider slider = this.addRenderableWidget(new Slider(y, kind));
      slider.setTooltip(Tooltip.create(Component.translatable(kind.key + ".hint")));
      this.refresh.add(slider::refresh);
   }

   /** Shows the change at once and sends it to the server, which passes it on to everyone. */
   private void change(NvgQuality changed) {
      if (changed.equals(this.quality)) {
         return;
      }
      this.quality = changed;
      WorldNvgQuality.setClient(changed);
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null) {
         WorldNvgQuality.sendChange(minecraft.getConnection(), changed);
      }
      this.refresh.forEach(Runnable::run);
   }

   private void panel(GuiGraphics graphics) {
      graphics.fill(LEFT - 4, this.top() - 26, LEFT + WIDTH + 4, this.top() + ROWS * (ROW + GAP) + 2, 0xB0101010);
      graphics.drawString(this.font, this.title, LEFT, this.top() - 22, 0xFFFFFF);
      graphics.drawString(this.font, Component.translatable(KEY + "info"), LEFT, this.top() - 11, 0xA0A0A0);
   }

   /** No dark or blurred background: the change is watched in the goggles. */
   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.panel(graphics);
      super.render(graphics, mouseX, mouseY, partialTick);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private enum Kind {
      PRESET("preset"), BLUR("blur"), NOISE("noise");

      final String key;

      Kind(String name) {
         this.key = KEY + name;
      }
   }

   private final class Slider extends AbstractSliderButton {
      private final Kind kind;

      Slider(int y, Kind kind) {
         super(LEFT, y, WIDTH, ROW, Component.empty(), 0.0);
         this.kind = kind;
      }

      void refresh() {
         NvgQuality shown = NvgQualityControllerScreen.this.quality;
         this.value = switch (this.kind) {
            case PRESET -> shown.presetIndex() < 0 ? this.value : shown.presetIndex() / (NvgQuality.PRESET_COUNT - 1.0);
            case BLUR -> shown.blur();
            case NOISE -> shown.noise();
         };
         this.updateMessage();
      }

      @Override
      protected void updateMessage() {
         NvgQuality shown = NvgQualityControllerScreen.this.quality;
         Component value = switch (this.kind) {
            case PRESET -> Component.translatable(KEY + "preset." + (shown.presetIndex() < 0 ? "custom" : shown.presetIndex()));
            case BLUR -> percent(shown.blur());
            case NOISE -> percent(shown.noise());
         };
         this.setMessage(CommonComponents.optionNameValue(Component.translatable(this.kind.key), value));
      }

      private static Component percent(float value) {
         return value <= 0.0F ? CommonComponents.OPTION_OFF : Component.literal(Math.round(value * 100.0F) + "%");
      }

      @Override
      protected void applyValue() {
         NvgQuality shown = NvgQualityControllerScreen.this.quality;
         float steps = Math.round((float)this.value * 20.0F) / 20.0F;
         NvgQualityControllerScreen.this.change(switch (this.kind) {
            case PRESET -> NvgQuality.preset((int)Math.round(this.value * (NvgQuality.PRESET_COUNT - 1)));
            case BLUR -> shown.withBlur(steps);
            case NOISE -> shown.withNoise(steps);
         });
      }
   }
}
