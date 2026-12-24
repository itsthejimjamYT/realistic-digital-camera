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
//? if neoforge && <1.21 {
/*import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
*///?} else if forge && >=1.19 && <1.21.4
/*import net.minecraftforge.client.extensions.common.IClientItemExtensions;*/

/** A printed photo. Right-click a wall to hang it, the top of a block to stand it there; the tooltip shows the picture. */
public class PrintItem extends Item {

	/** The picture in the tooltip. */
	public record Picture(Print print) implements TooltipComponent {
	}

	public PrintItem(Properties properties) {
		super(properties);
	}

	//? if (neoforge && <1.21) || (forge && >=1.19 && <1.21.4) {
	/*@Override
	public void initializeClient(Consumer<IClientItemExtensions> with) {
		with.accept(com.itsthejimjam.realcamera.client.print.PrintStackRenderer.LOOK);
	}
	*///?} else if forge && <1.19 {
	/*@Override
	public void initializeClient(Consumer<net.minecraftforge.client.IItemRenderProperties> with) {
		with.accept(com.itsthejimjam.realcamera.client.print.PrintStackRenderer.LOOK);
	}
	*///?}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		ItemStack stack = context.getItemInHand();
		Print print = com.itsthejimjam.realcamera.Comp.get(stack, PhotoMode.PRINT);
		Direction face = context.getClickedFace();
		if (print == null || face == Direction.DOWN) {
			return InteractionResult.PASS;
		}
		BlockPos pos = context.getClickedPos().relative(face);
		Player player = context.getPlayer();
		if (player != null && !player.mayUseItemAt(pos, face, stack)) {
			return InteractionResult.FAIL;
		}
		Level level = context.getLevel();
		PrintEntity entity = PrintEntity.at(level, context.getClickedPos(), face, context.getClickLocation(), context.getRotation(),
				com.itsthejimjam.realcamera.Comp.one(stack));
		if (!entity.survives()) {
			if (player != null && level.isClientSide()) {
				PrintEntity.tell(player, face == Direction.UP ? Component.translatable("item.realcamera.print.no_room_stand")
						: Component.translatable("item.realcamera.print.no_room", print.blocksWide(), print.blocksHigh()));
			}
			return InteractionResult.CONSUME;
		}
		if (!level.isClientSide()) {
			entity.playPlacementSound();
			//? if >=1.19 {
			level.gameEvent(player, GameEvent.ENTITY_PLACE, entity.position());
			//?} else
			/*level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);*/
			level.addFreshEntity(entity);
		}
		//? if >=1.20.5 {
		stack.consume(1, player);
		//?} else {
		/*if (player == null || !player.hasInfiniteMaterials()) {
			stack.shrink(1);
		}
		*///?}
		return InteractionResult.SUCCESS;
	}

	@Override
	public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
		return Optional.ofNullable(com.itsthejimjam.realcamera.Comp.get(stack, PhotoMode.PRINT)).map(Picture::new);
	}

	@Override
	//? if >=1.21.5 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> builder, TooltipFlag flag) {
	//?} else if >=1.20.5 {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
		Consumer<Component> builder = tooltip::add;
	*///?} else {
	/*public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, java.util.List<Component> tooltip, TooltipFlag flag) {
		Consumer<Component> builder = tooltip::add;
	*///?}
		Print print = com.itsthejimjam.realcamera.Comp.get(stack, PhotoMode.PRINT);
		if (print == null) {
			return;
		}
		builder.accept(Print.sizeText(print.pixelW(), print.pixelH(), print.size()).copy()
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
