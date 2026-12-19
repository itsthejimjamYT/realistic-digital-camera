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

	//? if <1.20.5 {
	/*// before 1.20.5 one use() (1.20.5 calls useWithoutItem for the main hand after the item's own default pass)
	@Override
	public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand,
			BlockHitResult hit) {
		return useWithoutItem(state, level, pos, player, hit);
	}
	*///?}

	//? if >=1.20.5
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
