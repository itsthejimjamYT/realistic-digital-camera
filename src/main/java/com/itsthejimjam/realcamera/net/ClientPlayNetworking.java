//? if !fabric {
/*package com.itsthejimjam.realcamera.net;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.Worlds;
import com.itsthejimjam.realcamera.print.Chunks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/^* NeoForge and Forge: the player's side of Fabric API's messages as realcamera uses it, over {@link Wire}. Handlers run on the game's thread. ^/
public final class ClientPlayNetworking {

	public record Context(Minecraft client, LocalPlayer player) {
	}

	public interface PlayPayloadHandler<T extends CustomPacketPayload> {
		void receive(T payload, Context context);
	}

	private static final Map<Identifier, Consumer<byte[]>> HANDLERS = new HashMap<>();

	private ClientPlayNetworking() {
	}

	public static <T extends CustomPacketPayload> void registerGlobalReceiver(CustomPacketPayload.Type<T> type, PlayPayloadHandler<T> handler) {
		Wire.atPlayer = ClientPlayNetworking::arrived;
		HANDLERS.put(type.id(), data -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				T payload = Chunks.decode(PayloadTypeRegistry.clientboundPlay().<T>codec(type.id()), data, Worlds.of(mc.player).registryAccess());
				handler.receive(payload, new Context(mc, mc.player));
			}
		});
	}

	public static <T extends CustomPacketPayload> void send(T payload) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) {
			return;
		}
		Identifier id = payload.type().id();
		Wire.toWorld(mc.getConnection().getConnection(), id,
				Chunks.encode(PayloadTypeRegistry.serverboundPlay().<T>codec(id), payload, Worlds.of(mc.player).registryAccess()));
	}

	private static void arrived(Identifier id, byte[] data) {
		Consumer<byte[]> handler = HANDLERS.get(id);
		if (handler != null) {
			handler.accept(data);
		}
	}
}
*///?}
