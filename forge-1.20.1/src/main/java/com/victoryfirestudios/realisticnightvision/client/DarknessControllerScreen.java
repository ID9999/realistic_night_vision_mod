package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.WorldDarkness;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The darkness controller: how dark the world gets for everyone, changed live. */
public final class DarknessControllerScreen extends Screen {
   private static final int WIDTH = 220;
   private static final int ROW = 20;
   private static final int GAP = 4;

   private float darkness;
   private float fullLight;
   private Slider darknessSlider;
   private Slider lightSlider;

   private DarknessControllerScreen() {
      super(Component.translatable("screen.realisticnightvision.darkness_controller"));
   }

   public static void open() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null) {
         return;
      }
      boolean allowed = player.isCreative() && (player.hasPermissions(2) || minecraft.hasSingleplayerServer());
      if (!allowed) {
         player.displayClientMessage(Component.translatable("screen.realisticnightvision.darkness_controller.denied"), true);
         return;
      }
      minecraft.setScreen(new DarknessControllerScreen());
   }

   private int top() {
      return (this.height - (4 * ROW + 3 * GAP + 40)) / 2 + 40;
   }

   @Override
   protected void init() {
      this.darkness = WorldDarkness.darkness();
      this.fullLight = WorldDarkness.fullLight();
      int x = (this.width - WIDTH) / 2;
      int y = this.top();
      this.darknessSlider = this.addRenderableWidget(new Slider(x, y, true));
      this.lightSlider = this.addRenderableWidget(new Slider(x, y + ROW + GAP, false));
      int half = (WIDTH - GAP) / 2;
      int rowY = y + 2 * (ROW + GAP) + 8;
      this.addRenderableWidget(Button.builder(Component.translatable("screen.realisticnightvision.goggle_settings.reset"), button -> {
         this.darkness = WorldDarkness.DEFAULT_DARKNESS;
         this.fullLight = WorldDarkness.DEFAULT_FULL_LIGHT;
         this.darknessSlider.refresh();
         this.lightSlider.refresh();
         this.store();
      }).bounds(x, rowY, half, ROW).build());
      this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> this.onClose())
         .bounds(x + half + GAP, rowY, half, ROW).build());
   }

   /** Shows the change at once and sends it to the server, which passes it on to everyone. */
   private void store() {
      WorldDarkness.setClient(this.darkness, this.fullLight);
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null) {
         WorldDarkness.sendChange(minecraft.getConnection(), this.darkness, this.fullLight);
      }
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      graphics.fill((this.width - WIDTH) / 2 - 8, this.top() - 44, (this.width + WIDTH) / 2 + 8, this.top() + 3 * ROW + 2 * GAP + 16, 0xB0101010);
      super.render(graphics, mouseX, mouseY, partialTick);
      int y = this.top();
      graphics.drawCenteredString(this.font, this.title, this.width / 2, y - 36, 0xFFFFFF);
      graphics.drawCenteredString(this.font, Component.translatable("screen.realisticnightvision.darkness_controller.info"), this.width / 2, y - 20, 0xA0A0A0);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private final class Slider extends AbstractSliderButton {
      private final boolean darknessSlider;

      Slider(int x, int y, boolean darknessSlider) {
         super(x, y, WIDTH, ROW, Component.empty(), 0.0);
         this.darknessSlider = darknessSlider;
         this.refresh();
      }

      void refresh() {
         DarknessControllerScreen screen = DarknessControllerScreen.this;
         this.value = this.darknessSlider
            ? screen.darkness
            : (screen.fullLight - WorldDarkness.MIN_FULL_LIGHT) / (WorldDarkness.MAX_FULL_LIGHT - WorldDarkness.MIN_FULL_LIGHT);
         this.updateMessage();
      }

      @Override
      protected void updateMessage() {
         DarknessControllerScreen screen = DarknessControllerScreen.this;
         this.setMessage(this.darknessSlider
            ? Component.translatable("screen.realisticnightvision.darkness_controller.darkness", String.format(Locale.ROOT, "%.0f", screen.darkness * 100.0F))
            : Component.translatable("screen.realisticnightvision.darkness_controller.full_light", String.format(Locale.ROOT, "%.1f", screen.fullLight)));
      }

      @Override
      protected void applyValue() {
         DarknessControllerScreen screen = DarknessControllerScreen.this;
         if (this.darknessSlider) {
            screen.darkness = Math.round((float)this.value * 100.0F) / 100.0F;
         } else {
            // Half light levels.
            screen.fullLight = Math.round(Mth.lerp((float)this.value, WorldDarkness.MIN_FULL_LIGHT, WorldDarkness.MAX_FULL_LIGHT) * 2.0F) / 2.0F;
         }
         screen.store();
      }
   }
}
