package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.NvgWorkbenchMenu;
import com.victoryfirestudios.realisticnightvision.Tubes;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The NVG workbench: a dark, technical assembly panel. The housing goes in at the top; below it, wired to it, one
 * socket per tube the housing takes, laid out like its optics.
 */
public class NvgWorkbenchScreen extends AbstractContainerScreen<NvgWorkbenchMenu> {
   private static final ResourceLocation HOUSING_ICON = new ResourceLocation("realisticnightvision", "textures/slot/nvg.png");
   private static final ResourceLocation TUBE_ICON = new ResourceLocation("realisticnightvision", "textures/item/imageintensifier_item.png");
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

   public NvgWorkbenchScreen(NvgWorkbenchMenu menu, Inventory inventory, Component title) {
      super(menu, inventory, title);
      this.imageWidth = NvgWorkbenchMenu.WIDTH;
      this.imageHeight = NvgWorkbenchMenu.HEIGHT;
      this.inventoryLabelY = NvgWorkbenchMenu.INVENTORY_Y - 11;
      this.titleLabelY = 6;
   }

   @Override
   public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
      this.renderBackground(graphics);
      super.render(graphics, mouseX, mouseY, partialTick);
      this.renderTooltip(graphics, mouseX, mouseY);
   }

   @Override
   protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
      int x = this.leftPos;
      int y = this.topPos;
      int w = this.imageWidth;
      int h = this.imageHeight;
      // Body: near-black with a faint grid, a steel edge and a header strip.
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
      corners(graphics, x + 3, y + 3, w - 6, h - 6);
      // Assembly area.
      int areaTop = y + 19;
      int areaBottom = y + NvgWorkbenchMenu.INVENTORY_Y - 12;
      graphics.fill(x + 5, areaTop, x + w - 5, areaBottom, 0xC00D1014);
      outline(graphics, x + 5, areaTop, w - 10, areaBottom - areaTop, SOCKET_EDGE);

      int housingX = x + NvgWorkbenchMenu.HOUSING_X;
      int housingY = y + NvgWorkbenchMenu.HOUSING_Y;
      ItemStack housing = this.menu.housing();
      int tubes = this.menu.tubeCount();
      // Wiring from the housing to its tube sockets.
      if (tubes > 0) {
         int[] columns = NvgWorkbenchMenu.TUBE_X[tubes == 4 ? 2 : tubes - 1];
         int busY = y + NvgWorkbenchMenu.TUBE_Y - 9;
         graphics.fill(housingX + 7, housingY + 19, housingX + 9, busY + 1, ACCENT_DIM);
         graphics.fill(Math.min(housingX, x + columns[0]) + 7, busY, Math.max(housingX, x + columns[columns.length - 1]) + 9, busY + 2, ACCENT_DIM);
         for (int column : columns) {
            graphics.fill(x + column + 7, busY, x + column + 9, y + NvgWorkbenchMenu.TUBE_Y - 2, ACCENT_DIM);
         }
      }
      // Housing socket (larger, accented).
      graphics.fill(housingX - 4, housingY - 4, housingX + 20, housingY + 20, housing.isEmpty() ? SOCKET_EDGE : ACCENT);
      graphics.fill(housingX - 3, housingY - 3, housingX + 19, housingY + 19, SOCKET);
      if (housing.isEmpty()) {
         RenderSystem.enableBlend();
         graphics.setColor(1.0F, 1.0F, 1.0F, 0.55F);
         graphics.blit(HOUSING_ICON, housingX, housingY, 0, 0, 16, 16, 16, 16);
         graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
      // Tube sockets of this housing.
      if (tubes > 0) {
         int[] columns = NvgWorkbenchMenu.TUBE_X[tubes == 4 ? 2 : tubes - 1];
         for (int i = 0; i < columns.length; i++) {
            int sx = x + columns[i];
            int sy = y + NvgWorkbenchMenu.TUBE_Y;
            boolean fitted = this.menu.getSlot(NvgWorkbenchMenu.FIRST_TUBE_SLOT + slotOffset(tubes) + i).hasItem();
            graphics.fill(sx - 2, sy - 2, sx + 18, sy + 18, fitted ? ACCENT : SOCKET_EDGE);
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SOCKET);
            if (!fitted) {
               RenderSystem.enableBlend();
               graphics.setColor(1.0F, 1.0F, 1.0F, 0.22F);
               graphics.blit(TUBE_ICON, sx, sy, 16, 16, 0.0F, 0.0F, 64, 64, 64, 64);
               graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
         }
      }
      // Player inventory sockets.
      for (int row = 0; row < 4; row++) {
         int sy = y + NvgWorkbenchMenu.INVENTORY_Y + row * 18 + (row == 3 ? 4 : 0);
         for (int column = 0; column < 9; column++) {
            int sx = x + NvgWorkbenchMenu.INVENTORY_X + column * 18;
            graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, SOCKET_EDGE);
            graphics.fill(sx, sy, sx + 16, sy + 16, SOCKET);
         }
      }
   }

   /** Index of a layout's first tube slot among the tube slots (layouts of 1, 2 and 4 tubes, in that order). */
   private static int slotOffset(int tubes) {
      return switch (tubes) {
         case 1 -> 0;
         case 2 -> 1;
         default -> 3;
      };
   }

   @Override
   protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
      graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, TEXT, false);
      int tubes = this.menu.tubeCount();
      Component status;
      if (tubes == 0) {
         status = Component.translatable("screen.realisticnightvision.nvg_workbench.insert_housing");
      } else {
         int fitted = 0;
         for (int i = 0; i < tubes; i++) {
            fitted += this.menu.getSlot(NvgWorkbenchMenu.FIRST_TUBE_SLOT + slotOffset(tubes) + i).hasItem() ? 1 : 0;
         }
         status = Component.translatable("screen.realisticnightvision.nvg_workbench.tubes", fitted, tubes);
      }
      graphics.drawString(this.font, status, this.imageWidth - 8 - this.font.width(status), this.titleLabelY, fitted(tubes) ? ACCENT : TEXT_DIM, false);
      Component housingLabel = Component.translatable("screen.realisticnightvision.nvg_workbench.housing");
      graphics.drawString(this.font, housingLabel, NvgWorkbenchMenu.HOUSING_X + 26, NvgWorkbenchMenu.HOUSING_Y - 1, TEXT_DIM, false);
      if (tubes > 0) {
         // Name of the housing's model, right of its socket.
         ItemStack housing = this.menu.housing();
         Component model = Component.translatable("item.realisticnightvision." + com.victoryfirestudios.realisticnightvision.NightVisionGoggleType.fromStack(housing).id());
         graphics.drawString(this.font, model, NvgWorkbenchMenu.HOUSING_X + 26, NvgWorkbenchMenu.HOUSING_Y + 9, TEXT, false);
         int[] columns = NvgWorkbenchMenu.TUBE_X[tubes == 4 ? 2 : tubes - 1];
         for (int i = 0; i < columns.length; i++) {
            Component label = Component.translatable(Tubes.slotKey(tubes, i) + ".short");
            graphics.drawString(this.font, label, columns[i] + 8 - this.font.width(label) / 2, NvgWorkbenchMenu.TUBE_Y + 20, TEXT_DIM, false);
         }
      }
      graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, TEXT_DIM, false);
   }

   /** All tube sockets of the housing filled. */
   private boolean fitted(int tubes) {
      if (tubes == 0) {
         return false;
      }
      for (int i = 0; i < tubes; i++) {
         if (!this.menu.getSlot(NvgWorkbenchMenu.FIRST_TUBE_SLOT + slotOffset(tubes) + i).hasItem()) {
            return false;
         }
      }
      return true;
   }

   private static void outline(GuiGraphics graphics, int x, int y, int w, int h, int color) {
      graphics.fill(x, y, x + w, y + 1, color);
      graphics.fill(x, y + h - 1, x + w, y + h, color);
      graphics.fill(x, y, x + 1, y + h, color);
      graphics.fill(x + w - 1, y, x + w, y + h, color);
   }

   /** Small accent brackets in the panel's corners. */
   private static void corners(GuiGraphics graphics, int x, int y, int w, int h) {
      int l = 6;
      graphics.fill(x, y, x + l, y + 1, ACCENT);
      graphics.fill(x, y, x + 1, y + l, ACCENT);
      graphics.fill(x + w - l, y, x + w, y + 1, ACCENT);
      graphics.fill(x + w - 1, y, x + w, y + l, ACCENT);
      graphics.fill(x, y + h - 1, x + l, y + h, ACCENT);
      graphics.fill(x, y + h - l, x + 1, y + h, ACCENT);
      graphics.fill(x + w - l, y + h - 1, x + w, y + h, ACCENT);
      graphics.fill(x + w - 1, y + h - l, x + w, y + h, ACCENT);
   }
}
