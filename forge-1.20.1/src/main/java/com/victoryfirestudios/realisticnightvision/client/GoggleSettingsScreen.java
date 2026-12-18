package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.GoggleOffset;
import com.victoryfirestudios.realisticnightvision.GogglePoseNetwork;
import com.victoryfirestudios.realisticnightvision.GoggleSettingsMenu;
import com.victoryfirestudios.realisticnightvision.NightVisionGoggleSlot;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Night vision goggle settings: a close-up of the player's head (with armour and goggles) that turns when dragged,
 * sliders for where the goggles sit on the head, and a slot for a clip-on imager (PAS-29B ECOTI).
 */
public final class GoggleSettingsScreen extends AbstractContainerScreen<GoggleSettingsMenu> {
   private static final int PREVIEW_X = 8;
   private static final int PREVIEW_Y = 18;
   private static final int PREVIEW_SIZE = 122;
   private static final int SLIDERS_X = 137;
   private static final int SLIDER_WIDTH = 185;
   private static final int SLIDER_HEIGHT = 20;
   private static final float PREVIEW_SCALE = 150.0F;
   /** Height of the head's centre above the body's centre, in blocks (shifts the head into the middle). */
   private static final float HEAD_HEIGHT = 0.72F;

   private final float[] offset = new float[3];
   private final OffsetSlider[] sliders = new OffsetSlider[3];
   /** Preview rotation, changed by dragging over it: a slight three-quarter view to start with. */
   private float yaw = -25.0F;
   private float pitch = 5.0F;
   private boolean rotating;

   public GoggleSettingsScreen(GoggleSettingsMenu menu, Inventory inventory, Component title) {
      super(menu, inventory, title);
      this.imageWidth = 330;
      this.imageHeight = 236;
      this.inventoryLabelX = GoggleSettingsMenu.INVENTORY_X;
      this.inventoryLabelY = GoggleSettingsMenu.INVENTORY_Y - 11;
   }

   @Override
   protected void init() {
      super.init();
      float[] current = GoggleOffset.get(goggles());
      System.arraycopy(current, 0, this.offset, 0, 3);

      int x = this.leftPos + SLIDERS_X;
      int y = this.topPos + PREVIEW_Y;
      String[] keys = {"forward", "up", "side"};
      for (int i = 0; i < 3; i++) {
         this.sliders[i] = this.addRenderableWidget(new OffsetSlider(x, y + i * (SLIDER_HEIGHT + 3), i, keys[i]));
      }
      this.addRenderableWidget(Button.builder(Component.translatable("screen.realisticnightvision.goggle_settings.reset"), button -> {
         for (int i = 0; i < 3; i++) {
            this.offset[i] = 0.0F;
            this.sliders[i].refresh();
         }
         this.store();
      }).bounds(x, y + 3 * (SLIDER_HEIGHT + 3), (SLIDER_WIDTH - 4) / 2, SLIDER_HEIGHT).build());
      // Articulated binoculars (PVS-31): pods and tilt.
      this.articulation = this.addRenderableWidget(Button.builder(Component.translatable("screen.realisticnightvision.articulation.open"),
            button -> Minecraft.getInstance().setScreen(new ArticulationScreen()))
         .bounds(x + (SLIDER_WIDTH - 4) / 2 + 4, y + 3 * (SLIDER_HEIGHT + 3), (SLIDER_WIDTH - 4) / 2, SLIDER_HEIGHT).build());
      // A settings button right of every clip-on slot (one slot per optic pod; active with a clip-on fitted).
      for (int i = 0; i < com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS; i++) {
         int slot = i;
         this.clipOnSettings[i] = this.addRenderableWidget(new GearButton(
            this.leftPos + GoggleSettingsMenu.CLIP_ON_X + i * GoggleSettingsMenu.CLIP_ON_SPACING + 18, this.topPos + GoggleSettingsMenu.CLIP_ON_Y + 2,
            button -> Minecraft.getInstance().setScreen(new ClipOnSettingsScreen(slot))
         ));
      }
      // Fusion goggles: their built-in thermal imager's mode, where clip-on goggles have their clip-on slots.
      int modeX = this.leftPos + GoggleSettingsMenu.CLIP_ON_X;
      int modeY = this.topPos + GoggleSettingsMenu.CLIP_ON_Y - 1;
      this.fusionOutline = this.addRenderableWidget(Button.builder(Component.empty(), button -> this.setFusionMode(com.victoryfirestudios.realisticnightvision.ClipOn.MODE_OUTLINE))
         .bounds(modeX, modeY, 60, 18).build());
      this.fusionHighlight = this.addRenderableWidget(Button.builder(Component.empty(), button -> this.setFusionMode(com.victoryfirestudios.realisticnightvision.ClipOn.MODE_HIGHLIGHT))
         .bounds(modeX + 62, modeY, 60, 18).build());
      this.fusionCompass = this.addRenderableWidget(Button.builder(Component.empty(), button -> this.toggleCompass())
         .bounds(modeX + 124, modeY, 60, 18).build());
      // Bridge mount: a thermal monocular's polarity (white hot / black hot), right of its device slot.
      for (int i = 0; i < com.victoryfirestudios.realisticnightvision.Bridge.SIDES; i++) {
         int side = i;
         this.polarity[i] = this.addRenderableWidget(Button.builder(Component.empty(), button -> this.togglePolarity(side))
            .bounds(this.leftPos + GoggleSettingsMenu.DEVICE_X + i * GoggleSettingsMenu.DEVICE_SPACING + 18, this.topPos + GoggleSettingsMenu.CLIP_ON_Y, 26, 16)
            .build());
      }
      this.updateClipOnButtons();
   }

