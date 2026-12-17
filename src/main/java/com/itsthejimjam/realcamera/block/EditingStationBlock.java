package com.itsthejimjam.realcamera.block;

import com.itsthejimjam.realcamera.menu.EditingStationMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Where photos are printed (and later edited). Holds nothing itself: what is left in it goes back to the player. */
public class EditingStationBlock extends Block {

	public EditingStationBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
			Player player, BlockHitResult hit) {
		if (!level.isClientSide()) {
			player.openMenu(new SimpleMenuProvider(
					(id, inv, p) -> new EditingStationMenu(id, inv, ContainerLevelAccess.create(level, pos)),
					Component.translatable("container.realcamera.editing_station")));
		}
		return InteractionResult.SUCCESS;
	}
}
