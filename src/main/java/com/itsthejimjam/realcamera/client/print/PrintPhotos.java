package com.itsthejimjam.realcamera.client.print;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.print.PrintPayloads;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** The pictures of the prints in sight: asked of the world when first seen, let go of when unseen for a while. */
public final class PrintPhotos {

	private static final int KEEP_TICKS = 600;

	private static final class Entry {
		Identifier texture;   // null: on its way, or the world does not have it
		int lastUsed;
	}

	private static final Map<UUID, Entry> photos = new HashMap<>();
	private static int ticks;
	/** Raised on leaving a world: a picture still on its way to the old one is dropped. */
	private static int world;

	private PrintPhotos() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(PrintPayloads.Photo.TYPE, (payload, context) -> arrived(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(PrintPhotos::clear));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks % 100 == 0) {
				sweep();
			}
		});
	}

	/** The picture's texture, or null while it is on its way. Render thread. */
	public static Identifier texture(UUID photo) {
		Entry e = photos.get(photo);
		if (e == null) {
			if (Minecraft.getInstance().getConnection() == null) {
				return null;
			}
			e = new Entry();
			photos.put(photo, e);
			ClientPlayNetworking.send(new PrintPayloads.Ask(photo));
		}
		e.lastUsed = ticks;
		return e.texture;
	}

	private static void arrived(PrintPayloads.Photo payload) {
		if (payload.jpeg().length == 0) {
			PhotoMode.LOGGER.warn("[Photo Mode] this world has no picture for print {}", payload.photo());
			return;
		}
		int asked = world;
		Util.backgroundExecutor().execute(() -> {
			try {
				NativeImage[] mips = PhotoImages.mips(PhotoImages.read(payload.jpeg()));
				Minecraft mc = Minecraft.getInstance();
				mc.execute(() -> {
					Entry e = photos.get(payload.photo());
					if (asked != world || e == null || e.texture != null) {
						for (NativeImage level : mips) {
							level.close();
						}
						return;
					}
					Identifier id = PhotoMode.id("print/" + payload.photo());
					com.itsthejimjam.realcamera.client.print.Textures.register(id, new PhotoImages.PhotoTexture(id.toString(), mips));
					e.texture = id;
				});
			} catch (Exception ex) {
				PhotoMode.LOGGER.warn("[Photo Mode] could not show print {}", payload.photo(), ex);
			}
		});
	}

	private static void sweep() {
		for (Iterator<Entry> it = photos.values().iterator(); it.hasNext();) {
			Entry e = it.next();
			if (ticks - e.lastUsed > KEEP_TICKS) {
				release(e);
				it.remove();
			}
		}
	}

	private static void clear() {
		world++;
		photos.values().forEach(PrintPhotos::release);
		photos.clear();
	}

	private static void release(Entry e) {
		if (e.texture != null) {
			com.itsthejimjam.realcamera.client.print.Textures.release(e.texture);
		}
	}
}
