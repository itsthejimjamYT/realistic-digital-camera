//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy.net;

import com.itsthejimjam.realcamera.legacy.CustomPacketPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/^* Minecraft before 1.20.5: the player's side of Fabric's message API as realcamera uses it from 1.20.5 (see ServerPlayNetworking). ^/
public final class ClientPlayNetworking {

	public record Context(Minecraft client, LocalPlayer player) {
	}

	public interface PlayPayloadHandler<T extends CustomPacketPayload> {
		void receive(T payload, Context context);
	}

	private ClientPlayNetworking() {
	}

	public static <T extends CustomPacketPayload> boolean registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
		return net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(type.id(),
				(client, listener, buf, sender) -> {
					T payload = PayloadTypeRegistry.read(PayloadTypeRegistry.playS2C(), type.id(), buf);
					client.execute(() -> handler.receive(payload, new Context(client, client.player)));
				});
	}

	public static void send(CustomPacketPayload payload) {
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(payload.type().id(),
				PayloadTypeRegistry.write(PayloadTypeRegistry.playC2S(), payload));
	}
}
*///?}