   private final Button[] polarity = new Button[com.victoryfirestudios.realisticnightvision.Bridge.SIDES];

   /** Switches a mounted thermal between white hot and black hot (kept like a clip-on's mode, see ClipOn.mode). */
   private void togglePolarity(int side) {
      ItemStack goggles = goggles();
      if (!com.victoryfirestudios.realisticnightvision.Bridge.isThermal(com.victoryfirestudios.realisticnightvision.Bridge.device(goggles, side))) {
         return;
      }
      int mode = com.victoryfirestudios.realisticnightvision.ClipOn.mode(goggles, side) == com.victoryfirestudios.realisticnightvision.ClipOn.MODE_HIGHLIGHT
         ? com.victoryfirestudios.realisticnightvision.ClipOn.MODE_OUTLINE : com.victoryfirestudios.realisticnightvision.ClipOn.MODE_HIGHLIGHT;
      float[] placement = new float[com.victoryfirestudios.realisticnightvision.ClipOn.PLACEMENT_VALUES];
      com.victoryfirestudios.realisticnightvision.ClipOn.setSettings(goggles, side, placement, mode);
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendClipOn(minecraft.getConnection(), side, placement, mode);
      }
      this.updateClipOnButtons();
   }

   private Button articulation;
   private Button fusionOutline;
   private Button fusionHighlight;
   private Button fusionCompass;

   /** Fusion goggles: shows or hides the compass (stored like a clip-on setting, in the unused slot 1). */
   private void toggleCompass() {
      ItemStack goggles = goggles();
      if (goggles.isEmpty()) {
         return;
      }
      int mode = com.victoryfirestudios.realisticnightvision.ClipOn.compassShown(goggles)
         ? com.victoryfirestudios.realisticnightvision.ClipOn.MODE_HIGHLIGHT : com.victoryfirestudios.realisticnightvision.ClipOn.MODE_OUTLINE;
      float[] placement = com.victoryfirestudios.realisticnightvision.ClipOn.placement(goggles, 1);
      com.victoryfirestudios.realisticnightvision.ClipOn.setSettings(goggles, 1, placement, mode);
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendClipOn(minecraft.getConnection(), 1, placement, mode);
      }
      this.updateClipOnButtons();
   }
   private static boolean isFusion(ItemStack goggles) {
      com.victoryfirestudios.realisticnightvision.NightVisionGoggleType type = com.victoryfirestudios.realisticnightvision.NightVisionGoggleType.fromStack(goggles);
      return type != null && type.isFusion();
   }

   /** Stores the fusion imager's mode (kept like a clip-on's, in slot 0) locally and on the server. */
   private void setFusionMode(int mode) {
      ItemStack goggles = goggles();
      if (goggles.isEmpty()) {
         return;
      }
      float[] placement = com.victoryfirestudios.realisticnightvision.ClipOn.placement(goggles, 0);
      com.victoryfirestudios.realisticnightvision.ClipOn.setSettings(goggles, 0, placement, mode);
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendClipOn(minecraft.getConnection(), 0, placement, mode);
      }
      this.updateClipOnButtons();
   }

   private final GearButton[] clipOnSettings = new GearButton[com.victoryfirestudios.realisticnightvision.ClipOn.MAX_SLOTS];

   @Override
   protected void containerTick() {
      super.containerTick();
      this.updateClipOnButtons();
   }

   private void updateClipOnButtons() {
      ItemStack goggles = goggles();
      boolean fusion = isFusion(goggles);
      if (this.articulation != null) {
         this.articulation.visible = com.victoryfirestudios.realisticnightvision.GoggleArticulation.isArticulated(goggles);
      }
      if (this.fusionOutline != null) {
         int mode = com.victoryfirestudios.realisticnightvision.ClipOn.mode(goggles, 0);
         this.fusionOutline.visible = fusion;
         this.fusionHighlight.visible = fusion;
         this.fusionCompass.visible = fusion;
         boolean compass = com.victoryfirestudios.realisticnightvision.ClipOn.compassShown(goggles);
         this.fusionCompass.setMessage(Component.translatable("screen.realisticnightvision.goggle_settings.compass",
            Component.translatable(compass ? "options.on" : "options.off")).withStyle(compass ? net.minecraft.ChatFormatting.GOLD : net.minecraft.ChatFormatting.GRAY));         this.fusionOutline.setMessage(modeLabel("outline", mode == com.victoryfirestudios.realisticnightvision.ClipOn.MODE_OUTLINE));
         this.fusionHighlight.setMessage(modeLabel("highlight", mode == com.victoryfirestudios.realisticnightvision.ClipOn.MODE_HIGHLIGHT));
      }
      for (int i = 0; i < this.polarity.length; i++) {
         if (this.polarity[i] != null) {
            ItemStack device = com.victoryfirestudios.realisticnightvision.Bridge.device(goggles, i);
            boolean thermal = com.victoryfirestudios.realisticnightvision.Bridge.isThermal(device);
            this.polarity[i].visible = thermal;
            if (thermal) {
               boolean black = com.victoryfirestudios.realisticnightvision.Bridge.blackHot(device);
               this.polarity[i].setMessage(Component.translatable(black
                  ? "screen.realisticnightvision.goggle_settings.black_hot" : "screen.realisticnightvision.goggle_settings.white_hot"));
               this.polarity[i].setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                  Component.translatable("screen.realisticnightvision.goggle_settings.polarity")));
            }
         }
      }
      int slots = com.victoryfirestudios.realisticnightvision.ClipOn.slots(goggles);
      for (int i = 0; i < this.clipOnSettings.length; i++) {
         if (this.clipOnSettings[i] != null) {
            this.clipOnSettings[i].visible = com.victoryfirestudios.realisticnightvision.Bridge.isBridge(goggles)
               ? com.victoryfirestudios.realisticnightvision.ClipOn.canFit(goggles, i) : i < slots;
            this.clipOnSettings[i].active = com.victoryfirestudios.realisticnightvision.ClipOn.hasClipOn(goggles, i);
         }
      }
   }

   /** "Outline" / "Highlight", marked and in gold while selected. */
   private static Component modeLabel(String key, boolean selected) {
      Component name = Component.translatable("screen.realisticnightvision.clip_on_settings." + key);
      return selected ? Component.literal("> ").append(name).append(" <").withStyle(net.minecraft.ChatFormatting.GOLD) : name;
   }

   /** Small cog button. */
   private static final class GearButton extends Button {
      private static final int SIZE = 12;

      GearButton(int x, int y, OnPress onPress) {
         super(x, y, SIZE, SIZE, Component.translatable("screen.realisticnightvision.clip_on_settings"), onPress, DEFAULT_NARRATION);
         this.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.realisticnightvision.clip_on_settings")));
      }

      @Override
      protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
         int x = this.getX();
         int y = this.getY();
         int face = !this.active ? 0xFFA0A0A0 : (this.isHoveredOrFocused() ? 0xFFE0E0E0 : 0xFFC6C6C6);
         graphics.fill(x, y, x + SIZE, y + SIZE, 0xFF373737);
         graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, face);
         int ink = this.active ? 0xFF373737 : 0xFF7A7A7A;
         // Cog: ring with four teeth.
         graphics.fill(x + 5, y + 2, x + 7, y + 10, ink);
         graphics.fill(x + 2, y + 5, x + 10, y + 7, ink);
         graphics.fill(x + 3, y + 3, x + 9, y + 9, ink);
         graphics.fill(x + 5, y + 5, x + 7, y + 7, face);
      }
   }

   private static ItemStack goggles() {
      LocalPlayer player = Minecraft.getInstance().player;
      return player == null ? ItemStack.EMPTY : NightVisionGoggleSlot.wornStack(player);
   }

   /** Applies the offset to the local goggles at once (preview) and stores it on the server. */
   private void store() {
      Minecraft minecraft = Minecraft.getInstance();
      ItemStack goggles = goggles();
      if (!goggles.isEmpty()) {
         GoggleOffset.set(goggles, this.offset[0], this.offset[1], this.offset[2]);
      }
      if (minecraft.getConnection() != null) {
         GogglePoseNetwork.sendOffset(minecraft.getConnection(), this.offset[0], this.offset[1], this.offset[2]);
      }
   }

   @Override
   protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
      int left = this.leftPos;
      int top = this.topPos;
      // Panel in the style of the vanilla inventory.
      graphics.fill(left, top, left + this.imageWidth, top + this.imageHeight, 0xFF000000);
      graphics.fill(left + 1, top + 1, left + this.imageWidth - 1, top + this.imageHeight - 1, 0xFFC6C6C6);
      graphics.fill(left + 1, top + 1, left + this.imageWidth - 2, top + 3, 0xFFFFFFFF);
      // Slot frames.
      for (Slot slot : this.menu.slots) {
         if (!slot.isActive()) {
            continue;
         }
         int x = left + slot.x - 1;
         int y = top + slot.y - 1;
         graphics.fill(x, y, x + 18, y + 18, 0xFF373737);
         graphics.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
         graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
      }
      // Preview.
      int px = left + PREVIEW_X;
      int py = top + PREVIEW_Y;
      graphics.fill(px - 1, py - 1, px + PREVIEW_SIZE + 1, py + PREVIEW_SIZE + 1, 0xFF373737);
      graphics.fill(px, py, px + PREVIEW_SIZE, py + PREVIEW_SIZE, 0xFF1E1E1E);
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         this.renderHead(graphics, px, py, player);
      }
   }

   @Override
   protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
      graphics.drawString(this.font, this.title, PREVIEW_X, 6, 0x404040, false);
      graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0x404040, false);
      graphics.drawString(this.font, Component.translatable(isFusion(goggles())
            ? "screen.realisticnightvision.goggle_settings.fusion" : "screen.realisticnightvision.goggle_settings.clip_on"),
         GoggleSettingsMenu.CLIP_ON_X, GoggleSettingsMenu.CLIP_ON_Y - 11, 0x404040, false);
      if (com.victoryfirestudios.realisticnightvision.Bridge.isBridge(goggles())) {
         graphics.drawString(this.font, Component.translatable("screen.realisticnightvision.goggle_settings.devices"),
            GoggleSettingsMenu.DEVICE_X, GoggleSettingsMenu.CLIP_ON_Y - 11, 0x404040, false);
      }
      if (goggles().isEmpty()) {
         graphics.drawCenteredString(this.font, Component.translatable("screen.realisticnightvision.goggle_settings.none"),
            PREVIEW_X + PREVIEW_SIZE / 2, PREVIEW_Y + PREVIEW_SIZE - 12, 0xFF8080);
      }
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      super.render(graphics, mouseX, mouseY, partialTick);
      this.renderTooltip(graphics, mouseX, mouseY);
   }

   /** Close-up of the head (large scale, head in the middle), turned by {@link #yaw} / {@link #pitch}. */
   private void renderHead(GuiGraphics graphics, int left, int top, LocalPlayer player) {
      graphics.enableScissor(left, top, left + PREVIEW_SIZE, top + PREVIEW_SIZE);
      Quaternionf camera = new Quaternionf().rotateX(this.pitch * Mth.DEG_TO_RAD);
      Quaternionf pose = new Quaternionf().rotateZ((float)Math.PI).mul(camera);
      float bodyRot = player.yBodyRot;
      float yRot = player.getYRot();
      float xRot = player.getXRot();
      float headRotO = player.yHeadRotO;
      float headRot = player.yHeadRot;
      player.yBodyRot = 180.0F + this.yaw;
      player.setYRot(180.0F + this.yaw);
      player.setXRot(0.0F);
      player.yHeadRot = player.getYRot();
      player.yHeadRotO = player.getYRot();
      float scale = PREVIEW_SCALE / player.getScale();
      Vector3f translation = new Vector3f(0.0F, player.getBbHeight() / 2.0F + HEAD_HEIGHT * player.getScale(), 0.0F);
      InventoryScreen.renderEntityInInventory(
         graphics, Math.round(left + PREVIEW_SIZE / 2.0F), Math.round(top + PREVIEW_SIZE / 2.0F + translation.y * scale), Math.round(scale), pose, camera, player
      );
      player.yBodyRot = bodyRot;
      player.setYRot(yRot);
      player.setXRot(xRot);
      player.yHeadRotO = headRotO;
      player.yHeadRot = headRot;
      graphics.disableScissor();
   }

   private boolean overPreview(double mouseX, double mouseY) {
      int left = this.leftPos + PREVIEW_X;
      int top = this.topPos + PREVIEW_Y;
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
         this.yaw = Mth.wrapDegrees(this.yaw - (float)dragX * 1.5F);
         this.pitch = Mth.clamp(this.pitch + (float)dragY, -45.0F, 45.0F);
         return true;
      }
      return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
   }

   private final class OffsetSlider extends AbstractSliderButton {
      private final int axis;
      private final String key;

      OffsetSlider(int x, int y, int axis, String key) {
         super(x, y, SLIDER_WIDTH, SLIDER_HEIGHT, Component.empty(), toSlider(GoggleSettingsScreen.this.offset[axis]));
         this.axis = axis;
         this.key = key;
         this.updateMessage();
      }

      private static double toSlider(float pixels) {
         return (pixels + GoggleOffset.RANGE) / (2.0F * GoggleOffset.RANGE);
      }

      private float pixels() {
         // Quarter-pixel steps.
         return Math.round(Mth.lerp((float)this.value, -GoggleOffset.RANGE, GoggleOffset.RANGE) * 4.0F) / 4.0F;
      }

      void refresh() {
         this.value = toSlider(GoggleSettingsScreen.this.offset[this.axis]);
         this.updateMessage();
      }

      @Override
      protected void updateMessage() {
         this.setMessage(Component.translatable("screen.realisticnightvision.goggle_settings." + this.key,
            String.format(Locale.ROOT, "%+.2f", this.pixels())));
      }

      @Override
      protected void applyValue() {
         GoggleSettingsScreen.this.offset[this.axis] = this.pixels();
         GoggleSettingsScreen.this.store();
      }
   }
}
