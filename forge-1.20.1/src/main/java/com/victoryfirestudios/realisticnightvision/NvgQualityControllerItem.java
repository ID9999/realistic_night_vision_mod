package com.victoryfirestudios.realisticnightvision;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Creative only: right-click to set the quality of the night vision image for everyone. */
public final class NvgQualityControllerItem extends Item {
   public NvgQualityControllerItem(Item.Properties properties) {
      super(properties);
   }

   @Override
   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (level.isClientSide) {
         com.victoryfirestudios.realisticnightvision.client.NvgQualityControllerScreen.open();
      }
      return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
   }

   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
      tooltip.add(Component.translatable("tooltip.realisticnightvision.nvg_quality_controller").withStyle(ChatFormatting.GRAY));
   }
}
