//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy.net;

import com.itsthejimjam.realcamera.legacy.CustomPacketPayload;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/^*
 * Minecraft before 1.20.5: the server side of Fabric's message API as realcamera uses it from 1.20.5, on Fabric's buffer
 * channels: read on the network thread, handled on the server's, as Fabric does it there.
 ^/
public final class ServerPlayNetworking {

	public record Context(MinecraftServer server, ServerPlayer player) {
	}

	public interface PlayPayloadHandler<T extends CustomPacketPayload> {
		void receive(T payload, Context context);
	}

	private ServerPlayNetworking() {
	}

	public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
		return net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(type.id(),
				(server, player, listener, buf, sender) -> {
					T payload = PayloadTypeRegistry.read(PayloadTypeRegistry.playC2S(), type.id(), buf);
					server.execute(() -> handler.receive(payload, new Context(server, player)));
				});
	}

	public static void send(ServerPlayer player, CustomPacketPayload payload) {
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, payload.type().id(),
				PayloadTypeRegistry.write(PayloadTypeRegistry.playS2C(), payload));
	}
}
*///?}
