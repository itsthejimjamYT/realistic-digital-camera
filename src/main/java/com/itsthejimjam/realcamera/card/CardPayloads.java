package com.itsthejimjam.realcamera.card;

import java.util.Optional;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;
import com.itsthejimjam.realcamera.menu.EditingStationMenu;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The messages that keep memory cards: a photo was taken, a photo is taken off the card in the editing station. */
public final class CardPayloads {

	private CardPayloads() {
	}

	/** Player to world: this photo was saved. {@code tripod} = the camera on that stand took it; {@code drone} = the drone did. */
	public record Taken(Optional<BlockPos> tripod, boolean drone, String name) implements CustomPacketPayload {
		public static final Type<Taken> TYPE = new Type<>(PhotoMode.id("photo_taken"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Taken> CODEC = StreamCodec.composite(
				ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Taken::tripod,
				ByteBufCodecs.BOOL, Taken::drone,
				ByteBufCodecs.stringUtf8(MemoryCard.MAX_NAME), Taken::name,
				Taken::new);

		@Override
		public Type<Taken> type() {
			return TYPE;
		}
	}

	/** Player to world: take this photo off the card in the open station. */
	public record Remove(int containerId, String name) implements CustomPacketPayload {
		public static final Type<Remove> TYPE = new Type<>(PhotoMode.id("card_remove"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Remove::containerId,
				ByteBufCodecs.stringUtf8(MemoryCard.MAX_NAME), Remove::name,
				Remove::new);

		@Override
		public Type<Remove> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Taken.TYPE, Taken.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Remove.TYPE, Remove.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Taken.TYPE, (payload, context) -> {
			if (MemoryCard.goodName(payload.name())) {
				record(context.player(), payload);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Remove.TYPE, (payload, context) -> {
			if (context.player().containerMenu instanceof EditingStationMenu menu
					&& menu.containerId == payload.containerId() && menu.stillValid(context.player())) {
				menu.removePhoto(payload.name());
			}
		});
	}

	private static void record(ServerPlayer player, Taken taken) {
		if (taken.tripod().isPresent()) {
			BlockPos pos = taken.tripod().get();
			if (player.level().isLoaded(pos) && player.level().getBlockEntity(pos) instanceof TripodBlockEntity be
					&& player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) < 4096.0) {
				ItemStack camera = be.getCamera().copy();
				if (onCamera(camera, taken.name())) {
					be.setCamera(camera);
					return;
				}
			}
		}
		Inventory inv = player.getInventory();
		if (!taken.drone()) {
			if (onCamera(player.getMainHandItem(), taken.name())) {
				return;
			}
			// the photo was saved after the camera was put away
			for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
				if (onCamera(inv.getItem(i), taken.name())) {
					return;
				}
			}
		}
		ItemStack loose = looseCard(inv);
		if (!loose.isEmpty()) {
			MemoryCard.add(loose, taken.name());
		}
	}

	private static boolean onCamera(ItemStack body, String name) {
		if (!PhotoMode.isCameraBody(body)) {
			return false;
		}
		NonNullList<ItemStack> gear = PhotoMode.loadoutContents(body);
		ItemStack card = gear.get(PhotoMode.SLOT_CARD);
		if (card.isEmpty()) {
			return false;
		}
		card = card.copy();
		MemoryCard.add(card, name);
		gear.set(PhotoMode.SLOT_CARD, card);
		PhotoMode.setLoadout(body, gear);
		return true;
	}

	/** The card the drone records on: the first in the player's pockets with room, else the first full one, else none. */
	public static ItemStack looseCard(Inventory inv) {
		ItemStack full = ItemStack.EMPTY;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = inv.getItem(i);
			if (MemoryCard.is(stack)) {
				if (MemoryCard.room(stack) > 0) {
					return stack;
				}
				if (full.isEmpty()) {
					full = stack;
				}
			}
		}
		return full;
	}
}
