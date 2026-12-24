package com.itsthejimjam.realcamera.client;

import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.Minecraft;

/**
 * The photo's shape and size, as the Zelda build's Shot tab has them (spec 3.5, 7.2, 7b.4): Aspect draws the bars
 * and crops the photo; Photo Size is Screen or 2x / 3x / 4x of the framed picture. What the bars show is what the
 * saved file contains.
 */
public final class Framing {

	/** name, width units, height units; w 0 = Native (the window's own shape). */
	public record Aspect(String label, int w, int h) {
	}

	private static final Aspect[] ASPECTS = {
			new Aspect("Native", 0, 0),
			new Aspect("2.39:1", 239, 100),
			new Aspect("21:9", 21, 9),
			new Aspect("1.85:1", 185, 100),
			new Aspect("16:9", 16, 9),
			new Aspect("3:2", 3, 2),
			new Aspect("4:3", 4, 3),
			new Aspect("5:4", 5, 4),
			new Aspect("1:1", 1, 1),
			new Aspect("4:5", 4, 5),
			new Aspect("3:4", 3, 4),
			new Aspect("2:3", 2, 3),
			new Aspect("9:16", 9, 16),
	};
	private static final int ASPECT_BASE = 5;   // 3:2
	public static final String[] SIZE_OPTIONS = {"Screen", "2x", "3x", "4x"};

	private static int aspectIndex = ASPECT_BASE;
	private static int sizeIndex = 0;

	private Framing() {
	}

	public static final String[] ASPECT_OPTIONS = aspectNames();

	private static String[] aspectNames() {
		String[] out = new String[ASPECTS.length];
		for (int i = 0; i < ASPECTS.length; i++) {
			out[i] = ASPECTS[i].label();
		}
		return out;
	}

	public static void stepAspect(int dir) {
		aspectIndex = Math.floorMod(aspectIndex + dir, ASPECTS.length);
	}

	public static int getAspectIndex() {
		return aspectIndex;
	}

	public static void setAspectIndex(int i) {
		aspectIndex = Math.floorMod(i, ASPECTS.length);
	}

	/** By its name ("16:9"); false when there is no such aspect. */
	public static boolean setAspect(String label) {
		for (int i = 0; i < ASPECTS.length; i++) {
			if (ASPECTS[i].label().equals(label)) {
				aspectIndex = i;
				return true;
			}
		}
		return false;
	}

	public static void resetAspect() {
		aspectIndex = ASPECT_BASE;
	}

	/** Stops at the biggest size (James 2026-12-16: "stop at the max size, no further scrolling up"). */
	public static void stepSize(int dir) {
		sizeIndex = Math.max(0, Math.min(maxSizeIndex(), sizeIndex + dir));
	}

	public static int getSizeIndex() {
		return sizeIndex;
	}

	public static void setSizeIndex(int i) {
		sizeIndex = Math.max(0, Math.min(maxSizeIndex(), i));
	}

	/** For PhotoCapture.realSizeFor only: no limit check (that check asks realSizeFor). */
	static void rawSizeIndex(int i) {
		sizeIndex = i;
	}

	/** The last Photo Size that gives a bigger photo than the one before it (graphics memory, shader-pack cap). */
	public static int maxSizeIndex() {
		int max = 0;
		for (int i = 1; i < SIZE_OPTIONS.length; i++) {
			int[] r = PhotoCapture.realSizeFor(i), p = PhotoCapture.realSizeFor(i - 1);
			if ((long) r[0] * r[1] <= (long) p[0] * p[1]) {
				break;
			}
			max = i;
			int[] base = baseSize();
			if (r[0] < base[0] * (i + 1) || r[1] < base[1] * (i + 1)) {
				break;   // already smaller than asked: nothing bigger after it
			}
		}
		return max;
	}

	/** The Photo Size list: the resolutions only, up to the biggest. */
	public static String[] sizeOptions() {
		int max = maxSizeIndex();
		String[] o = new String[max + 1];
		for (int i = 0; i <= max; i++) {
			int[] r = PhotoCapture.realSizeFor(i);
			o[i] = r[0] + "x" + r[1];
		}
		return o;
	}

