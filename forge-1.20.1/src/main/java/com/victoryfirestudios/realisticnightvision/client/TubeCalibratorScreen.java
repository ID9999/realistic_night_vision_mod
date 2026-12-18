package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.TubeCalibratorMenu;
import com.victoryfirestudios.realisticnightvision.TubeGrade;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The tube calibrator: a dark test-set panel. Tube and diamond sockets on the left, the spec grades as a selectable
 * list on the right (FOM range, gain range, diamond cost), and a CALIBRATE button.
 */
public class TubeCalibratorScreen extends AbstractContainerScreen<TubeCalibratorMenu> {
   private static final int BACKGROUND = 0xFF0A0C0F;
   private static final int GRID = 0xFF10151A;
   private static final int PANEL = 0xFF12161B;
   private static final int EDGE = 0xFF39424D;
   private static final int SOCKET = 0xFF05070A;
   private static final int SOCKET_EDGE = 0xFF2C343D;
   private static final int ACCENT = 0xFF4FC3F7;
   private static final int ACCENT_DIM = 0xFF1E4A5C;
   private static final int TEXT = 0xFF9FD8FF;
   private static final int TEXT_DIM = 0xFF5E6A76;
   private static final int ROW = 0xFF0E1216;
   private static final int ROW_HOVER = 0xFF16202A;
   private static final int ROW_SELECTED = 0xFF123447;
   private static final int DIAMOND = 0xFF6FE3DC;
   private static final int GOLD = 0xFFF2C94C;

   public TubeCalibratorScreen(TubeCalibratorMenu menu, Inventory inventory, Component title) {
      super(menu, inventory, title);
      this.imageWidth = TubeCalibratorMenu.WIDTH;
      this.imageHeight = TubeCalibratorMenu.HEIGHT;
      this.inventoryLabelX = TubeCalibratorMenu.INVENTORY_X;
      this.inventoryLabelY = TubeCalibratorMenu.INVENTORY_Y - 11;
      this.titleLabelY = 6;
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      super.render(graphics, mouseX, mouseY, partialTick);
      int grade = this.gradeAt(mouseX, mouseY);
      if (grade >= 0) {
         List<Component> lines = gradeTooltip(TubeGrade.byIndex(grade));
         if (!this.menu.available(grade)) {
            lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.unavailable").withStyle(ChatFormatting.RED));
         }
         graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
      } else {
         this.renderTooltip(graphics, mouseX, mouseY);
      }
   }

