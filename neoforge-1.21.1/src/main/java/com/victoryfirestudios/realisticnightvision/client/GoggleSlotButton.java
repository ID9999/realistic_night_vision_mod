package com.victoryfirestudios.realisticnightvision.client;

import com.victoryfirestudios.realisticnightvision.CuriosCompat;
import java.lang.reflect.Method;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * A small settings button on the night vision goggle slot (the Curios "nvg" slot): opens {@link GoggleSettingsScreen}.
 * Drawn and clicked through screen events, so it follows the slot wherever Curios places it.
 */
public final class GoggleSlotButton {
   private static final int SIZE = 7;
   @Nullable
   private static Method getIdentifier;
   private static boolean reflectionFailed;

   private GoggleSlotButton() {
   }

   public static void onRender(ScreenEvent.Render.Post event) {
      if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
         return;
      }
      Slot slot = goggleSlot(screen);
      if (slot == null) {
         return;
      }
      int x = buttonX(screen, slot);
      int y = buttonY(screen, slot);
      boolean hovered = inside(event.getMouseX(), event.getMouseY(), x, y);
      GuiGraphics graphics = event.getGuiGraphics();
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, 400.0F);
      graphics.fill(x, y, x + SIZE, y + SIZE, 0xFF2B2B2B);
      graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, hovered ? 0xFFB8B8B8 : 0xFF8B8B8B);
      // A tiny cog: centre dot with four teeth.
      int c = 0xFF2B2B2B;
      graphics.fill(x + 3, y + 1, x + 4, y + 6, c);
      graphics.fill(x + 1, y + 3, x + 6, y + 4, c);
      graphics.fill(x + 2, y + 2, x + 5, y + 5, c);
      graphics.fill(x + 3, y + 3, x + 4, y + 4, hovered ? 0xFFB8B8B8 : 0xFF8B8B8B);
      graphics.pose().popPose();
      if (hovered) {
         graphics.renderTooltip(Minecraft.getInstance().font, Component.translatable("screen.realisticnightvision.goggle_settings"),
            (int)event.getMouseX(), (int)event.getMouseY());
      }
   }

   public static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
      if (event.getButton() != 0 || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
         return;
      }
      Slot slot = goggleSlot(screen);
      if (slot != null && inside(event.getMouseX(), event.getMouseY(), buttonX(screen, slot), buttonY(screen, slot))) {
         // The settings are a server menu (they hold the clip-on slot).
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.getConnection() != null) {
            com.victoryfirestudios.realisticnightvision.GogglePoseNetwork.sendOpenSettings(minecraft.getConnection());
         }
         event.setCanceled(true);
      }
   }

   private static int buttonX(AbstractContainerScreen<?> screen, Slot slot) {
      // Top-left corner: the top-right one holds Curios' own render toggle.
      return screen.getGuiLeft() + slot.x - 2;
   }

   private static int buttonY(AbstractContainerScreen<?> screen, Slot slot) {
      return screen.getGuiTop() + slot.y - 2;
   }

   private static boolean inside(double mouseX, double mouseY, int x, int y) {
      return mouseX >= x && mouseX < x + SIZE && mouseY >= y && mouseY < y + SIZE;
   }

   /** The (non-cosmetic) Curios goggle slot shown in this screen, or null. */
   @Nullable
   private static Slot goggleSlot(AbstractContainerScreen<?> screen) {
      if (!CuriosCompat.isLoaded() || reflectionFailed) {
         return null;
      }
      for (Slot slot : screen.getMenu().slots) {
         if (!slot.isActive() || !slot.getClass().getName().endsWith(".CurioSlot")) {
            continue;
         }
         try {
            if (getIdentifier == null) {
               getIdentifier = slot.getClass().getMethod("getIdentifier");
            }
            if (CuriosCompat.SLOT.equals(getIdentifier.invoke(slot))) {
               return slot;
            }
         } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionFailed = true;
            return null;
         }
      }
      return null;
   }
}
