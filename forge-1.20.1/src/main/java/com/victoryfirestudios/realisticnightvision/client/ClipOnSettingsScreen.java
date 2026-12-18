package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.ClipOn;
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
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

/**
 * Clip-on imager settings: the goggles with the clip-on alone (turned by dragging), sliders for where the clip-on sits
 * on them, and the mode (outline the hottest things, or highlight them as a whole).
 */
public final class ClipOnSettingsScreen extends Screen {
   private static final int PREVIEW_SIZE = 110;
   /** Two columns of sliders. */
   private static final int SLIDER_WIDTH = 150;
   private static final int COLUMN_GAP = 4;
   private static final int CONTENT_WIDTH = 2 * SLIDER_WIDTH + COLUMN_GAP;
   private static final int DONE_WIDTH = 100;
   private static final int SLIDER_HEIGHT = 20;
   private static final int MODE_BUTTON = 20;
   private static final float PREVIEW_SCALE = 170.0F;
   /** Only the roll can be adjusted: the clip-on otherwise sits at its pod's fixed place. */
   private static final int SLIDER_ROWS = 1;
   private static final int ROLL = 4;

   /** up, side, forward (pixels), rotation, tilt (degrees). */
   private final float[] placement = new float[ClipOn.PLACEMENT_VALUES];
   /** Which clip-on (optic pod, left to right). */
   private final int slot;
   private int mode;
   private float yaw = 145.0F;
   private float pitch = -15.0F;
   private boolean rotating;
   private ModeButton outlineButton;
   private ModeButton highlightButton;

   public ClipOnSettingsScreen(int slot) {
      super(Component.translatable("screen.realisticnightvision.clip_on_settings"));
      this.slot = slot;
   }

