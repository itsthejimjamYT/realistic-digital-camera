//? if !fabric {
/*package com.itsthejimjam.realcamera.net;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/^* NeoForge and Forge: the codec of each of realcamera's messages, by its name, one table each way (the calls are Fabric API's). ^/
public final class PayloadTypeRegistry {

	private static final PayloadTypeRegistry UP = new PayloadTypeRegistry(), DOWN = new PayloadTypeRegistry();

	private final Map<Identifier, StreamCodec<RegistryFriendlyByteBuf, ?>> codecs = new HashMap<>();

	// (two names each: Fabric API's from 26.1 and before)
	public static PayloadTypeRegistry serverboundPlay() {
		return UP;
	}

	public static PayloadTypeRegistry playC2S() {
		return UP;
	}

	public static PayloadTypeRegistry clientboundPlay() {
		return DOWN;
	}

	public static PayloadTypeRegistry playS2C() {
		return DOWN;
	}

	public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
		codecs.put(type.id(), codec);
	}

	@SuppressWarnings("unchecked")
	<T> StreamCodec<RegistryFriendlyByteBuf, T> codec(Identifier id) {
		StreamCodec<RegistryFriendlyByteBuf, ?> codec = codecs.get(id);
		if (codec == null) {
			throw new IllegalStateException("realcamera: no codec registered for message " + id);
		}
		return (StreamCodec<RegistryFriendlyByteBuf, T>) codec;
	}
}
*///?}