	public static void resetSize() {
		sizeIndex = 0;
	}

	/** 1 for Screen, else 2, 3, 4. */
	public static int factor() {
		return sizeIndex + 1;
	}

	public static void resetOutput() {
		aspectIndex = ASPECT_BASE;
		sizeIndex = 0;
	}

	public static Aspect aspect() {
		return ASPECTS[aspectIndex];
	}

	/** The real window's pixels (during a photo: as they were before it). */
	private static int[] window() {
		if (PhotoCapture.wantsBigFrame() && PhotoCapture.savedWindowWidth() > 0) {
			return new int[] {PhotoCapture.savedWindowWidth(), PhotoCapture.savedWindowHeight()};
		}
		Window w = Minecraft.getInstance().getWindow();
		return new int[] {Math.max(2, w.getWidth()), Math.max(2, w.getHeight())};
	}

	public static double ratio() {
		Aspect a = aspect();
		if (a.w() == 0) {
			int[] w = window();
			return (double) w[0] / (double) w[1];
		}
		return (double) a.w() / (double) a.h();
	}

	/**
	 * The "Screen" photo in pixels: the framed picture as the window shows it. A frame taller than wide uses the
	 * window's long side for its height, as the Zelda build's rolled vertical frame does (spec 7.2).
	 */
	public static int[] baseSize() {
		int[] win = window();
		double r = ratio();
		int w;
		int h;
		if (r >= 1.0 || win[0] <= win[1]) {
			int[] c = cropRect(win[0], win[1]);
			w = c[2];
			h = c[3];
		} else {
			h = win[0];
			w = (int) Math.round(h * r);
			if (w > win[1]) {
				w = win[1];
				h = (int) Math.round(w / r);
			}
		}
		return new int[] {Math.max(2, w - (w & 1)), Math.max(2, h - (h & 1))};
	}

	/** Final saved-image width in pixels (even). */
	public static int outputWidth() {
		return baseSize()[0] * factor();
	}

	public static int outputHeight() {
		return baseSize()[1] * factor();
	}

	/** The Photo Size cell's value: {@code Screen 3840x2560}, {@code 2x 7680x5120}. */
	public static String sizeLabel() {
		if (sizeIndex > 0 && sizeIndex > maxSizeIndex()) {
			sizeIndex = maxSizeIndex();   // less memory free than when it was picked
		}
		int[] real = PhotoCapture.realSize();
		return real[0] + "x" + real[1];
	}

	/** e.g. {@code 3:2  ·  2x 7680x5120} */
	public static String label() {
		return aspect().label() + "  ·  " + sizeLabel();
	}

	/** A place across (or up) the window, 0..1, moved into the framed picture when it is on a black bar. */
	public static float inPicture(float at, boolean across) {
		int[] w = window();
		int[] c = cropRect(w[0], w[1]);
		float size = across ? w[0] : w[1];
		float bar = across ? c[0] : c[1];   // (the same on both sides)
		return Mc.clamp(at, (bar + 0.5f) / size, (size - bar - 0.5f) / size);
	}

	/** Whether a place in the window (0..1 each) is on the framed picture, not on a black bar. */
	public static boolean onPicture(float u, float v) {
		return inPicture(u, true) == u && inPicture(v, false) == v;
	}

	/**
	 * The largest centred rectangle of the framing ratio that fits inside {@code w x h}.
	 * Returns {@code [x, y, width, height]} in top-left pixel coordinates.
	 */
	public static int[] cropRect(int w, int h) {
		if (aspect().w() == 0) {
			return new int[] {0, 0, w, h};
		}
		double target = ratio();
		double screen = (double) w / (double) h;
		if (screen > target) {
			int fw = (int) Math.round(h * target);
			return new int[] {(w - fw) / 2, 0, fw, h};
		} else {
			int fh = (int) Math.round(w / target);
			return new int[] {0, (h - fh) / 2, w, fh};
		}
	}
}