   private static List<Component> gradeTooltip(TubeGrade grade) {
      List<Component> lines = new ArrayList<>();
      lines.add(Component.translatable(grade.translationKey()).withStyle(ChatFormatting.AQUA));
      lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.fom", grade.fomMin(), grade.fomMax()).withStyle(ChatFormatting.GRAY));
      lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.gain", grade.gainMin() / 1000, grade.gainMax() / 1000).withStyle(ChatFormatting.GRAY));
      lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.resolution", grade.resolutionMin(), grade.resolutionMax()).withStyle(ChatFormatting.DARK_GRAY));
      lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.halo",
         String.format(java.util.Locale.ROOT, "%.2f", grade.haloMin()), String.format(java.util.Locale.ROOT, "%.2f", grade.haloMax())).withStyle(ChatFormatting.DARK_GRAY));
      lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.cost", grade.cost(), grade.goldCost()).withStyle(ChatFormatting.DARK_AQUA));
      lines.add(Component.translatable("screen.realisticnightvision.tube_calibrator.random").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
      return lines;
   }

   /** The grade row under the mouse, or -1. */
   private int gradeAt(double mouseX, double mouseY) {
      double x = mouseX - this.leftPos - TubeCalibratorMenu.GRADE_X;
      double y = mouseY - this.topPos - TubeCalibratorMenu.GRADE_Y;
      if (x < 0 || x >= TubeCalibratorMenu.GRADE_WIDTH || y < 0) {
         return -1;
      }
      int row = (int)(y / (TubeCalibratorMenu.GRADE_HEIGHT + 1));
      return row < TubeGrade.values().length ? row : -1;
   }

   private boolean overProcess(double mouseX, double mouseY) {
      double x = mouseX - this.leftPos - TubeCalibratorMenu.PROCESS_X;
      double y = mouseY - this.topPos - TubeCalibratorMenu.PROCESS_Y;
      return x >= 0 && x < TubeCalibratorMenu.PROCESS_WIDTH && y >= 0 && y < TubeCalibratorMenu.PROCESS_HEIGHT;
   }

   @Override
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0) {
         int grade = this.gradeAt(mouseX, mouseY);
         int id = grade >= 0 ? grade : this.overProcess(mouseX, mouseY) && this.menu.canCalibrate() ? TubeCalibratorMenu.PROCESS_BUTTON : -1;
         if (id >= 0 && this.minecraft != null && this.minecraft.player != null && this.minecraft.gameMode != null
            && this.menu.clickMenuButton(this.minecraft.player, id)) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
            this.minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
               net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
         }
      }
      return super.mouseClicked(mouseX, mouseY, button);
   }

   @Override
   protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
      int x = this.leftPos;
      int y = this.topPos;
      int w = this.imageWidth;
      int h = this.imageHeight;
      graphics.fill(x, y, x + w, y + h, EDGE);
      graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, BACKGROUND);
      for (int gx = 8; gx < w - 1; gx += 8) {
         graphics.fill(x + gx, y + 17, x + gx + 1, y + h - 1, GRID);
      }
      for (int gy = 24; gy < h - 1; gy += 8) {
         graphics.fill(x + 1, y + gy, x + w - 1, y + gy + 1, GRID);
      }
      graphics.fill(x + 1, y + 1, x + w - 1, y + 16, PANEL);
      graphics.fill(x + 1, y + 16, x + w - 1, y + 17, ACCENT_DIM);
      // Sockets: tube and diamonds.
      boolean tube = !this.menu.tube().isEmpty();
      socket(graphics, x + TubeCalibratorMenu.TUBE_X, y + TubeCalibratorMenu.TUBE_Y, tube ? ACCENT : SOCKET_EDGE);
      socket(graphics, x + TubeCalibratorMenu.DIAMOND_X, y + TubeCalibratorMenu.DIAMOND_Y, this.menu.diamonds() > 0 ? ACCENT : SOCKET_EDGE);
      socket(graphics, x + TubeCalibratorMenu.GOLD_X, y + TubeCalibratorMenu.GOLD_Y, this.menu.gold() > 0 ? GOLD : SOCKET_EDGE);
      if (this.menu.diamonds() == 0) {
         graphics.setColor(1.0F, 1.0F, 1.0F, 0.25F);
         graphics.renderFakeItem(new ItemStack(Items.DIAMOND), x + TubeCalibratorMenu.DIAMOND_X, y + TubeCalibratorMenu.DIAMOND_Y);
         graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
      if (this.menu.gold() == 0) {
         graphics.setColor(1.0F, 1.0F, 1.0F, 0.25F);
         graphics.renderFakeItem(new ItemStack(Items.GOLD_INGOT), x + TubeCalibratorMenu.GOLD_X, y + TubeCalibratorMenu.GOLD_Y);
         graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
      // Grade list.
      int selected = this.menu.selectedGrade();
      int hovered = this.gradeAt(mouseX, mouseY);
      for (int i = 0; i < TubeGrade.values().length; i++) {
         int rx = x + TubeCalibratorMenu.GRADE_X;
         int ry = y + TubeCalibratorMenu.GRADE_Y + i * (TubeCalibratorMenu.GRADE_HEIGHT + 1);
         int color = !this.menu.available(i) ? 0xFF090B0D : i == selected ? ROW_SELECTED : i == hovered ? ROW_HOVER : ROW;
         graphics.fill(rx, ry, rx + TubeCalibratorMenu.GRADE_WIDTH, ry + TubeCalibratorMenu.GRADE_HEIGHT, color);
         if (i == selected && this.menu.available(i)) {
            graphics.fill(rx, ry, rx + 2, ry + TubeCalibratorMenu.GRADE_HEIGHT, ACCENT);
         }
      }
      // Calibrate button.
      boolean ready = this.menu.canCalibrate();
      int bx = x + TubeCalibratorMenu.PROCESS_X;
      int by = y + TubeCalibratorMenu.PROCESS_Y;
      boolean hover = this.overProcess(mouseX, mouseY);
      graphics.fill(bx, by, bx + TubeCalibratorMenu.PROCESS_WIDTH, by + TubeCalibratorMenu.PROCESS_HEIGHT, ready ? ACCENT : SOCKET_EDGE);
      graphics.fill(bx + 1, by + 1, bx + TubeCalibratorMenu.PROCESS_WIDTH - 1, by + TubeCalibratorMenu.PROCESS_HEIGHT - 1,
         ready ? (hover ? 0xFF1A4D63 : 0xFF103040) : SOCKET);
      // Player inventory sockets.
      for (int row = 0; row < 4; row++) {
         int sy = y + TubeCalibratorMenu.INVENTORY_Y + row * 18 + (row == 3 ? 4 : 0);
         for (int column = 0; column < 9; column++) {
            int sx = x + TubeCalibratorMenu.INVENTORY_X + column * 18;
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SOCKET_EDGE);
            graphics.fill(sx, sy, sx + 16, sy + 16, SOCKET);
         }
      }
   }

   private static void socket(GuiGraphics graphics, int sx, int sy, int edge) {
      graphics.fill(sx - 2, sy - 2, sx + 18, sy + 18, edge);
      graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SOCKET);
   }

   @Override
   protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
      graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, TEXT, false);
      graphics.drawString(this.font, Component.translatable("screen.realisticnightvision.tube_calibrator.tube"), 8, TubeCalibratorMenu.TUBE_Y + 4, TEXT_DIM, false);
      for (int i = 0; i < TubeGrade.values().length; i++) {
         TubeGrade grade = TubeGrade.byIndex(i);
         int ry = TubeCalibratorMenu.GRADE_Y + i * (TubeCalibratorMenu.GRADE_HEIGHT + 1) + 1;
         boolean available = this.menu.available(i);
         int color = !available ? 0xFF3A4048 : i == this.menu.selectedGrade() ? TEXT : 0xFF8A97A3;
         graphics.drawString(this.font, grade.fomMin() + "-" + grade.fomMax(), TubeCalibratorMenu.GRADE_X + 5, ry, color, false);
         graphics.drawString(this.font, grade.gainMin() / 1000 + "-" + grade.gainMax() / 1000 + "k", TubeCalibratorMenu.GRADE_X + 66, ry, color, false);
         // Cost: diamonds, then gold (right-aligned).
         int right = TubeCalibratorMenu.GRADE_X + TubeCalibratorMenu.GRADE_WIDTH - 4;
         if (grade.goldCost() > 0) {
            String gold = grade.goldCost() + "●";
            right -= this.font.width(gold);
            graphics.drawString(this.font, gold, right, ry, !available ? 0xFF3A4048 : this.menu.gold() >= grade.goldCost() ? GOLD : 0xFF6E5E2E, false);
            right -= 3;
         }
         String cost = grade.cost() + "◆";
         graphics.drawString(this.font, cost, right - this.font.width(cost), ry,
            !available ? 0xFF3A4048 : this.menu.diamonds() >= grade.cost() ? DIAMOND : 0xFF3E6E6B, false);
      }
      Component process = Component.translatable("screen.realisticnightvision.tube_calibrator.process");
      graphics.drawString(this.font, process, TubeCalibratorMenu.PROCESS_X + (TubeCalibratorMenu.PROCESS_WIDTH - this.font.width(process)) / 2,
         TubeCalibratorMenu.PROCESS_Y + 4, this.menu.canCalibrate() ? TEXT : TEXT_DIM, false);
      Component status = this.status();
      graphics.drawWordWrap(this.font, status, TubeCalibratorMenu.PROCESS_X, TubeCalibratorMenu.PROCESS_Y + 20, TubeCalibratorMenu.PROCESS_WIDTH, TEXT_DIM);
      graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, TEXT_DIM, false);
   }

   private Component status() {
      ItemStack tube = this.menu.tube();
      if (tube.isEmpty()) {
         return Component.translatable("screen.realisticnightvision.tube_calibrator.insert");
      }
      if (!(tube.getItem() instanceof com.victoryfirestudios.realisticnightvision.UnfinishedTubeItem)) {
         return Component.translatable("screen.realisticnightvision.tube_calibrator.done");
      }
      if (this.menu.selectedGrade() < 0 || !this.menu.available(this.menu.selectedGrade())) {
         return Component.translatable("screen.realisticnightvision.tube_calibrator.select");
      }
      TubeGrade grade = TubeGrade.byIndex(this.menu.selectedGrade());
      return this.menu.diamonds() < grade.cost() || this.menu.gold() < grade.goldCost()
         ? Component.translatable("screen.realisticnightvision.tube_calibrator.need", grade.cost(), grade.goldCost())
         : Component.translatable("screen.realisticnightvision.tube_calibrator.ready");
   }
}
