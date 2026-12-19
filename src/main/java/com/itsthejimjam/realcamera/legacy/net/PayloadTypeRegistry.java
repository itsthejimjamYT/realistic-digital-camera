//? if <1.20.5 {
/*package com.itsthejimjam.realcamera.legacy.net;

import java.util.HashMap;
import java.util.Map;

import com.itsthejimjam.realcamera.legacy.CustomPacketPayload;
import com.itsthejimjam.realcamera.legacy.RegistryFriendlyByteBuf;
import com.itsthejimjam.realcamera.legacy.StreamCodec;

import net.minecraft.resources.ResourceLocation;

/^* Minecraft before 1.20.5: the codec of each of realcamera's messages, by its name, one table each way. ^/
public final class PayloadTypeRegistry {

	private static final PayloadTypeRegistry C2S = new PayloadTypeRegistry(), S2C = new PayloadTypeRegistry();

	private final Map<ResourceLocation, StreamCodec<? super RegistryFriendlyByteBuf, ?>> codecs = new HashMap<>();

	public static PayloadTypeRegistry playC2S() {
		return C2S;
	}

	public static PayloadTypeRegistry playS2C() {
		return S2C;
	}

	public <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
		codecs.put(type.id(), codec);
	}

	@SuppressWarnings("unchecked")
	<T> StreamCodec<? super RegistryFriendlyByteBuf, T> codec(ResourceLocation id) {
		StreamCodec<? super RegistryFriendlyByteBuf, ?> codec = codecs.get(id);
		if (codec == null) {
			throw new IllegalStateException("realcamera: no codec registered for message " + id);
		}
		return (StreamCodec<? super RegistryFriendlyByteBuf, T>) codec;
	}

	static <T extends CustomPacketPayload> net.minecraft.network.FriendlyByteBuf write(PayloadTypeRegistry table, T payload) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), null);
		table.<T>codec(payload.type().id()).encode(buf, payload);
		return buf;
	}

	static <T> T read(PayloadTypeRegistry table, ResourceLocation id, net.minecraft.network.FriendlyByteBuf buf) {
		return table.<T>codec(id).decode(new RegistryFriendlyByteBuf(buf, null));
	}
}
*///?}
