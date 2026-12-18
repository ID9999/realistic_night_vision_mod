package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.GoggleArticulation;
import com.victoryfirestudios.realisticnightvision.GogglePoseNetwork;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * Articulation of articulated binoculars (PVS-31), their pose while switched off: the goggles alone (turned by dragging
 * the preview), a slider for each pod (folding it up on its arm) and a button for the mount (flip up, or stay down).
 */
public final class ArticulationScreen extends Screen {
   private static final int PREVIEW_SIZE = 130;
   private static final int SLIDER_WIDTH = 200;
   private static final int SLIDER_HEIGHT = 20;
   private static final int ROWS = 4;
   private static final float PREVIEW_SCALE = 190.0F;

   private final float[] values = new float[GoggleArticulation.VALUES];
   private final Slider[] sliders = new Slider[GoggleArticulation.VALUES];
   private float yaw = 160.0F;
   private float pitch = -15.0F;
   private boolean rotating;

   public ArticulationScreen() {
      super(Component.translatable("screen.realisticnightvision.articulation"));
   }

   private static ItemStack goggles() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? ItemStack.EMPTY : NightVisionGoggleSlot.wornStack(player);
   }

   private int previewTop() {
      int total = PREVIEW_SIZE + 6 + ROWS * (SLIDER_HEIGHT + 3);
      return Math.max(16, (this.height - total) / 2);
   }

   @Override
   protected void init() {
      System.arraycopy(GoggleArticulation.get(goggles()), 0, this.values, 0, GoggleArticulation.VALUES);
      int x = (this.width - SLIDER_WIDTH) / 2;
      int y = this.previewTop() + PREVIEW_SIZE + 6;
      String[] keys = {"left", "right"};
      for (int i = 0; i < 2; i++) {
         this.sliders[i] = this.addRenderableWidget(new Slider(x, y + i * (SLIDER_HEIGHT + 3), i, keys[i], GoggleArticulation.POD_MIN, GoggleArticulation.POD_MAX));
      }
      // The mount: flips the goggles up when switched off, or leaves them down.
      this.mountButton = this.addRenderableWidget(Button.builder(Component.empty(), button -> {
         this.values[GoggleArticulation.MOUNT] = this.values[GoggleArticulation.MOUNT] > 0.5F ? 0.0F : 1.0F;
         this.updateMountButton();
         this.store();
      }).bounds(x, y + 2 * (SLIDER_HEIGHT + 3), SLIDER_WIDTH, SLIDER_HEIGHT).build());
      this.updateMountButton();
      int rowY = y + 3 * (SLIDER_HEIGHT + 3);
      int half = (SLIDER_WIDTH - 4) / 2;
      this.addRenderableWidget(Button.builder(Component.translatable("screen.realisticnightvision.goggle_settings.reset"), button -> {
         java.util.Arrays.fill(this.values, 0.0F);
         for (Slider slider : this.sliders) {
            if (slider != null) {
               slider.refresh();
            }
         }
         this.updateMountButton();
         this.store();
      }).bounds(x, rowY, half, SLIDER_HEIGHT).build());
      this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> this.onClose())
         .bounds(x + half + 4, rowY, half, SLIDER_HEIGHT).build());
   }

   private Button mountButton;

   private void updateMountButton() {
      if (this.mountButton != null) {
         boolean down = this.values[GoggleArticulation.MOUNT] > 0.5F;
         this.mountButton.setMessage(Component.translatable("screen.realisticnightvision.articulation.mount",
            Component.translatable(down ? "screen.realisticnightvision.articulation.mount.down" : "screen.realisticnightvision.articulation.mount.up")));
      }
   }

   /** Applies the articulation to the local goggles at once (preview) and stores it on the server. */
   private void store() {
      Minecraft minecraft = Minecraft.getInstance();
      ItemStack goggles = goggles();
      if (GoggleArticulation.isArticulated(goggles)) {
         GoggleArticulation.set(goggles, this.values);
      }
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendArticulation(minecraft.getConnection(), this.values);
      }
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      super.render(graphics, mouseX, mouseY, partialTick);
      int top = this.previewTop();
      graphics.drawCenteredString(this.font, this.title, this.width / 2, top - 12, 0xFFFFFF);
      int left = (this.width - PREVIEW_SIZE) / 2;
      graphics.fill(left - 1, top - 1, left + PREVIEW_SIZE + 1, top + PREVIEW_SIZE + 1, 0xFF8B8B8B);
      graphics.fill(left, top, left + PREVIEW_SIZE, top + PREVIEW_SIZE, 0xFF1E1E1E);
      this.renderGoggles(graphics, left, top);
   }

   private void renderGoggles(GuiGraphics graphics, int left, int top) {
      ItemStack goggles = goggles();
      WornGoggleModels.Rig rig = WornGoggleModels.get(NightVisionGoggleType.fromStack(goggles));
      if (rig == null) {
         graphics.drawCenteredString(this.font, Component.translatable("screen.realisticnightvision.goggle_settings.none"),
            left + PREVIEW_SIZE / 2, top + PREVIEW_SIZE / 2 - 4, 0xFF8080);
         return;
      }
      Vector3f centre = rig.center();
      graphics.enableScissor(left, top, left + PREVIEW_SIZE, top + PREVIEW_SIZE);
      PoseStack poses = graphics.pose();
      poses.pushPose();
      poses.translate(left + PREVIEW_SIZE / 2.0F, top + PREVIEW_SIZE / 2.0F, 150.0F);
      // Like the inventory's entity preview: z flipped, so faces aren't drawn inside out.
      poses.scale(PREVIEW_SCALE, PREVIEW_SCALE, -PREVIEW_SCALE);
      poses.mulPose(Axis.XP.rotationDegrees(this.pitch));
      poses.mulPose(Axis.YP.rotationDegrees(this.yaw));
      poses.translate(-centre.x, -centre.y, -centre.z);
      Lighting.setupForEntityInInventory();
      // The off pose: the articulation as set (or, without one, the goggles flipped up).
      rig.render(poses, graphics.bufferSource(), 0xF000F0, 0.0F,
         p -> ClipOnRenderer.renderAll(p, graphics.bufferSource(), 0xF000F0, rig, goggles), this.values);
      graphics.flush();
      Lighting.setupFor3DItems();
      poses.popPose();
      graphics.disableScissor();
   }

   private boolean overPreview(double mouseX, double mouseY) {
      int left = (this.width - PREVIEW_SIZE) / 2;
      int top = this.previewTop();
      return mouseX >= left && mouseX < left + PREVIEW_SIZE && mouseY >= top && mouseY < top + PREVIEW_SIZE;
   }

   @Override
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0 && this.overPreview(mouseX, mouseY)) {
         this.rotating = true;
         return true;
      }
      return super.mouseClicked(mouseX, mouseY, button);
   }

   @Override
   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (button == 0 && this.rotating) {
         this.rotating = false;
         return true;
      }
      return super.mouseReleased(mouseX, mouseY, button);
   }

   @Override
   public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
      if (this.rotating) {
         this.yaw = Mth.wrapDegrees(this.yaw + (float)dragX * 1.5F);
         this.pitch = Mth.clamp(this.pitch - (float)dragY, -80.0F, 80.0F);
         return true;
      }
      return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
   }

   @Override
   public void onClose() {
      // Back to the goggle settings (a server menu, so it is reopened through the server).
      Minecraft minecraft = Minecraft.getInstance();
      minecraft.setScreen(null);
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendOpenSettings(minecraft.getConnection());
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   private final class Slider extends AbstractSliderButton {
      private final int index;
      private final String key;
      private final float min;
      private final float max;

      Slider(int x, int y, int index, String key, float min, float max) {
         super(x, y, SLIDER_WIDTH, SLIDER_HEIGHT, Component.empty(), 0.0);
         this.index = index;
         this.key = key;
         this.min = min;
         this.max = max;
         this.refresh();
      }

      void refresh() {
         this.value = Mth.clamp((ArticulationScreen.this.values[this.index] - this.min) / (this.max - this.min), 0.0F, 1.0F);
         this.updateMessage();
      }

      private float current() {
         return Math.round(Mth.lerp((float)this.value, this.min, this.max));
      }

      @Override
      protected void updateMessage() {
         Component text = Component.translatable("screen.realisticnightvision.articulation." + this.key, String.format(Locale.ROOT, "%+.0f", this.current()));
         if (this.current() >= GoggleArticulation.POD_CLEAR_ANGLE) {
            text = Component.translatable("screen.realisticnightvision.articulation.clear", text);
         }

         this.setMessage(text);
      }

      @Override
      protected void applyValue() {
         ArticulationScreen.this.values[this.index] = this.current();
         ArticulationScreen.this.store();
      }
   }
}
