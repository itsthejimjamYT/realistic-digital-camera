package com.itsthejimjam.realcamera.print;

import java.util.Optional;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.5
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/** A printed photo. Right-click a wall to hang it; the tooltip shows the picture. */
public class PrintItem extends Item {

	/** The picture in the tooltip. */
	public record Picture(Print print) implements TooltipComponent {
	}

	public PrintItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		ItemStack stack = context.getItemInHand();
		Print print = stack.get(PhotoMode.PRINT);
		Direction face = context.getClickedFace();
		if (print == null || face.getAxis().isVertical()) {
			return InteractionResult.PASS;
		}
		BlockPos pos = context.getClickedPos().relative(face);
		Player player = context.getPlayer();
		if (player != null && !player.mayUseItemAt(pos, face, stack)) {
			return InteractionResult.FAIL;
		}
		Level level = context.getLevel();
		PrintEntity entity = new PrintEntity(level, pos, face, stack.copyWithCount(1));
		if (!entity.survives()) {
			if (player != null && level.isClientSide()) {
				Component text = Component.translatable("item.realcamera.print.no_room", print.blocksWide(), print.blocksHigh());
				//? if >=26.1 {
				player.sendOverlayMessage(text);
				//?} else
				/*player.displayClientMessage(text, true);*/
			}
			return InteractionResult.CONSUME;
		}
		if (!level.isClientSide()) {
			entity.playPlacementSound();
			level.gameEvent(player, GameEvent.ENTITY_PLACE, entity.position());
			level.addFreshEntity(entity);
		}
		stack.consume(1, player);
		return InteractionResult.SUCCESS;
	}

	@Override
	public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
		return Optional.ofNullable(stack.get(PhotoMode.PRINT)).map(Picture::new);
	}

	@Override
	//? if >=1.21.5 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> builder, TooltipFlag flag) {
	//?} else {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
		Consumer<Component> builder = tooltip::add;
	*///?}
		Print print = stack.get(PhotoMode.PRINT);
		if (print == null) {
			return;
		}
		builder.accept(Component.translatable("item.realcamera.print.size", print.blocksWide(), print.blocksHigh())
				.withStyle(ChatFormatting.GRAY));
		if (!print.frame().isEmpty()) {
			net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(print.frame());
			if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)) {
				builder.accept(Component.translatable("item.realcamera.print.frame",
						new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id)).getHoverName())
						.withStyle(ChatFormatting.GRAY));
			}
		}
		if (!print.by().isEmpty()) {
			builder.accept(Component.translatable("item.realcamera.print.by", print.by(), print.day())
					.withStyle(ChatFormatting.GRAY));
		}
	}
}
