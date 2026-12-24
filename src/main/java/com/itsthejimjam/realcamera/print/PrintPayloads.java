package com.itsthejimjam.realcamera.print;

import java.util.UUID;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.menu.EditingStationMenu;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
//? if >=1.20.5
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;

/** The messages that carry photos between the player's game and the world. */
public final class PrintPayloads {

	private PrintPayloads() {
	}

	/** Player to world: print this picture at the station that is open. */
	public record Make(int containerId, int size, byte[] jpeg) implements CustomPacketPayload {
		public static final Type<Make> TYPE = new Type<>(PhotoMode.id("make_print"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Make> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Make::containerId,
				ByteBufCodecs.VAR_INT, Make::size,
				ByteBufCodecs.byteArray(PhotoStore.MAX_BYTES), Make::jpeg,
				Make::new);

		@Override
		public Type<Make> type() {
			return TYPE;
		}
	}

	/** Player to world: send me the picture of a print I can see. */
	public record Ask(UUID photo) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = new Type<>(PhotoMode.id("ask_photo"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, Ask::photo, Ask::new);

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	/** World to player: the picture (empty when the world does not have it). */
	public record Photo(UUID photo, byte[] jpeg) implements CustomPacketPayload {
		public static final Type<Photo> TYPE = new Type<>(PhotoMode.id("photo"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Photo> CODEC = StreamCodec.composite(
				UUIDUtil.STREAM_CODEC, Photo::photo,
				ByteBufCodecs.byteArray(PhotoStore.MAX_BYTES), Photo::jpeg,
				Photo::new);

		@Override
		public Type<Photo> type() {
			return TYPE;
		}
	}

	/** Messages as big as a photo go whole (Fabric API's large messages); before 1.21.5, and on NeoForge and Forge, in parts ({@link Chunks}). */
	//? if fabric && >=1.21.5 {
	public static final boolean LARGE = true;
	//?} else
	/*public static final boolean LARGE = false;*/
	public static final int LIMIT = PhotoStore.MAX_BYTES + 1024;
	/** Parts from each player, by player. */
	private static final java.util.Map<UUID, Chunks.Joiner> FROM = new java.util.concurrent.ConcurrentHashMap<>();
	private static int streams;

	private static void make(net.minecraft.server.level.ServerPlayer player, Make payload) {
		if (player.containerMenu instanceof EditingStationMenu menu
				&& menu.containerId == payload.containerId() && menu.stillValid(player)) {
			menu.print(player, payload.size(), payload.jpeg());
		}
	}

	/** A photo to a player: whole, or in parts. */
	public static void send(net.minecraft.server.level.ServerPlayer player, Photo photo) {
		if (LARGE) {
			ServerPlayNetworking.send(player, photo);
			return;
		}
		java.util.List<byte[]> parts = Chunks.split(Chunks.encode(Photo.CODEC, photo, com.itsthejimjam.realcamera.Worlds.of(player).registryAccess()));
		int stream = ++streams;
		for (int i = 0; i < parts.size(); i++) {
			ServerPlayNetworking.send(player, new Chunks.Down(stream, i, parts.size(), parts.get(i)));
		}
	}

	/** A player left: the parts of a photo still on its way from them go. */
	public static void forget(UUID player) {
		FROM.remove(player);
	}

	public static void register() {
		//? if fabric && >=1.21.5 {
		PayloadTypeRegistry.serverboundPlay().registerLarge(Make.TYPE, Make.CODEC, LIMIT);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Photo.TYPE, Photo.CODEC, LIMIT);
		//?} else {
		/*PayloadTypeRegistry.serverboundPlay().register(Chunks.Up.TYPE, Chunks.Up.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Chunks.Down.TYPE, Chunks.Down.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Chunks.Up.TYPE, (part, context) -> {
			byte[] whole = FROM.computeIfAbsent(context.player().getUUID(), id -> new Chunks.Joiner(LIMIT))
					.add(part.stream(), part.index(), part.count(), part.data());
			if (whole != null) {
				make(context.player(), Chunks.decode(Make.CODEC, whole, com.itsthejimjam.realcamera.Worlds.of(context.player()).registryAccess()));
			}
		});
		//? if fabric {
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				forget(handler.getPlayer().getUUID()));
		//?}
		*///?}
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);

		//? if fabric && >=1.21.5
		ServerPlayNetworking.registerGlobalReceiver(Make.TYPE, (payload, context) -> make(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (payload, context) -> {
			MinecraftServer server = com.itsthejimjam.realcamera.Worlds.of(context.player()).getServer();
			java.nio.file.Path file = PhotoStore.file(server, payload.photo());   // here, on the server's thread
			Util.ioPool().execute(() -> {
				byte[] jpeg = null;
				try {
					jpeg = PhotoStore.load(file);
				} catch (Exception e) {
					PhotoMode.LOGGER.warn("[Photo Mode] could not read printed photo {}", payload.photo(), e);
				}
				byte[] found = jpeg == null ? new byte[0] : jpeg;
				server.execute(() -> {
					if (!context.player().hasDisconnected()) {
						send(context.player(), new Photo(payload.photo(), found));
					}
				});
			});
		});
	}
}
