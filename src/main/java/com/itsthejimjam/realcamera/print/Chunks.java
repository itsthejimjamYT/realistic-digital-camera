package com.itsthejimjam.realcamera.print;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.itsthejimjam.realcamera.PhotoMode;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A photo message cut into parts small enough for the game's own limit on a message from the player (32 KiB), for Fabric
 * API versions without large messages (before 1.21.5 here). The parts of one message go one after another, so a message is
 * whole once its last part is in.
 */
public final class Chunks {

	/** Bytes of message in a part: well under the game's 32767 a message from the player, with room for the part's own numbers. */
	public static final int PART = 30000;

	private Chunks() {
	}

	/** Player to world. */
	public record Up(int stream, int index, int count, byte[] data) implements CustomPacketPayload {
		public static final Type<Up> TYPE = new Type<>(PhotoMode.id("part_up"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Up> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Up::stream, ByteBufCodecs.VAR_INT, Up::index, ByteBufCodecs.VAR_INT, Up::count,
				ByteBufCodecs.byteArray(PART), Up::data, Up::new);

		@Override
		public Type<Up> type() {
			return TYPE;
		}
	}

	/** World to player. */
	public record Down(int stream, int index, int count, byte[] data) implements CustomPacketPayload {
		public static final Type<Down> TYPE = new Type<>(PhotoMode.id("part_down"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Down> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, Down::stream, ByteBufCodecs.VAR_INT, Down::index, ByteBufCodecs.VAR_INT, Down::count,
				ByteBufCodecs.byteArray(PART), Down::data, Down::new);

		@Override
		public Type<Down> type() {
			return TYPE;
		}
	}

	public static <T> byte[] encode(StreamCodec<RegistryFriendlyByteBuf, T> codec, T message, RegistryAccess registries) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
		try {
			codec.encode(buf, message);
			byte[] out = new byte[buf.readableBytes()];
			buf.readBytes(out);
			return out;
		} finally {
			buf.release();
		}
	}

	public static <T> T decode(StreamCodec<RegistryFriendlyByteBuf, T> codec, byte[] bytes, RegistryAccess registries) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registries);
		try {
			return codec.decode(buf);
		} finally {
			buf.release();
		}
	}

	public static List<byte[]> split(byte[] bytes) {
		List<byte[]> parts = new ArrayList<>();
		for (int at = 0; at < bytes.length || parts.isEmpty(); at += PART) {
			parts.add(java.util.Arrays.copyOfRange(bytes, at, Math.min(bytes.length, at + PART)));
		}
		return parts;
	}

	/** Puts the parts of messages back together. */
	public static final class Joiner {
		private final Map<Integer, List<byte[]>> open = new HashMap<>();
		private final int maxBytes;

		public Joiner(int maxBytes) {
			this.maxBytes = maxBytes;
		}

		/** The whole message once this was its last part, else null. Parts out of order or too many bytes drop the message. */
		public synchronized byte[] add(int stream, int index, int count, byte[] data) {
			if (count <= 0 || count > maxBytes / PART + 2) {
				return null;
			}
			List<byte[]> parts = index == 0 ? new ArrayList<>() : open.get(stream);
			if (parts == null || parts.size() != index) {
				open.remove(stream);
				return null;
			}
			parts.add(data);
			if (index < count - 1) {
				open.put(stream, parts);
				return null;
			}
			open.remove(stream);
			int size = 0;
			for (byte[] p : parts) {
				size += p.length;
			}
			byte[] out = new byte[size];
			int at = 0;
			for (byte[] p : parts) {
				System.arraycopy(p, 0, out, at, p.length);
				at += p.length;
			}
			return out;
		}

		public synchronized void clear() {
			open.clear();
		}
	}
}
