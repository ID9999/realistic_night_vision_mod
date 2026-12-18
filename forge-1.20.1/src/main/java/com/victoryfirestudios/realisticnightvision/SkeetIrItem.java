package com.victoryfirestudios.realisticnightvision;

import net.minecraft.world.level.Level;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Skeet IR: a thermal monocular. It isn't worn on its own: it goes on the dual bridge mount (in the goggle settings),
 * next to a second one or a night vision monocular. Its image is white hot or black hot (set in the goggle settings).
 */
public class SkeetIrItem extends Item {
   /** Horizontal field of view (degrees) and refresh rate (Hz). */
   public static final float FIELD_OF_VIEW = 28.1F;
   public static final int REFRESH_RATE = 60;

   public SkeetIrItem(Properties properties) {
      super(properties);
   }

   @Override
   public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
      consumer.accept(com.victoryfirestudios.realisticnightvision.port.HeldModel.extensions());
   }

   @Override
   public void appendHoverText(ItemStack stack, @javax.annotation.Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
      super.appendHoverText(stack, context, tooltip, flag);
      tooltip.add(Component.translatable("tooltip.realisticnightvision.skeet_ir.specs", String.valueOf(FIELD_OF_VIEW), REFRESH_RATE)
         .withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable(Bridge.blackHot(stack)
            ? "tooltip.realisticnightvision.thermal.black_hot" : "tooltip.realisticnightvision.thermal.white_hot")
         .withStyle(ChatFormatting.GRAY));
      tooltip.add(Component.translatable("tooltip.realisticnightvision.skeet_ir.mount").withStyle(ChatFormatting.DARK_GRAY));
   }
}
