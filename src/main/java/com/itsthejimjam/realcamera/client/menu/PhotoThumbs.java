package com.itsthejimjam.realcamera.client.menu;

import java.io.File;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.print.CardFiles;
import com.itsthejimjam.realcamera.client.print.PhotoEdit;
import com.itsthejimjam.realcamera.client.print.PhotoImages;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The small pictures of a card's photos for a screen that lists them (the editing station, the camera's View Photos). */
final class PhotoThumbs {

	static final int EDGE = 320;
	private static final int KEPT = 64;
	private static int next;

	static final class Thumb {
		Identifier texture;
		int w, h;             // of the picture as saved
		boolean failed;
	}

	/** Per photo what to show of it: its edited picture when it has one. */
	private final Map<File, File> shown = new java.util.HashMap<>();
	private final Map<File, Thumb> thumbs = new LinkedHashMap<>(32, 0.75f, true);
	private boolean closed;

	/** The screen is up (again): look again for edited pictures. */
	void open() {
		closed = false;
		shown.clear();
	}

	void close() {
		closed = true;
		thumbs.values().forEach(PhotoThumbs::release);
		thumbs.clear();
	}

	boolean closed() {
		return closed;
	}

	private static void release(Thumb t) {
		if (t.texture != null) {
			com.itsthejimjam.realcamera.client.print.Textures.release(t.texture);
			t.texture = null;
		}
	}

	/** The small picture of a photo; asked for the first time it is drawn. */
	Thumb get(File photo) {
		Minecraft mc = Minecraft.getInstance();
		File file = shown.computeIfAbsent(photo, PhotoEdit::shown);
		Thumb known = thumbs.get(file);
		if (known != null) {
			return known;
		}
		Thumb t = new Thumb();
		thumbs.put(file, t);
		if (thumbs.size() > KEPT) {
			Iterator<Map.Entry<File, Thumb>> it = thumbs.entrySet().iterator();
			release(it.next().getValue());
			it.remove();
		}
		EditingStationScreen.READER.execute(() -> {
			if (closed) {
				return;
			}
			com.itsthejimjam.realcamera.client.PhotoCapture.awaitWritten(file);   // just taken
			if (!file.isFile()) {   // on the card, but its file is gone or on another PC
				mc.execute(() -> t.failed = true);
				return;
			}
			try {
				PhotoImages.Loaded loaded = CardFiles.thumb(file, EDGE);
				NativeImage[] mips = PhotoImages.mips(loaded.image());
				mc.execute(() -> {
					if (closed || thumbs.get(file) != t) {
						for (NativeImage level : mips) {
							level.close();
						}
						return;
					}
					Identifier id = PhotoMode.id("thumb/" + next++);
					com.itsthejimjam.realcamera.client.print.Textures.register(id, new PhotoImages.PhotoTexture(id.toString(), mips));
					t.texture = id;
					t.w = loaded.fullW();
					t.h = loaded.fullH();
				});
			} catch (Exception e) {
				PhotoMode.LOGGER.warn("[Photo Mode] could not read {}", file.getName(), e);
				mc.execute(() -> t.failed = true);
			}
		});
		return t;
	}

	/** A photo whole inside a box, in its own shape. */
	static void picture(GuiGraphicsExtractor g, Font font, Thumb t, int x, int y, int w, int h, int back, int label) {
		g.fill(x, y, x + w, y + h, back);
		if (t.texture == null) {
			String s = t.failed ? "?" : "...";
			g.text(font, s, x + (w - font.width(s)) / 2, y + h / 2 - 4, label, false);
			return;
		}
		float fit = Math.min((float) w / t.w, (float) h / t.h);
		int pw = Math.max(1, Math.round(t.w * fit));
		int ph = Math.max(1, Math.round(t.h * fit));
		int px = x + (w - pw) / 2;
		int py = y + (h - ph) / 2;
		com.itsthejimjam.realcamera.client.Ui.blit(g, t.texture, px, py, 0.0f, 0.0f, pw, ph, 1, 1, 1, 1, 0xFFFFFFFF);
	}
}
