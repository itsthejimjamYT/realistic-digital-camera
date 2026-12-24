package com.itsthejimjam.realcamera.card;

import java.util.Optional;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;
import com.itsthejimjam.realcamera.menu.EditingStationMenu;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The messages that keep memory cards: a photo was taken, photos are taken off the card in the editing station or in the camera. */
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

	/** Player to world: take this photo off the card in the open station; an empty name = all of them (format). */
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

	/** Player to world: take this photo off the card of the camera in use (as {@link Taken} says which); an empty name = format. */
	public record Erase(Optional<BlockPos> tripod, boolean drone, String name) implements CustomPacketPayload {
		public static final Type<Erase> TYPE = new Type<>(PhotoMode.id("card_erase"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Erase> CODEC = StreamCodec.composite(
				ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Erase::tripod,
				ByteBufCodecs.BOOL, Erase::drone,
				ByteBufCodecs.stringUtf8(MemoryCard.MAX_NAME), Erase::name,
				Erase::new);

		@Override
		public Type<Erase> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Erase.TYPE, Erase.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Erase.TYPE, (payload, context) -> {
			if (payload.name().isEmpty() || MemoryCard.goodName(payload.name())) {
				onCard(context.player(), payload.tripod(), payload.drone(), !payload.name().isEmpty(),
						card -> MemoryCard.erase(card, payload.name()), card -> payload.name().isEmpty() || MemoryCard.photos(card).contains(payload.name()));
			}
		});
		PayloadTypeRegistry.serverboundPlay().register(Taken.TYPE, Taken.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Remove.TYPE, Remove.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Taken.TYPE, (payload, context) -> {
			if (MemoryCard.goodName(payload.name())) {
				onCard(context.player(), payload.tripod(), payload.drone(), true, card -> MemoryCard.add(card, payload.name()), card -> true);
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Remove.TYPE, (payload, context) -> {
			if (context.player().containerMenu instanceof EditingStationMenu menu
					&& menu.containerId == payload.containerId() && menu.stillValid(context.player())) {
				menu.removePhoto(payload.name());
			}
		});
	}

	/**
	 * Change the card of the camera in use: the one on the stand, else the camera body or drone in the hand. {@code search}: also
	 * look through the pockets (a photo saved after the camera was put away).
	 */
	private static void onCard(ServerPlayer player, Optional<BlockPos> tripod, boolean drone, boolean search,
			java.util.function.Consumer<ItemStack> change, java.util.function.Predicate<ItemStack> which) {
		if (tripod.isPresent()) {
			BlockPos pos = tripod.get();
			if (com.itsthejimjam.realcamera.Worlds.of(player).isLoaded(pos) && com.itsthejimjam.realcamera.Worlds.of(player).getBlockEntity(pos) instanceof TripodBlockEntity be
					&& player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) < 4096.0) {
				ItemStack camera = be.getCamera().copy();
				if (inHolder(camera, false, change, which)) {
					be.setCamera(camera);
					return;
				}
			}
		}
		Inventory inv = player.getInventory();
		if (inHolder(player.getMainHandItem(), drone, change, which)) {
			return;
		}
		if (search && (inHolder(player.getOffhandItem(), drone, change, which) || inHolder(player.containerMenu.getCarried(), drone, change, which))) {
			return;
		}
		if (search && player.containerMenu instanceof EditingStationMenu menu && inHolder(menu.holder(), drone, change, which)) {
			return;
		}
		for (int i = 0; search && i < Inventory.INVENTORY_SIZE; i++) {
			if (inHolder(inv.getItem(i), drone, change, which)) {
				return;
			}
		}
	}

	/** Change the card inside this camera body (or drone); false when it is not one or holds no card. */
	private static boolean inHolder(ItemStack holder, boolean drone, java.util.function.Consumer<ItemStack> change,
			java.util.function.Predicate<ItemStack> which) {
		if (drone ? !PhotoMode.isDrone(holder) : !PhotoMode.isCameraBody(holder)) {
			return false;
		}
		ItemStack card = PhotoMode.loadoutCard(holder);
		return !card.isEmpty() && which.test(card) && MemoryCard.change(holder, change);
	}

	/** The first card in the player's pockets with room, else the first full one, else none. Nothing records on it (the drone did once). */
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
