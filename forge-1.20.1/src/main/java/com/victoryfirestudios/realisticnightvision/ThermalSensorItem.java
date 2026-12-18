package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.level.Level;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A thermal imaging sensor (microbolometer core): its resolution and refresh rate are shown in the description. */
public class ThermalSensorItem extends Item {
   private final int width;
   private final int height;
   private final int refreshRate;

   public ThermalSensorItem(int width, int height, int refreshRate, Properties properties) {
      super(properties);
      this.width = width;
      this.height = height;
      this.refreshRate = refreshRate;
   }

   public int width() {
      return this.width;
   }

   public int height() {
      return this.height;
   }

   public int refreshRate() {
      return this.refreshRate;
   }

   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
      super.appendHoverText(stack, context, tooltip, flag);
      tooltip.add(Component.translatable("tooltip.realisticnightvision.sensor.resolution", this.width, this.height).withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.sensor.refresh", this.refreshRate).withStyle(ChatFormatting.GRAY));
   }
}
