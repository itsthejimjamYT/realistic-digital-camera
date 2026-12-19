package com.itsthejimjam.realcamera.client.print;

import com.itsthejimjam.realcamera.print.Chunks;
import com.itsthejimjam.realcamera.print.PrintPayloads;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** The player's side of the photo messages: whole, or in parts where Fabric API has no large messages ({@link Chunks}). */
public final class PrintLink {

	private static final Chunks.Joiner FROM_WORLD = new Chunks.Joiner(PrintPayloads.LIMIT);
	private static int streams;

	private PrintLink() {
	}

	/** Listen for photos from the world; {@code arrived} runs on the network thread, like a receiver of the whole message. */
	static void init(java.util.function.Consumer<PrintPayloads.Photo> arrived) {
		if (PrintPayloads.LARGE) {
			ClientPlayNetworking.registerGlobalReceiver(PrintPayloads.Photo.TYPE, (payload, context) -> arrived.accept(payload));
			return;
		}
		ClientPlayNetworking.registerGlobalReceiver(Chunks.Down.TYPE, (part, context) -> {
			byte[] whole = FROM_WORLD.add(part.stream(), part.index(), part.count(), part.data());
			if (whole != null) {
				arrived.accept(Chunks.decode(PrintPayloads.Photo.CODEC, whole, com.itsthejimjam.realcamera.Worlds.of(context.player()).registryAccess()));
			}
		});
	}

	static void clear() {
		FROM_WORLD.clear();
	}

	public static void send(PrintPayloads.Make make) {
		if (PrintPayloads.LARGE) {
			ClientPlayNetworking.send(make);
			return;
		}
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) {
			return;
		}
		java.util.List<byte[]> parts = Chunks.split(Chunks.encode(PrintPayloads.Make.CODEC, make, connection.registryAccess()));
		int stream = ++streams;
		for (int i = 0; i < parts.size(); i++) {
			ClientPlayNetworking.send(new Chunks.Up(stream, i, parts.size(), parts.get(i)));
		}
	}
}