   private static ItemStack goggles() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? ItemStack.EMPTY : NightVisionGoggleSlot.wornStack(player);
   }

   private int previewTop() {
      int total = PREVIEW_SIZE + 6 + SLIDER_ROWS * (SLIDER_HEIGHT + 3) + 4 + MODE_BUTTON;
      return Math.max(16, (this.height - total) / 2);
   }

   private int slidersTop() {
      return this.previewTop() + PREVIEW_SIZE + 6;
   }

   /** The last row: "Mode", the two mode buttons and Done. */
   private int bottomRow() {
      return this.slidersTop() + SLIDER_ROWS * (SLIDER_HEIGHT + 3) + 4;
   }

   @Override
   protected void init() {
      ItemStack goggles = goggles();
      // Only the roll is kept; position and the other rotation are the pod's fixed place.
      this.placement[ROLL] = ClipOn.placement(goggles, this.slot)[ROLL];
      this.mode = ClipOn.mode(goggles, this.slot);

      int left = (this.width - CONTENT_WIDTH) / 2;
      int y = this.slidersTop();
      this.addRenderableWidget(new PlacementSlider((this.width - SLIDER_WIDTH) / 2, y, ROLL, "tilt", ClipOn.ROTATION_RANGE));
      // Last row: "Mode" label, the two mode buttons, then Done on the right.
      int rowY = this.bottomRow();
      int modeX = left + this.font.width(Component.translatable("screen.realisticnightvision.clip_on_settings.mode")) + 6;
      this.outlineButton = this.addRenderableWidget(new ModeButton(modeX, rowY, ClipOn.MODE_OUTLINE, "outline"));
      this.highlightButton = this.addRenderableWidget(new ModeButton(modeX + MODE_BUTTON + 4, rowY, ClipOn.MODE_HIGHLIGHT, "highlight"));
      this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> this.onClose())
         .bounds(left + CONTENT_WIDTH - DONE_WIDTH, rowY, DONE_WIDTH, SLIDER_HEIGHT).build());
   }

   /** Applies the settings to the local goggles at once (preview) and stores them on the server. */
   private void store() {
      Minecraft minecraft = Minecraft.getInstance();
      ItemStack goggles = goggles();
      if (!goggles.isEmpty()) {
         ClipOn.setSettings(goggles, this.slot, this.placement, this.mode);
      }
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendClipOn(minecraft.getConnection(), this.slot, this.placement, this.mode);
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
      Component label = Component.translatable("screen.realisticnightvision.clip_on_settings.mode");
      graphics.drawString(this.font, label, (this.width - CONTENT_WIDTH) / 2, this.bottomRow() + 6, 0xFFFFFF);
   }

   /** The worn goggles (deployed) with the clip-on, without the player. */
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
      LocalPlayer player = Minecraft.getInstance().player;
      rig.render(poses, graphics.bufferSource(), 0xF000F0, 1.0F,
         p -> ClipOnRenderer.renderAll(p, graphics.bufferSource(), 0xF000F0, rig, goggles), com.victoryfirestudios.realisticnightvision.GoggleArticulation.get(goggles));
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

   private final class PlacementSlider extends AbstractSliderButton {
      private final int axis;
      private final String key;
      private final float range;

      PlacementSlider(int x, int y, int axis, String key, float range) {
         super(x, y, SLIDER_WIDTH, SLIDER_HEIGHT, Component.empty(), (ClipOnSettingsScreen.this.placement[axis] + range) / (2.0F * range));
         this.axis = axis;
         this.key = key;
         this.range = range;
         this.updateMessage();
      }

      private float current() {
         float raw = Mth.lerp((float)this.value, -this.range, this.range);
         // Quarter pixels for positions, whole degrees for the rotation.
         return this.axis >= 3 ? Math.round(raw) : Math.round(raw * 4.0F) / 4.0F;
      }

      @Override
      protected void updateMessage() {
         String number = this.axis >= 3 ? String.format(Locale.ROOT, "%+.0f", this.current()) : String.format(Locale.ROOT, "%+.2f", this.current());
         this.setMessage(Component.translatable("screen.realisticnightvision.clip_on_settings." + this.key, number));
      }

      @Override
      protected void applyValue() {
         ClipOnSettingsScreen.this.placement[this.axis] = this.current();
         ClipOnSettingsScreen.this.store();
      }
   }

   /** Mode button with an icon: a hollow outline (outline mode) or a filled shape (highlight mode). */
   private final class ModeButton extends Button {
      private final int buttonMode;

      ModeButton(int x, int y, int buttonMode, String key) {
         super(x, y, MODE_BUTTON, MODE_BUTTON, Component.translatable("screen.realisticnightvision.clip_on_settings." + key), button -> {
            ClipOnSettingsScreen.this.mode = buttonMode;
            ClipOnSettingsScreen.this.store();
         }, DEFAULT_NARRATION);
         this.buttonMode = buttonMode;
         this.setTooltip(Tooltip.create(Component.translatable("screen.realisticnightvision.clip_on_settings." + key + ".tooltip")));
      }

      @Override
      protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
         boolean selected = ClipOnSettingsScreen.this.mode == this.buttonMode;
         int x = this.getX();
         int y = this.getY();
         int border = selected ? 0xFFFFFFFF : (this.isHoveredOrFocused() ? 0xFFA0A0A0 : 0xFF555555);
         graphics.fill(x, y, x + MODE_BUTTON, y + MODE_BUTTON, border);
         graphics.fill(x + 1, y + 1, x + MODE_BUTTON - 1, y + MODE_BUTTON - 1, selected ? 0xFF3A4A3A : 0xFF2A2A2A);
         // Icon: a little figure, outlined or filled.
         int ink = selected ? 0xFFE0FFE0 : 0xFFB0B0B0;
         int cx = x + MODE_BUTTON / 2;
         if (this.buttonMode == ClipOn.MODE_HIGHLIGHT) {
            graphics.fill(cx - 2, y + 4, cx + 2, y + 8, ink);
            graphics.fill(cx - 4, y + 8, cx + 4, y + 13, ink);
            graphics.fill(cx - 3, y + 13, cx - 1, y + 17, ink);
            graphics.fill(cx + 1, y + 13, cx + 3, y + 17, ink);
         } else {
            outline(graphics, cx - 2, y + 4, cx + 2, y + 8, ink);
            outline(graphics, cx - 4, y + 8, cx + 4, y + 13, ink);
            outline(graphics, cx - 3, y + 13, cx - 1, y + 17, ink);
            outline(graphics, cx + 1, y + 13, cx + 3, y + 17, ink);
         }
      }

      private static void outline(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
         graphics.fill(x0, y0, x1, y0 + 1, color);
         graphics.fill(x0, y1 - 1, x1, y1, color);
         graphics.fill(x0, y0, x0 + 1, y1, color);
         graphics.fill(x1 - 1, y0, x1, y1, color);
      }
   }
}
