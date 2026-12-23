//? if !fabric {
/*package com.itsthejimjam.realcamera.net;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import com.itsthejimjam.realcamera.Worlds;
import com.itsthejimjam.realcamera.print.Chunks;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/^* NeoForge and Forge: the world's side of Fabric API's messages as realcamera uses it, over {@link Wire}. Handlers run on the server's thread. ^/
public final class ServerPlayNetworking {

	public record Context(MinecraftServer server, ServerPlayer player) {
	}

	public interface PlayPayloadHandler<T extends CustomPacketPayload> {
		void receive(T payload, Context context);
	}

	private static final Map<Identifier, BiConsumer<byte[], ServerPlayer>> HANDLERS = new HashMap<>();

	private ServerPlayNetworking() {
	}

	public static <T extends CustomPacketPayload> void registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
		HANDLERS.put(type.id(), (data, player) -> {
			T payload = Chunks.decode(PayloadTypeRegistry.serverboundPlay().<T>codec(type.id()), data, Worlds.of(player).registryAccess());
			handler.receive(payload, new Context(Worlds.of(player).getServer(), player));
		});
	}

	public static <T extends CustomPacketPayload> void send(ServerPlayer player, T payload) {
		Identifier id = payload.type().id();
		Wire.toPlayer(player, id, Chunks.encode(PayloadTypeRegistry.clientboundPlay().<T>codec(id), payload, Worlds.of(player).registryAccess()));
	}

	static void arrived(Identifier id, byte[] data, ServerPlayer player) {
		BiConsumer<byte[], ServerPlayer> handler = HANDLERS.get(id);
		if (handler != null) {
			handler.accept(data, player);
		}
	}
}
*///?}
