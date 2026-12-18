package com.itsthejimjam.realcamera.print;

import java.util.UUID;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.menu.EditingStationMenu;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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

	public static void register() {
		int limit = PhotoStore.MAX_BYTES + 1024;
		PayloadTypeRegistry.serverboundPlay().registerLarge(Make.TYPE, Make.CODEC, limit);
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().registerLarge(Photo.TYPE, Photo.CODEC, limit);

		ServerPlayNetworking.registerGlobalReceiver(Make.TYPE, (payload, context) -> {
			if (context.player().containerMenu instanceof EditingStationMenu menu
					&& menu.containerId == payload.containerId() && menu.stillValid(context.player())) {
				menu.print(context.player(), payload.size(), payload.jpeg());
			}
		});
		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (payload, context) -> {
			MinecraftServer server = context.player().level().getServer();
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
						ServerPlayNetworking.send(context.player(), new Photo(payload.photo(), found));
					}
				});
			});
		});
	}
}
