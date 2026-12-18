package com.victoryfirestudios.realisticnightvision;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The tube calibrator: calibrates unfinished image intensifier tubes to a chosen spec grade. */
public class TubeCalibratorBlock extends NvgWorkbenchBlock {
   static final Component CALIBRATOR_TITLE = Component.translatable("container.realisticnightvision.tube_calibrator");

   public TubeCalibratorBlock(Properties properties) {
      super(properties);
   }

   @Override
   public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
      if (!level.isClientSide) {
         player.openMenu(new SimpleMenuProvider(
            (id, inventory, ignored) -> new TubeCalibratorMenu(id, inventory, ContainerLevelAccess.create(level, pos)), CALIBRATOR_TITLE
         ));
      }
      return InteractionResult.sidedSuccess(level.isClientSide);
   }
}
