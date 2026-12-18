package com.victoryfirestudios.realisticnightvision;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Creative only: right-click to set how dark the world gets for everyone. */
public final class DarknessControllerItem extends Item {
   public DarknessControllerItem(Item.Properties properties) {
      super(properties);
   }

   @Override
   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (level.isClientSide) {
         com.victoryfirestudios.realisticnightvision.client.DarknessControllerScreen.open();
      }
      return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
   }

   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
      tooltip.add(Component.translatable("tooltip.realisticnightvision.darkness_controller").withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.darkness_controller.current",
         String.format(Locale.ROOT, "%.0f", WorldDarkness.darkness() * 100.0F)).withStyle(ChatFormatting.DARK_GRAY));
   }
}
