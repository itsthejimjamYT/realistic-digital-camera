package com.itsthejimjam.realcamera.client;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.itsthejimjam.realcamera.client.mixin.PostChainAccessor;
import com.itsthejimjam.realcamera.client.mixin.PostPassAccessor;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

import org.lwjgl.system.MemoryUtil;

/**
 * The Editor tab (docs/zelda-ui-spec.md 3.10, 7.3) and the Recipes tab's effect values (3.4): a colour edit of the
 * whole photo plus up to four masks (radial, linear gradient, subject), each with its own edit.
 *
 * <p>Rows, ranges, defaults and mask handles follow the spec. The colour maths is this mod's own (photomode's is
 * GPL and was not transcribed into the spec): how strong one step of a slider looks is an ESTIMATE. Each layer's
 * colour edit is baked into a 32 x 32 x 32 table that the finishing shader reads; clarity, grain, bloom, vignette
 * and chromatic aberration are worked out in the shader.
 */
public final class Editor {
	// values of one layer, in the units the menu shows
	public static final int TEMP = 0, TINT = 1, EXPOSURE = 2, CONTRAST = 3, HIGHLIGHTS = 4, SHADOWS = 5, WHITES = 6,
			BLACKS = 7, CLARITY = 8, VIBRANCE = 9, SATURATION = 10, C_DARKS = 11, C_SHADOWS = 12, C_LIGHTS = 13,
			C_HIGHLIGHTS = 14, MIX_HUE = 15, MIX_SAT = 23, MIX_LUM = 31, GRADE = 39, BALANCE = 48, CAL_TINT = 49,
			CAL = 50, LUT_AMOUNT = 59, GRAIN = 60, GRAIN_SIZE = 61, GRAIN_ROUGH = 62, OPACITY = 63, COUNT = 64;
	private static final int FIRST_EFFECT = LUT_AMOUNT;   // from here on a value is not part of the colour table

	public static final String[] GRAIN_SIZES = {"1x", "1.3x", "1.6x", "2x", "2.5x", "3x", "4x", "5x", "6x"};
	private static final float[] GRAIN_SIZE_VALUES = {1.0f, 1.3f, 1.6f, 2.0f, 2.5f, 3.0f, 4.0f, 5.0f, 6.0f};
	private static final String[] MIX_NAMES = {"Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Purple", "Magenta"};
	private static final float[] MIX_HUES = {0, 30, 60, 120, 180, 240, 270, 300};
	private static final String[] MASK_TYPES = {"Radial", "Linear Gradient", "Subject (Depth)"};
	public static final int MAX_MASKS = 4;

	public static final class Layer {
		final float[] v = new float[COUNT];
		final List<float[]> curve = new ArrayList<>();   // points x, y (0..1), sorted by x
		// mask (not used by the full frame)
		int type = 1;                // 1 radial, 2 linear gradient, 3 subject
		boolean on = true, invert, outline = true;
		float feather = 50.0f, range = 0.5f;
		float sx = 0.5f, sy = 0.5f, ex = 0.7f, ey = 0.7f;

		Layer(boolean mask) {
			defaults(mask);
		}

		void defaults(boolean mask) {
			java.util.Arrays.fill(v, 0.0f);
			v[GRAIN_ROUGH] = 50.0f;
			v[OPACITY] = 100.0f;
			v[LUT_AMOUNT] = mask ? 0.0f : 100.0f;
			curve.clear();
		}

		boolean plainColour(boolean mask) {
			for (int i = 0; i < FIRST_EFFECT; i++) {
				if (i != CLARITY && v[i] != 0.0f) {
					return false;
				}
			}
			return curve.isEmpty() && (cube == null || v[LUT_AMOUNT] == 0.0f);
		}
	}

	private static final Layer FULL = new Layer(false);
	private static final List<Layer> MASKS = new ArrayList<>();
	private static int picked;                 // 0 = full frame, 1.. = a mask
	private static boolean showEdit = true;
	// effects of the whole photo (shared with the Recipes tab)
	private static int vignette;               // -100..100
	private static boolean bloom, ca;
	private static int bloomStrength = 30, bloomSize = 50, bloomThreshold = 60, caStrength = 30;
	/** Recipes tab: Highlights, Shadows, Saturation, Warmth, Clarity, each -5..+5, on top of the picked recipe. */
	private static final int[] TWEAK = new int[5];
	// imported .cube table
	private static float[] cube;
	private static int cubeSize;
	private static String cubeName = "";

	private static final Map<String, Boolean> FOLDED = new HashMap<>();
	private static final boolean[] DIRTY = {true, true, true, true, true};
	private static boolean changed;            // something to save

	// ------------------------------------------------------------------ a saved photo (the editing station)

	/** The photo's place on the screen in menu units {x, y, w, h} while a saved photo is edited; null = the live picture. */
	private static float[] saved;
	/** The live picture's own settings, kept aside meanwhile. */
	private static String liveSettings;
	private static boolean liveChanged;

	/** Start editing a saved photo with these settings (null = none yet). The creative camera's own are put aside. */
	public static void beginPhoto(String settings) {
		if (saved == null) {
			liveSettings = write(true);
			liveChanged = changed;
		}
		edits++;
		Map<String, Boolean> folds = new HashMap<>(FOLDED);
		saved = new float[] {0, 0, 1, 1};
		resetAll();
		String err = settings == null ? null : read(settings, false);
		if (err != null) {
			resetAll();
			PhotoControls.LOGGER.warn("[Photo Mode] earlier edit not read: {}", err);
		}
		showEdit = true;
		FOLDED.clear();
		FOLDED.putAll(folds);
		release();
		menuOpen = false;
	}

	/** Goes up as an edit screen opens and closes. */
	private static int edits;

	public static void endPhoto() {
		if (saved == null) {
			return;
		}
		edits++;
		saved = null;
		read(liveSettings, false);
		picked = 0;
		release();
		menuOpen = false;
		changed = liveChanged;
	}

	/** Undo and redo: back to settings written by {@link #write}. Open sections stay open and the picked mask stays picked. */
	public static void restore(String settings) {
		Map<String, Boolean> folds = new HashMap<>(FOLDED);
		int was = picked;
		read(settings, false);
		FOLDED.clear();
		FOLDED.putAll(folds);
		picked = Mc.clamp(was, 0, MASKS.size());
		release();
		menuOpen = false;
	}

	/** Close the "+" menu; false when it was not open. */
	public static boolean closeMenu() {
		boolean was = menuOpen;
		menuOpen = false;
		return was;
	}

	public static boolean editingPhoto() {
		return saved != null;
	}

	public static void photoAt(float x, float y, float w, float h) {
		if (saved != null) {
			saved = new float[] {x, y, w, h};
		}
	}

	/** The settings to keep with an edited photo; null when nothing is changed (then the photo is the original). */
	public static String photoSettings() {
		showEdit = true;
		Layer none = new Layer(false);
		boolean plain = MASKS.isEmpty() && vignette == 0 && !bloom && !ca && cube == null && FULL.curve.isEmpty()
				&& java.util.Arrays.equals(FULL.v, none.v);
		return plain ? null : write(false);
	}

	private Editor() {
	}

	// ------------------------------------------------------------------ values for the Recipes tab

	public static int tweak(int i) {
		return TWEAK[i];
	}

	public static void setTweak(int i, int value) {
		TWEAK[i] = Mc.clamp(value, -5, 5);
		changed = true;
	}

	public static int full(int index) {
		return Math.round(FULL.v[index]);
	}

	public static void setFull(int index, float value) {
		set(FULL, 0, index, value);
	}

	public static int vignette() {
		return vignette;
	}

	public static void setVignette(int v) {
		vignette = Mc.clamp(v, -100, 100);
		changed = true;
	}

	public static boolean bloom() {
		return bloom;
	}

	public static void setBloom(boolean on) {
		bloom = on;
		changed = true;
	}

	public static boolean ca() {
		return ca;
	}

	public static void setCa(boolean on) {
		ca = on;
		changed = true;
	}

	/** 0 bloom strength, 1 bloom size, 2 bloom threshold, 3 chromatic aberration strength (0..100). */
	public static int effect(int which) {
		return which == 0 ? bloomStrength : which == 1 ? bloomSize : which == 2 ? bloomThreshold : caStrength;
	}

	public static void setEffect(int which, int v) {
		v = Mc.clamp(v, 0, 100);
		switch (which) {
			case 0 -> bloomStrength = v;
			case 1 -> bloomSize = v;
			case 2 -> bloomThreshold = v;
			default -> caStrength = v;
		}
		changed = true;
	}

	public static void resetAll() {
		FULL.defaults(false);
		MASKS.clear();
		picked = 0;
		showEdit = true;
		vignette = 0;
		bloom = false;
		ca = false;
		bloomStrength = 30;
		bloomSize = 50;
		bloomThreshold = 60;
		caStrength = 30;
		java.util.Arrays.fill(TWEAK, 0);
		cube = null;
		cubeName = "";
		allDirty();
	}

	private static void allDirty() {
		java.util.Arrays.fill(DIRTY, true);
		changed = true;
	}

	private static void set(Layer l, int layerIndex, int index, float value) {
		if (l.v[index] != value) {
			l.v[index] = value;
			if (index < FIRST_EFFECT || index == LUT_AMOUNT) {
				DIRTY[layerIndex] = true;
			}
			changed = true;
		}
	}

	public static int maskCount() {
		return MASKS.size();
	}

	// ------------------------------------------------------------------ the colour maths (this mod's own)

	private static float lin(float c) {
		return (float) Math.pow(Math.max(c, 0.0f), 2.2);
	}

	private static float gam(float c) {
		return (float) Math.pow(Math.max(c, 0.0f), 1.0 / 2.2);
	}

	private static float bump(float l, float centre, float width) {
		float d = (l - centre) / width;
		return (float) Math.exp(-d * d);
	}

	private static float smooth(float a, float b, float x) {
		float t = Mc.clamp((x - a) / (b - a), 0.0f, 1.0f);
		return t * t * (3.0f - 2.0f * t);
	}

	private static float hueDist(float a, float b) {
		float d = Math.abs(a - b) % 360.0f;
		return d > 180.0f ? 360.0f - d : d;
	}

	/** h 0..360, s, l 0..1. */
	private static void toHsl(float r, float g, float b, float[] out) {
		float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
		float l = (mx + mn) * 0.5f, d = mx - mn, h = 0.0f, s = 0.0f;
		if (d > 1e-6f) {
			s = d / (1.0f - Math.abs(2.0f * l - 1.0f) + 1e-6f);
			h = mx == r ? ((g - b) / d) % 6.0f : mx == g ? (b - r) / d + 2.0f : (r - g) / d + 4.0f;
			h *= 60.0f;
			if (h < 0.0f) {
				h += 360.0f;
			}
		}
		out[0] = h;
		out[1] = Math.min(s, 1.0f);
		out[2] = l;
	}

	private static void toRgb(float h, float s, float l, float[] out) {
		float c = (1.0f - Math.abs(2.0f * l - 1.0f)) * s;
		float hp = ((h % 360.0f) + 360.0f) % 360.0f / 60.0f;
		float x = c * (1.0f - Math.abs(hp % 2.0f - 1.0f));
		float r = 0, g = 0, b = 0;
		switch ((int) hp) {
			case 0 -> { r = c; g = x; }
			case 1 -> { r = x; g = c; }
			case 2 -> { g = c; b = x; }
			case 3 -> { g = x; b = c; }
			case 4 -> { r = x; b = c; }
			default -> { r = c; b = x; }
		}
		float m = l - c * 0.5f;
		out[0] = r + m;
		out[1] = g + m;
		out[2] = b + m;
	}

	/** The point curve through (0,0), the points and (1,1): monotone cubic, as 256 samples; null without points. */
	private static float[] curveTable(List<float[]> pts) {
		if (pts.isEmpty()) {
			return null;
		}
		// a point standing on the left or right edge IS that end of the curve (as Zelda's PointCurve): the fixed
		// corners (0,0) / (1,1) are only added where no point stands on that edge
		boolean ownStart = pts.get(0)[0] <= 0.0005f;
		boolean ownEnd = pts.get(pts.size() - 1)[0] >= 0.9995f;
		int first = ownStart ? 0 : 1;
		int n = pts.size() + first + (ownEnd ? 0 : 1);
		float[] x = new float[n], y = new float[n];
		x[n - 1] = 1.0f;
		y[n - 1] = 1.0f;
		for (int i = 0; i < pts.size(); i++) {
			x[i + first] = pts.get(i)[0];
			y[i + first] = pts.get(i)[1];
		}
		float[] d = new float[n - 1], m = new float[n];
		for (int i = 0; i < n - 1; i++) {
			d[i] = (y[i + 1] - y[i]) / Math.max(1e-4f, x[i + 1] - x[i]);
		}
		m[0] = d[0];
		m[n - 1] = d[n - 2];
		for (int i = 1; i < n - 1; i++) {
			m[i] = d[i - 1] * d[i] <= 0.0f ? 0.0f : (d[i - 1] + d[i]) * 0.5f;
		}
		for (int i = 0; i < n - 1; i++) {
			if (Math.abs(d[i]) < 1e-6f) {
				m[i] = 0.0f;
				m[i + 1] = 0.0f;
			} else {
				float a = m[i] / d[i], b = m[i + 1] / d[i], q = a * a + b * b;
				if (q > 9.0f) {
					float t = 3.0f / (float) Math.sqrt(q);
					m[i] = t * a * d[i];
					m[i + 1] = t * b * d[i];
				}
			}
		}
		float[] out = new float[256];
		int seg = 0;
		for (int i = 0; i < 256; i++) {
			float xv = i / 255.0f;
			while (seg < n - 2 && xv > x[seg + 1]) {
				seg++;
			}
			float h = Math.max(1e-4f, x[seg + 1] - x[seg]), t = Mc.clamp((xv - x[seg]) / h, 0.0f, 1.0f);
			float t2 = t * t, t3 = t2 * t;
			out[i] = Mc.clamp((2 * t3 - 3 * t2 + 1) * y[seg] + (t3 - 2 * t2 + t) * h * m[seg]
					+ (-2 * t3 + 3 * t2) * y[seg + 1] + (t3 - t2) * h * m[seg + 1], 0.0f, 1.0f);
		}
		return out;
	}

	private static float look(float[] table, float v) {
		float f = Mc.clamp(v, 0.0f, 1.0f) * 255.0f;
		int i = Math.min(254, (int) f);
		return table[i] + (table[i + 1] - table[i]) * (f - i);
	}

	private static void cubeLook(float[] c) {
		int n = cubeSize;
		float fr = Mc.clamp(c[0], 0, 1) * (n - 1), fg = Mc.clamp(c[1], 0, 1) * (n - 1), fb = Mc.clamp(c[2], 0, 1) * (n - 1);
		int r0 = Math.min(n - 2, (int) fr), g0 = Math.min(n - 2, (int) fg), b0 = Math.min(n - 2, (int) fb);
		float tr = fr - r0, tg = fg - g0, tb = fb - b0;
		for (int k = 0; k < 3; k++) {
			float acc = 0.0f;
			for (int i = 0; i < 8; i++) {
				int r = r0 + (i & 1), g = g0 + ((i >> 1) & 1), b = b0 + ((i >> 2) & 1);
				float w = ((i & 1) == 0 ? 1 - tr : tr) * ((i & 2) == 0 ? 1 - tg : tg) * ((i & 4) == 0 ? 1 - tb : tb);
				acc += w * cube[((b * n + g) * n + r) * 3 + k];
			}
			c[k] = acc;
		}
	}

	/** One colour through a layer's edit. c = display colour 0..1, changed in place. */
	private static void grade(Layer L, float[] curve, float[] c, float[] hsl) {
		float[] v = L.v;
		float r = c[0], g = c[1], b = c[2];
		// white balance and exposure, in linear light
		if (v[TEMP] != 0 || v[TINT] != 0 || v[EXPOSURE] != 0) {
			float t = v[TEMP] / 100.0f, ti = v[TINT] / 100.0f, k = (float) Math.pow(2.0, v[EXPOSURE] * 0.025);
			r = gam(lin(r) * (1.0f + 0.30f * t + 0.10f * ti) * k);
			g = gam(lin(g) * (1.0f - 0.20f * ti) * k);
			b = gam(lin(b) * (1.0f - 0.30f * t + 0.10f * ti) * k);
			r = Math.min(r, 1.0f);
			g = Math.min(g, 1.0f);
			b = Math.min(b, 1.0f);
		}
		if (v[CONTRAST] != 0) {
			float p = (float) Math.pow(2.0, v[CONTRAST] / 100.0f);
			r = r < 0.5f ? 0.5f * (float) Math.pow(2 * r, p) : 1 - 0.5f * (float) Math.pow(2 * (1 - r), p);
			g = g < 0.5f ? 0.5f * (float) Math.pow(2 * g, p) : 1 - 0.5f * (float) Math.pow(2 * (1 - g), p);
			b = b < 0.5f ? 0.5f * (float) Math.pow(2 * b, p) : 1 - 0.5f * (float) Math.pow(2 * (1 - b), p);
		}
		// tone: brightness is moved, the colour keeps its ratios
		float l = 0.2126f * r + 0.7152f * g + 0.0722f * b;
		float l2 = l;
		l2 += v[HIGHLIGHTS] / 100.0f * 0.20f * 6.75f * l * l * (1 - l);
		l2 += v[SHADOWS] / 100.0f * 0.20f * 6.75f * l * (1 - l) * (1 - l);
		l2 *= 1.0f + v[WHITES] / 100.0f * 0.25f * smooth(0.4f, 1.0f, l);
		l2 += v[BLACKS] / 100.0f * 0.12f * (1 - l) * (1 - l) * (1 - l);
		l2 += v[C_SHADOWS] / 100.0f * 0.12f * bump(l, 0.15f, 0.15f) * 4 * l * (1 - l) / 0.51f;
		l2 += v[C_DARKS] / 100.0f * 0.12f * bump(l, 0.35f, 0.18f) * 4 * l * (1 - l) / 0.91f;
		l2 += v[C_LIGHTS] / 100.0f * 0.12f * bump(l, 0.65f, 0.18f) * 4 * l * (1 - l) / 0.91f;
		l2 += v[C_HIGHLIGHTS] / 100.0f * 0.12f * bump(l, 0.85f, 0.15f) * 4 * l * (1 - l) / 0.51f;
		if (l2 != l) {
			l2 = Mc.clamp(l2, 0.0f, 1.0f);
			if (l > 1e-4f) {
				float k = l2 / l;
				r *= k;
				g *= k;
				b *= k;
				float mx = Math.max(r, Math.max(g, b));
				if (mx > 1.0f) {   // too bright to keep the ratio: go towards white
					float t = (mx - 1.0f) / Math.max(1e-4f, mx - l2);
					r += (l2 - r) * t;
					g += (l2 - g) * t;
					b += (l2 - b) * t;
				}
			} else {
				r = g = b = l2;
			}
		}
		if (curve != null) {
			r = look(curve, r);
			g = look(curve, g);
			b = look(curve, b);
		}
		if (v[VIBRANCE] != 0 || v[SATURATION] != 0) {
			float mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
			float k = (1.0f + v[SATURATION] / 100.0f) * (1.0f + v[VIBRANCE] / 100.0f * (1.0f - (mx - mn)));
			float y = 0.2126f * r + 0.7152f * g + 0.0722f * b;
			r = y + (r - y) * k;
			g = y + (g - y) * k;
			b = y + (b - y) * k;
		}
		boolean mixer = false, cal = false, grading = v[BALANCE] != 0;
		for (int i = 0; i < 24; i++) {
			mixer |= v[MIX_HUE + i] != 0;
		}
		for (int i = 0; i < 9; i++) {
			cal |= v[CAL + i] != 0;
			grading |= v[GRADE + i] != 0;
		}
		if (mixer || cal) {
			r = Mc.clamp(r, 0, 1);
			g = Mc.clamp(g, 0, 1);
			b = Mc.clamp(b, 0, 1);
			toHsl(r, g, b, hsl);
			float h = hsl[0], s = hsl[1], li = hsl[2];
			float dh = 0, ds = 0, dl = 0;
			if (mixer) {
				for (int i = 0; i < 8; i++) {
					float prev = MIX_HUES[(i + 7) % 8], next = MIX_HUES[(i + 1) % 8];
					float d = ((h - MIX_HUES[i]) % 360.0f + 540.0f) % 360.0f - 180.0f;   // signed distance
					float span = d < 0 ? hueDist(MIX_HUES[i], prev) : hueDist(MIX_HUES[i], next);
					float w = Math.max(0.0f, 1.0f - Math.abs(d) / span);
					dh += w * v[MIX_HUE + i] / 100.0f * 30.0f;
					ds += w * v[MIX_SAT + i] / 100.0f;
					dl += w * v[MIX_LUM + i] / 100.0f * 0.25f;
				}
			}
			if (cal) {
				for (int i = 0; i < 3; i++) {
					float w = Math.max(0.0f, 1.0f - hueDist(h, i * 120.0f) / 120.0f);
					dh += w * v[CAL + i * 3] / 100.0f * 20.0f;
					ds += w * v[CAL + i * 3 + 1] / 100.0f;
					dl += w * v[CAL + i * 3 + 2] / 100.0f * 0.20f;
				}
			}
			float grey = smooth(0.0f, 0.12f, s);   // a grey has no hue to act on
			toRgb(h + dh * grey, Mc.clamp(s * (1.0f + ds), 0.0f, 1.0f), Mc.clamp(li + dl * s, 0.0f, 1.0f), hsl);
			r = hsl[0];
			g = hsl[1];
			b = hsl[2];
		}
		if (grading || v[CAL_TINT] != 0) {
			float y = Mc.clamp(0.2126f * r + 0.7152f * g + 0.0722f * b, 0.0f, 1.0f);
			float t = Mc.clamp(y + v[BALANCE] / 100.0f * 0.25f, 0.0f, 1.0f);
			float[] w = {(1 - t) * (1 - t), 2 * t * (1 - t), t * t};
			for (int z = 0; z < 3; z++) {
				float sat = v[GRADE + z * 3 + 1] / 100.0f, lum = v[GRADE + z * 3 + 2] / 100.0f;
				if (sat != 0) {
					toRgb(v[GRADE + z * 3], 1.0f, 0.5f, hsl);
					r += (hsl[0] - 0.5f) * sat * 0.35f * w[z];
					g += (hsl[1] - 0.5f) * sat * 0.35f * w[z];
					b += (hsl[2] - 0.5f) * sat * 0.35f * w[z];
				}
				r += lum * 0.25f * w[z];
				g += lum * 0.25f * w[z];
				b += lum * 0.25f * w[z];
			}
			float st = v[CAL_TINT] / 100.0f * (1 - y) * (1 - y);   // + magenta, - green, in the shadows
			r += st * 0.05f;
			g -= st * 0.10f;
			b += st * 0.05f;
		}
		c[0] = Mc.clamp(r, 0.0f, 1.0f);
		c[1] = Mc.clamp(g, 0.0f, 1.0f);
		c[2] = Mc.clamp(b, 0.0f, 1.0f);
		if (cube != null && v[LUT_AMOUNT] > 0) {
			float[] q = {c[0], c[1], c[2]};
			cubeLook(q);
			float a = v[LUT_AMOUNT] / 100.0f;
			for (int k = 0; k < 3; k++) {
				c[k] = Mc.clamp(c[k] + (q[k] - c[k]) * a, 0.0f, 1.0f);
			}
		}
	}

	// ------------------------------------------------------------------ to the shader

	private static final int N = 32;
	private static final String BLOCK = "EditConfig";
	private static final int SIZE = 16 * 16;
	private static final ByteBuffer SCRATCH = MemoryUtil.memAlloc(SIZE);
	private static GpuBuffer buffer;
	private static NativeImage table;
	private static GpuTexture uploadedTo;
	private static boolean fullPlain = true;

	private static Layer layer(int i) {
		return i == 0 ? FULL : i - 1 < MASKS.size() ? MASKS.get(i - 1) : null;
	}

	private static void bake() {
		GpuTexture gpu = Mc.fileTexture(PhotoControls.id("textures/effect/editor_lut.png"));
		if (gpu == null) {
			return;
		}
		if (gpu != uploadedTo) {
			java.util.Arrays.fill(DIRTY, true);   // the game loaded the texture again
		}
		boolean any = false;
		for (boolean d : DIRTY) {
			any |= d;
		}
		if (!any) {
			return;
		}
		if (table == null) {
			table = new NativeImage(N * N, N * 5, false);
		}
		float[] c = new float[3], hsl = new float[3];
		for (int li = 0; li < 5; li++) {
			if (!DIRTY[li]) {
				continue;
			}
			DIRTY[li] = false;
			Layer L = layer(li);
			boolean plain = L == null || L.plainColour(li > 0);
			if (li == 0) {
				fullPlain = plain;
			}
			float[] curve = plain ? null : curveTable(L.curve);
			for (int b = 0; b < N; b++) {
				for (int g = 0; g < N; g++) {
					for (int r = 0; r < N; r++) {
						c[0] = r / (float) (N - 1);
						c[1] = g / (float) (N - 1);
						c[2] = b / (float) (N - 1);
						if (!plain) {
							grade(L, curve, c, hsl);
						}
						Mc.setPixel(table, b * N + r, li * N + g, 0xFF000000 | Math.round(c[0] * 255.0f) << 16
								| Math.round(c[1] * 255.0f) << 8 | Math.round(c[2] * 255.0f));
					}
				}
			}
		}
		Mc.upload(gpu, table);
		uploadedTo = gpu;
	}

	/** For the pass over a saved photo: the whole of it is the picture, and it already has the camera's look. */
	public static void applyToPhoto(PostChain chain) {
		push(chain, 0, 0, 1, 1, true, true);
	}

	/** Each frame, with the other shader settings. */
	public static void apply(PostChain chain) {
		if (saved != null) {
			return;
		}
		// the photo inside the picture being drawn: all of it in a capture, the framed part in the live view
		float px = 0, py = 0, pw = 1, ph = 1;
		if (!PhotoCapture.wantsBigFrame()) {
			var win = Minecraft.getInstance().getWindow();
			int sw = Math.max(1, win.getWidth()), sh = Math.max(1, win.getHeight());
			int[] crop = Framing.cropRect(sw, sh);
			px = crop[0] / (float) sw;
			py = crop[1] / (float) sh;
			pw = crop[2] / (float) sw;
			ph = crop[3] / (float) sh;
		}
		push(chain, px, py, pw, ph, PhotoModeSession.studioTools(), false);   // not studio: only the Recipes tab's effects and grain
	}

	private static void push(PostChain chain, float px, float py, float pw, float ph, boolean studio, boolean finished) {
		if (!ensureBuffer(chain)) {
			return;
		}
		try {
			bake();
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] Editor colour table failed: {}", t.toString());
		}
		float[] mc = new float[4], mg = new float[4], ms = {1, 1, 1, 1}, mr = {0.5f, 0.5f, 0.5f, 0.5f};
		float[][] m = new float[8][4];
		for (int i = 0; studio && i < MASKS.size() && i < 4; i++) {
			Layer k = MASKS.get(i);
			mc[i] = k.v[CLARITY] / 100.0f;
			mg[i] = k.v[GRAIN] / 100.0f;
			ms[i] = GRAIN_SIZE_VALUES[Mc.clamp(Math.round(k.v[GRAIN_SIZE]), 0, 8)];
			mr[i] = k.v[GRAIN_ROUGH] / 100.0f;
			m[i * 2] = new float[] {k.type, k.invert ? 1 : 0, k.feather / 100.0f, k.on ? k.v[OPACITY] / 100.0f : 0.0f};
			m[i * 2 + 1] = k.type == 1 ? new float[] {k.sx, k.sy, Math.abs(k.ex - k.sx), Math.abs(k.ey - k.sy)}
					: k.type == 2 ? new float[] {k.sx, k.sy, k.ex, k.ey} : new float[] {k.range, 0, 0, 0};
		}
		SCRATCH.clear();
		Std140Builder b = Std140Builder.intoBuffer(SCRATCH)
				.putVec4(!studio ? 1.0f : showEdit ? FULL.v[OPACITY] / 100.0f : 0.0f, vignette / 100.0f,
						bloom ? bloomStrength / 100.0f : 0.0f, bloomSize / 100.0f)
				.putVec4(bloomThreshold / 100.0f, ca ? caStrength / 100.0f : 0.0f, FULL.v[GRAIN] / 100.0f,
						GRAIN_SIZE_VALUES[Mc.clamp(Math.round(FULL.v[GRAIN_SIZE]), 0, 8)])
				.putVec4(FULL.v[GRAIN_ROUGH] / 100.0f, studio ? FULL.v[CLARITY] / 100.0f : 0.0f, fullPlain || !studio ? 0.0f : 1.0f, finished ? 1.0f : FilterSession.showDepth != 0 ? 2.0f : 0.0f)
				.putVec4(px, py, pw, ph)
				.putVec4(mc[0], mc[1], mc[2], mc[3])
				.putVec4(mg[0], mg[1], mg[2], mg[3])
				.putVec4(ms[0], ms[1], ms[2], ms[3])
				.putVec4(mr[0], mr[1], mr[2], mr[3]);
		for (float[] q : m) {
			b.putVec4(q[0], q[1], q[2], q[3]);
		}
		SCRATCH.rewind();
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), SCRATCH);
	}

	private static boolean ensureBuffer(PostChain chain) {
		try {
			for (PostPass pass : ((PostChainAccessor) chain).realcamera$passes()) {
				Map<String, GpuBuffer> uniforms = ((PostPassAccessor) pass).realcamera$customUniforms();
				GpuBuffer current = uniforms.get(BLOCK);
				if (current == null) {
					continue;
				}
				if (current == buffer) {
					return true;
				}
				if (buffer == null || buffer.isClosed()) {   // closed with its chain: resource packs were reloaded
					buffer = Mc.buffer(() -> "realcamera EditConfig",
							GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, (long) SIZE);
				}
				uniforms.put(BLOCK, buffer);
				current.close();
				return true;
			}
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] Editor uniform setup failed: {}", t.toString());
		}
		return false;
	}

	// ------------------------------------------------------------------ the EDITOR window's rows (spec 3.10)

	private static boolean open(String section) {
		return !FOLDED.getOrDefault(section, false);
	}

	private static boolean head(List<SideWindow.Row> r, String section) {
		r.add(SideWindow.heading(section).folding(open(section), () -> {
			FOLDED.put(section, open(section));
			changed = true;
		}));
		return open(section);
	}

	private static String signed(float v) {
		return String.format(Locale.ROOT, "%+d", Math.round(v));
	}

	/** A -100..+100 slider (or any whole-number range) of the picked layer. */
	private static SideWindow.Row sl(String section, String label, int index, float min, float max, int kind,
			java.util.function.Function<Float, String> fmt) {
		Layer L = layer(picked);
		int li = picked;
		float def = index == GRAIN_ROUGH ? 50 : index == OPACITY ? 100 : index == LUT_AMOUNT ? (li == 0 ? 100 : 0) : 0;
		return SideWindow.slider(kind, section + "/" + label, fmt.apply(L.v[index]), (L.v[index] - min) / (max - min),
				(def - min) / (max - min), t -> set(L, li, index, Math.round(min + t * (max - min)))).grid(1.0f / (max - min)).shown(label);
	}

	private static SideWindow.Row pm(String section, String label, int index) {
		return sl(section, label, index, -100, 100, SideWindow.SLIDER, Editor::signed);
	}

	private static SideWindow.Row pct(String section, String label, int index, int step) {
		Layer L = layer(picked);
		int li = picked;
		float def = index == GRAIN_ROUGH ? 50 : index == OPACITY ? 100 : 0;
		return SideWindow.slider(SideWindow.SLIDER, section + "/" + label, Math.round(L.v[index]) + "%",
				L.v[index] / 100.0f, def / 100.0f, t -> set(L, li, index, Math.round(t * 100.0f / step) * step))
				.grid(step / 100.0f).shown(label);
	}

	/** def: the setting's default, for a middle click. */
	private static SideWindow.Row onOff(String label, boolean on, boolean def, Runnable flip) {
		return SideWindow.choice(label, on ? "On" : "Off", d -> flip.run()).reset(() -> {
			if (on != def) {
				flip.run();
			}
		});
	}

	private static SideWindow.Row global(String label, int value, int def, java.util.function.IntConsumer set) {
		return SideWindow.slider(SideWindow.SLIDER, "Effects/" + label, value + "%", value / 100.0f, def / 100.0f,
				t -> set.accept(Math.round(t * 20.0f) * 5)).grid(0.05f).shown(label);
	}

	public static String title() {
		return "EDITOR";
	}

	public static List<SideWindow.Row> rows() {
		picked = Math.min(picked, MASKS.size());
		List<SideWindow.Row> r = new ArrayList<>();
		r.add(SideWindow.custom("@chips", 20.0f, Editor::drawChips, Editor::chipMouse));
		Layer L = layer(picked);
		boolean mask = picked > 0;
		if (mask) {
			String sec = "Mask " + picked + ": " + MASK_TYPES[L.type - 1] + (L.invert ? ", inverted" : "");
			r.add(SideWindow.heading(sec));
			r.add(SideWindow.choice("MASK TYPE", MASK_TYPES[L.type - 1], d -> setType(L, Math.floorMod(L.type - 1 + d, maskTypes().length) + 1))
					.options(maskTypes(), L.type - 1, i -> setType(L, i + 1)));
			r.add(onOff("MASK", L.on, true, () -> L.on = !L.on));
			r.add(onOff("INVERT", L.invert, false, () -> L.invert = !L.invert));
			r.add(SideWindow.slider(SideWindow.SLIDER, "FEATHER", Math.round(L.feather) + "%", L.feather / 100.0f, 0.5f,
					t -> L.feather = Math.round(t * 100.0f)).grid(0.01f));
			if (L.type == 1) {
				float size = Math.abs(L.ex - L.sx) * 100.0f;
				r.add(SideWindow.slider(SideWindow.SLIDER, "SIZE", Math.round(size) + "%", (size - 2.0f) / 148.0f,
						18.0f / 148.0f, t -> {
							float rx = Math.max(0.02f, Math.abs(L.ex - L.sx)), ry = Math.abs(L.ey - L.sy);
							float nx = (2.0f + t * 148.0f) / 100.0f;
							L.ey = L.sy + Math.max(0.015f, ry * nx / rx);
							L.ex = L.sx + nx;
						}));
			}
			if (L.type == 3) {
				r.add(SideWindow.slider(SideWindow.SLIDER, "DEPTH RANGE", SideWindow.fmt("%.2f stops", L.range),
						(L.range - 0.05f) / 2.95f, 0.45f / 2.95f, t -> L.range = Math.round((0.05f + t * 2.95f) * 20.0f) / 20.0f).grid(0.05f / 2.95f));
			} else {
				r.add(SideWindow.slider(SideWindow.SLIDER, "POSITION X", Math.round(centreX(L) * 100) + "%", centreX(L), 0.5f,
						t -> moveBy(L, t - centreX(L), 0)));
				r.add(SideWindow.slider(SideWindow.SLIDER, "POSITION Y", Math.round(centreY(L) * 100) + "%", centreY(L), 0.5f,
						t -> moveBy(L, 0, t - centreY(L))));
			}
			r.add(SideWindow.button("Mask Outline", L.outline ? "Hide" : "Show", () -> L.outline = !L.outline));
			int li = picked;
			r.add(SideWindow.button("Mask Edit", "Reset", () -> {
				L.defaults(true);
				DIRTY[li] = true;
			}));
			r.add(SideWindow.button("Delete Mask", "Delete", () -> {
				MASKS.remove(L);
				picked = Math.min(picked, MASKS.size());
				allDirty();
			}));
			changed = true;
		}
		if (head(r, "Basic")) {
			if (!mask) {
				r.add(SideWindow.choice("SHOW EDIT", showEdit ? "On (After)" : "Off (Before)", d -> showEdit = !showEdit)
						.reset(() -> showEdit = true));
				r.add(pct("Basic", "EDIT OPACITY", OPACITY, 1).enabled(showEdit));
			}
			r.add(pm("Basic", "Temperature", TEMP));
			r.add(pm("Basic", "Tint", TINT));
			r.add(sl("Basic", "Exposure (EV)", EXPOSURE, -200, 200, SideWindow.SLIDER,
					v -> String.format(Locale.ROOT, "%+.2f", v * 0.025f)));
			String[] names = {"Contrast", "Highlights", "Shadows", "Whites", "Blacks", "Clarity", "Vibrance", "Saturation"};
			for (int i = 0; i < names.length; i++) {
				r.add(pm("Basic", names[i], CONTRAST + i));
			}
		}
		if (head(r, "Tone Curve")) {
			r.add(SideWindow.custom("@curve", 140.0f, Editor::drawCurve, Editor::curveMouse));
			int li = picked;
			r.add(SideWindow.button("Point Curve", "Reset Points", () -> {
				L.curve.clear();
				DIRTY[li] = true;
				changed = true;
			}));
			r.add(SideWindow.heading("Parametric Curve"));
			r.add(pm("Tone Curve", "Darks", C_DARKS));
			r.add(pm("Tone Curve", "Shadows", C_SHADOWS));
			r.add(pm("Tone Curve", "Lights", C_LIGHTS));
			r.add(pm("Tone Curve", "Highlights", C_HIGHLIGHTS));
		}
		String[] mix = {"Color Mixer / Hue", "Color Mixer / Saturation", "Color Mixer / Luminance"};
		for (int k = 0; k < 3; k++) {
			if (head(r, mix[k])) {
				for (int i = 0; i < 8; i++) {
					r.add(pm(mix[k], MIX_NAMES[i], MIX_HUE + k * 8 + i));
				}
			}
		}
		if (head(r, "Color Grading")) {
			String[] zone = {"Shadows", "Midtones", "Highlights"};
			for (int z = 0; z < 3; z++) {
				r.add(sl("Color Grading", zone[z] + " Hue", GRADE + z * 3, 0, 359, SideWindow.HUE,
						v -> Math.round(v) + " deg"));
				r.add(sl("Color Grading", zone[z] + " Saturation", GRADE + z * 3 + 1, 0, 100, SideWindow.SLIDER,
						v -> String.valueOf(Math.round(v))));
				r.add(pm("Color Grading", zone[z] + " Luminance", GRADE + z * 3 + 2));
			}
			r.add(pm("Color Grading", "Balance", BALANCE));
		}
		if (head(r, "Effects")) {
			if (mask) {
				r.add(pct("Effects", "MASK OPACITY", OPACITY, 1));
			}
			r.add(pct("Effects", "FILM GRAIN", GRAIN, 1));
			int li = picked;
			int gs = Mc.clamp(Math.round(L.v[GRAIN_SIZE]), 0, 8);
			r.add(SideWindow.slider(SideWindow.SLIDER, "GRAIN SIZE", GRAIN_SIZES[gs], gs / 8.0f, 0.0f,
					t -> set(L, li, GRAIN_SIZE, Math.round(t * 8.0f))).grid(0.125f));
			r.add(pct("Effects", "GRAIN ROUGHNESS", GRAIN_ROUGH, 5));
			if (!mask) {
				r.add(SideWindow.slider(SideWindow.SLIDER, "VIGNETTE", vignette == 0 ? "0" : signed(vignette),
						(vignette + 100) / 200.0f, 0.5f, t -> setVignette(Math.round((t * 200.0f - 100.0f) / 5.0f) * 5)).grid(0.025f));
				r.add(onOff("BLOOM", bloom, false, () -> setBloom(!bloom)));
				r.add(global("BLOOM STRENGTH", bloomStrength, 30, v -> setEffect(0, v)).enabled(bloom));
				r.add(global("BLOOM SIZE", bloomSize, 50, v -> setEffect(1, v)).enabled(bloom));
				r.add(global("BLOOM THRESHOLD", bloomThreshold, 60, v -> setEffect(2, v)).enabled(bloom));
				r.add(onOff("CHROMATIC ABERRATION", ca, false, () -> setCa(!ca)));
				r.add(global("CA STRENGTH", caStrength, 30, v -> setEffect(3, v)).enabled(ca));
			}
		}
		if (head(r, "Camera Calibration")) {
			r.add(pm("Camera Calibration", "Shadows Tint", CAL_TINT));
			String[] prim = {"Red", "Green", "Blue"}, what = {"Hue", "Saturation", "Luminance"};
			for (int i = 0; i < 9; i++) {
				r.add(pm("Camera Calibration", prim[i / 3] + " " + what[i % 3], CAL + i));
			}
		}
		if (head(r, "Imported LUT")) {
			r.add(sl("Imported LUT", "LUT Amount (%)", LUT_AMOUNT, 0, 100, SideWindow.SLIDER,
					v -> String.valueOf(Math.round(v))).enabled(cube != null));
			if (!mask) {
				r.add(SideWindow.button("IMPORT .CUBE", "Open File", Editor::importDialog));
				r.add(SideWindow.button("REMOVE LUT", "Remove", () -> {
					cube = null;
					cubeName = "";
					allDirty();
				}).enabled(cube != null));
			}
		}
		return r;
	}

	public static String footer() {
		return "Scroll for more  /  Double-click a slider to reset";
	}

	// ---- chips

	private static String chipText(int i, boolean narrow) {
		if (i == 0) {
			return narrow ? "FULL" : "FULL FRAME";
		}
		return narrow ? String.valueOf(i) : i + " " + (MASKS.get(i - 1).type == 1 ? "RADIAL"
				: MASKS.get(i - 1).type == 2 ? "LINEAR" : "SUBJECT");
	}

	private static float[] chipEdges(float x0, float x1) {
		int n = MASKS.size() + 1;
		float need = 0;
		for (int i = 0; i < n; i++) {
			need += Ui.textW(chipText(i, false), Ui.TEXT * 0.92f) + 14.0f;
		}
		boolean narrow = need > x1 - x0;
		float[] e = new float[n + 2];
		e[n + 1] = narrow ? 1 : 0;
		float x = x0;
		for (int i = 0; i < n; i++) {
			e[i] = x;
			x += Ui.textW(chipText(i, narrow), Ui.TEXT * 0.92f) + 14.0f;
		}
		e[n] = x;
		return e;
	}

	private static void drawChips(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1, float mx, float my) {
		float[] e = chipEdges(x0, x1);
		int n = MASKS.size() + 1;
		boolean narrow = e[n + 1] > 0;
		for (int i = 0; i < n; i++) {
			float a = e[i], b = e[i + 1] - 4.0f;
			boolean pick = i == picked, off = i > 0 && !MASKS.get(i - 1).on;
			boolean hot = mx >= a && mx < b && my >= y0 && my < y1;
			if (pick) {
				Ui.fill(gr, a, y0 + 2.0f, b, y1 - 3.0f, SideWindow.ACCENT);
			} else {
				Ui.frame(gr, a, y0 + 2.0f, b, y1 - 3.0f, 1.0f, off ? SideWindow.DIM : hot ? SideWindow.ACCENT : 0x5AFFFFFF);
			}
			Ui.text(gr, chipText(i, narrow), a + 5.0f, y0 + 4.0f, Ui.TEXT * 0.92f,
					pick ? 0xFF141414 : off ? SideWindow.DIM : SideWindow.LABEL, false);
		}
	}

	private static void chipMouse(int phase, float mx, float my, float x0, float y0, float x1, float y1) {
		if (phase != 0 && phase != 3) {
			return;
		}
		float[] e = chipEdges(x0, x1);
		for (int i = 0; i <= MASKS.size(); i++) {
			if (mx >= e[i] && mx < e[i + 1] - 4.0f) {
				picked = i;
			}
		}
	}

	// ---- the + menu

	private static final String[] ADD = {"+ Radial", "+ Linear Gradient", "+ Subject (Depth)", "+ Vignette"};
	private static boolean menuOpen;

	/** A saved photo has no depth, so no Subject mask. */
	private static int[] adds() {
		return saved != null ? new int[] {0, 1, 3} : new int[] {0, 1, 2, 3};
	}

	private static String[] maskTypes() {
		return saved != null ? java.util.Arrays.copyOf(MASK_TYPES, 2) : MASK_TYPES;
	}
	private static float menuX, menuY;

	public static void openMenu(float x, float y) {
		menuOpen = !menuOpen;
		menuX = x;
		menuY = y;
	}

	public static boolean menuOpen() {
		return menuOpen;
	}

	public static void drawMenu(GuiGraphicsExtractor gr, float mx, float my) {
		if (!menuOpen) {
			return;
		}
		boolean fullUp = MASKS.size() >= MAX_MASKS;
		int[] adds = adds();
		float h = 19.0f * adds.length + (fullUp ? 16.0f : 0.0f);
		float x = Math.min(menuX, Ui.w() - 154.0f);
		Ui.fill(gr, x, menuY, x + 150.0f, menuY + h, 0xF20C0C10);
		Ui.frame(gr, x, menuY, x + 150.0f, menuY + h, 1.0f, 0x78FFE24D);
		for (int i = 0; i < adds.length; i++) {
			float y = menuY + i * 19.0f;
			boolean hot = !fullUp && mx >= x && mx < x + 150.0f && my >= y && my < y + 19.0f;
			if (hot) {
				Ui.fill(gr, x + 1.0f, y, x + 149.0f, y + 19.0f, 0x22FFE24D);
			}
			Ui.text(gr, ADD[adds[i]], x + 8.0f, y + 4.0f, Ui.TEXT, fullUp ? SideWindow.DIM : hot ? SideWindow.ACCENT : SideWindow.LABEL,
					false);
		}
		if (fullUp) {
			Ui.text(gr, "Up to 4 masks", x + 8.0f, menuY + 19.0f * adds.length + 2.0f, Ui.TEXT * 0.92f, 0xFFF25C5C, false);
		}
	}

	/** @return true if the click was the menu's (or closed it). */
	public static boolean menuClick(float mx, float my) {
		if (!menuOpen) {
			return false;
		}
		menuOpen = false;
		float x = Math.min(menuX, Ui.w() - 154.0f);
		if (mx >= x && mx < x + 150.0f && my >= menuY && my < menuY + 19.0f * adds().length) {
			addMask(adds()[(int) ((my - menuY) / 19.0f)]);
			return true;
		}
		return false;
	}

	/** 0 radial, 1 linear gradient, 2 subject, 3 vignette (a radial preset). */
	public static void addMask(int kind) {
		if (MASKS.size() >= MAX_MASKS) {
			Toast.show("Up to 4 masks: delete one first");
			return;
		}
		Layer L = new Layer(true);
		L.type = kind == 3 ? 1 : kind + 1;
		setType(L, L.type);
		if (kind == 3) {
			L.invert = true;
			L.ex = 1.2f;
			L.ey = 1.2f;
			L.feather = 80.0f;
			L.v[EXPOSURE] = -40.0f;
		}
		MASKS.add(L);
		picked = MASKS.size();
		allDirty();
	}

	private static void setType(Layer L, int type) {
		L.type = type;
		if (type == 1) {
			L.sx = 0.5f;
			L.sy = 0.5f;
			L.ex = 0.7f;
			L.ey = 0.7f;
		} else if (type == 2) {
			L.sx = 0.5f;
			L.sy = 0.25f;
			L.ex = 0.5f;
			L.ey = 0.75f;
		}
		changed = true;
	}

	private static float centreX(Layer L) {
		return L.type == 2 ? (L.sx + L.ex) * 0.5f : L.sx;
	}

	private static float centreY(Layer L) {
		return L.type == 2 ? (L.sy + L.ey) * 0.5f : L.sy;
	}

	private static void moveBy(Layer L, float dx, float dy) {
		float cx = Mc.clamp(centreX(L) + dx, 0.0f, 1.0f), cy = Mc.clamp(centreY(L) + dy, 0.0f, 1.0f);
		dx = cx - centreX(L);
		dy = cy - centreY(L);
		L.sx += dx;
		L.ex += dx;
		L.sy += dy;
		L.ey += dy;
		changed = true;
	}

	// ---- tone curve graph (140 high)

	private static int curveDrag = -1;

	private static void drawCurve(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1, float mx, float my) {
		Layer L = layer(picked);
		float gx0 = x0, gy0 = y0 + 4.0f, gx1 = x1, gy1 = y1 - 4.0f;
		Ui.fill(gr, gx0, gy0, gx1, gy1, 0x40000000);
		Ui.frame(gr, gx0, gy0, gx1, gy1, 1.0f, 0x33FFFFFF);
		for (int i = 1; i < 4; i++) {
			float gx = gx0 + (gx1 - gx0) * i / 4.0f, gy = gy0 + (gy1 - gy0) * i / 4.0f;
			Ui.fill(gr, gx, gy0, gx + Ui.px(), gy1, 0x18FFFFFF);
			Ui.fill(gr, gx0, gy, gx1, gy + Ui.px(), 0x18FFFFFF);
		}
		Ui.line(gr, gx0, gy1, gx1, gy0, 1.0f, 0x30FFFFFF);
		float[] table = curveTable(L.curve);
		float lx = gx0, ly = gy1 - (gy1 - gy0) * (table == null ? 0.0f : table[0]);
		for (int i = 1; i <= 48; i++) {
			float t = i / 48.0f, v = table == null ? t : look(table, t);
			float cx = gx0 + (gx1 - gx0) * t, cy = gy1 - (gy1 - gy0) * v;
			Ui.line(gr, lx, ly, cx, cy, 1.4f, SideWindow.ACCENT);
			lx = cx;
			ly = cy;
		}
		for (float[] p : L.curve) {
			float cx = gx0 + (gx1 - gx0) * p[0], cy = gy1 - (gy1 - gy0) * p[1];
			Ui.disc(gr, cx, cy, 4.0f, 0xFF141414);
			Ui.disc(gr, cx, cy, 3.0f, 0xFFF5F5F5);
		}
	}

	private static void curveMouse(int phase, float mx, float my, float x0, float y0, float x1, float y1) {
		Layer L = layer(picked);
		if (phase == 2) {
			curveDrag = -1;
			return;
		}
		float gy0 = y0 + 4.0f, gy1 = y1 - 4.0f;
		float px = Mc.clamp((mx - x0) / Math.max(1.0f, x1 - x0), 0.0f, 1.0f);
		float py = Mc.clamp((gy1 - my) / Math.max(1.0f, gy1 - gy0), 0.0f, 1.0f);
		if (phase == 0 || phase == 3) {
			int hit = -1;
			for (int i = 0; i < L.curve.size(); i++) {
				float cx = x0 + (x1 - x0) * L.curve.get(i)[0], cy = gy1 - (gy1 - gy0) * L.curve.get(i)[1];
				if (Math.hypot(mx - cx, my - cy) < 8.0) {
					hit = i;
				}
			}
			// the two fixed corners can be taken and moved: a click on one makes it a point standing on that edge,
			// which replaces the corner, so no extra bend appears next to it
			if (hit < 0 && phase == 0 && L.curve.size() < 12) {
				boolean hasStart = !L.curve.isEmpty() && L.curve.get(0)[0] <= 0.0005f;
				boolean hasEnd = !L.curve.isEmpty() && L.curve.get(L.curve.size() - 1)[0] >= 0.9995f;
				if (!hasStart && Math.hypot(mx - x0, my - gy1) < 8.0) {
					L.curve.add(0, new float[] {0.0f, 0.0f});
					hit = 0;
				} else if (!hasEnd && Math.hypot(mx - x1, my - gy0) < 8.0) {
					L.curve.add(new float[] {1.0f, 1.0f});
					hit = L.curve.size() - 1;
				}
			}
			if (phase == 3 && hit >= 0) {
				L.curve.remove(hit);   // double click deletes a point
				curveDrag = -1;
			} else if (hit >= 0) {
				curveDrag = hit;
			} else if (phase == 3) {
				return;   // the middle button on an empty spot: nothing to delete, and no new point
			} else if (L.curve.size() < 12) {
				int at = 0;
				while (at < L.curve.size() && L.curve.get(at)[0] < px) {
					at++;
				}
				L.curve.add(at, new float[] {px, py});
				curveDrag = at;
			}
		} else if (curveDrag >= 0 && curveDrag < L.curve.size()) {
			float lo = curveDrag > 0 ? L.curve.get(curveDrag - 1)[0] + 0.01f : 0.0f;
			float hi = curveDrag < L.curve.size() - 1 ? L.curve.get(curveDrag + 1)[0] - 0.01f : 1.0f;
			L.curve.get(curveDrag)[0] = Mc.clamp(px, lo, Math.max(lo, hi));
			L.curve.get(curveDrag)[1] = py;
		}
		DIRTY[picked] = true;
		changed = true;
	}

	// ------------------------------------------------------------------ masks on the picture (spec 7.3)

	/** The photo in menu units: x, y, w, h. */
	private static float[] photo() {
		if (saved != null) {
			return saved;
		}
		int[] box = Framing.cropRect(Math.round(Ui.w() * 16.0f), Math.round(Ui.h() * 16.0f));
		return new float[] {box[0] / 16.0f, box[1] / 16.0f, box[2] / 16.0f, box[3] / 16.0f};
	}

	private static int dragMask = -1, dragPart;   // part: 0 move, 1 width, 2 height, 3 end, 4 start
	private static float dragMx, dragMy;

	public static boolean dragging() {
		return dragMask >= 0;
	}

	public static void drawMasks(GuiGraphicsExtractor gr) {
		float[] ph = photo();
		for (int i = 0; i < MASKS.size(); i++) {
			Layer L = MASKS.get(i);
			if (!L.outline) {
				continue;
			}
			boolean act = i + 1 == picked;
			float cx = ph[0] + centreX(L) * ph[2], cy = ph[1] + centreY(L) * ph[3];
			if (L.type == 3) {
				if (act) {
					Ui.text(gr, L.invert ? "Subject mask (inverted): everything nearer or further than the focus distance"
							: "Subject mask: what sits at the focus distance (press " + PhotoControls.keyName("focus")
									+ " to set it)", ph[0] + 20.0f, ph[1] + 20.0f, Ui.TEXT, SideWindow.ACCENT, true);
				}
				continue;
			}
			if (act && L.type == 1) {
				float rx = Math.abs(L.ex - L.sx) * ph[2], ry = Math.abs(L.ey - L.sy) * ph[3];
				ellipse(gr, cx, cy, rx, ry, 1.6f, SideWindow.ACCENT);
				if (L.feather > 3.0f) {
					float k = 1.0f - L.feather / 100.0f;
					ellipse(gr, cx, cy, rx * k, ry * k, 1.0f, 0x6EFFE24D);
				}
				float[][] hs = {{cx - rx, cy}, {cx + rx, cy}, {cx, cy - ry}, {cx, cy + ry}};
				for (float[] p : hs) {
					Ui.disc(gr, p[0], p[1], 5.5f, 0xFF141414);
					Ui.disc(gr, p[0], p[1], 4.5f, 0xFFFFFFFF);
				}
			} else if (act) {
				float ax = ph[0] + L.sx * ph[2], ay = ph[1] + L.sy * ph[3], bx = ph[0] + L.ex * ph[2], by = ph[1] + L.ey * ph[3];
				Ui.line(gr, ax, ay, bx, by, 1.3f, SideWindow.ACCENT);
				float dx = bx - ax, dy = by - ay, len = Math.max(1.0f, (float) Math.hypot(dx, dy));
				float nx = -dy / len * 4000.0f, ny = dx / len * 4000.0f;
				Ui.line(gr, ax - nx, ay - ny, ax + nx, ay + ny, 1.2f, SideWindow.ACCENT);
				Ui.line(gr, bx - nx, by - ny, bx + nx, by + ny, 1.2f, SideWindow.ACCENT);
				Ui.line(gr, cx - nx, cy - ny, cx + nx, cy + ny, 1.2f, 0x6EFFE24D);
				Ui.disc(gr, ax, ay, 5.5f, 0xFF141414);
				Ui.disc(gr, ax, ay, 4.5f, 0xFFFFFFFF);
				Ui.disc(gr, bx, by, 5.5f, 0xFF141414);
				Ui.disc(gr, bx, by, 4.5f, 0xFFFFFFFF);
			}
			Ui.disc(gr, cx, cy, act ? 6.0f : 4.5f, act ? SideWindow.ACCENT : 0xB4F0F0F0);
		}
	}

	private static void ellipse(GuiGraphicsExtractor gr, float cx, float cy, float rx, float ry, float t, int col) {
		float lx = cx + rx, ly = cy;
		for (int i = 1; i <= 64; i++) {
			double a = i * Math.PI * 2.0 / 64.0;
			float x = cx + (float) Math.cos(a) * rx, y = cy + (float) Math.sin(a) * ry;
			Ui.line(gr, lx, ly, x, y, t, col);
			lx = x;
			ly = y;
		}
	}

	/** A left press on the picture while the Editor tab shows: always the Editor's. */
	public static void press(float mx, float my) {
		float[] ph = photo();
		dragMask = -1;
		dragMx = mx;
		dragMy = my;
		Layer A = picked > 0 ? MASKS.get(picked - 1) : null;
		if (A != null && A.outline && A.type != 3) {
			float cx = ph[0] + centreX(A) * ph[2], cy = ph[1] + centreY(A) * ph[3];
			if (A.type == 1) {
				float rx = Math.abs(A.ex - A.sx) * ph[2], ry = Math.abs(A.ey - A.sy) * ph[3];
				if (near(mx, my, cx - rx, cy) || near(mx, my, cx + rx, cy)) {
					start(picked - 1, 1);
				} else if (near(mx, my, cx, cy - ry) || near(mx, my, cx, cy + ry)) {
					start(picked - 1, 2);
				} else if (near(mx, my, cx, cy) || sq((mx - cx) / Math.max(1, rx)) + sq((my - cy) / Math.max(1, ry)) <= 1.0f) {
					start(picked - 1, 0);
				}
			} else {
				if (near(mx, my, ph[0] + A.sx * ph[2], ph[1] + A.sy * ph[3])) {
					start(picked - 1, 4);
				} else if (near(mx, my, ph[0] + A.ex * ph[2], ph[1] + A.ey * ph[3])) {
					start(picked - 1, 3);
				} else if (near(mx, my, cx, cy)) {
					start(picked - 1, 0);
				}
			}
		}
		for (int i = 0; dragMask < 0 && i < MASKS.size(); i++) {
			Layer L = MASKS.get(i);
			if (L.outline && L.type != 3 && near(mx, my, ph[0] + centreX(L) * ph[2], ph[1] + centreY(L) * ph[3])) {
				picked = i + 1;
				start(i, 0);
			}
		}
	}

	private static float sq(float v) {
		return v * v;
	}

	private static boolean near(float mx, float my, float x, float y) {
		return Math.hypot(mx - x, my - y) <= 12.0;
	}

	private static void start(int mask, int part) {
		dragMask = mask;
		dragPart = part;
	}

	public static void drag(float mx, float my) {
		if (dragMask < 0 || dragMask >= MASKS.size()) {
			return;
		}
		float[] ph = photo();
		Layer L = MASKS.get(dragMask);
		float px = (mx - ph[0]) / ph[2], py = (my - ph[1]) / ph[3];
		switch (dragPart) {
			case 0 -> moveBy(L, (mx - dragMx) / ph[2], (my - dragMy) / ph[3]);
			case 1 -> L.ex = L.sx + Math.max(0.015f, Math.abs(px - L.sx));
			case 2 -> L.ey = L.sy + Math.max(0.015f, Math.abs(py - L.sy));
			case 3 -> {
				L.ex = px;
				L.ey = py;
			}
			default -> {
				L.sx = px;
				L.sy = py;
			}
		}
		dragMx = mx;
		dragMy = my;
		changed = true;
	}

	public static void release() {
		dragMask = -1;
	}

	// ------------------------------------------------------------------ recipe files (spec 7b.5; this mod's own keys)

	private static String floats(float[] a, int n) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < n; i++) {
			b.append(i > 0 ? "," : "").append(a[i] == Math.round(a[i]) ? String.valueOf(Math.round(a[i])) : String.valueOf(a[i]));
		}
		return b.toString();
	}

	private static String curveText(Layer L) {
		StringBuilder b = new StringBuilder();
		for (float[] p : L.curve) {
			b.append(b.length() > 0 ? ";" : "").append(p[0]).append(',').append(p[1]);
		}
		return b.toString();
	}

	private static void readFloats(String s, float[] into) {
		String[] p = s.split(",");
		for (int i = 0; i < into.length && i < p.length; i++) {
			into[i] = Float.parseFloat(p[i].trim());
		}
	}

	private static void readCurve(String s, Layer L) {
		L.curve.clear();
		for (String pt : s.split(";")) {
			String[] xy = pt.split(",");
			if (xy.length == 2) {
				L.curve.add(new float[] {Mc.clamp(Float.parseFloat(xy[0]), 0.0f, 1.0f), Mc.clamp(Float.parseFloat(xy[1]), 0, 1)});
			}
		}
		L.curve.sort((a, b) -> Float.compare(a[0], b[0]));
	}

	public static String write(boolean withUi) {
		StringBuilder b = new StringBuilder();
		b.append("[photomode_recipe]\nversion=2\napp=minecraft\n\n[grade]\n");
		b.append("recipe=").append(FilmParams.RECIPE_NAMES[Mc.clamp(FilterSession.getRecipeIndex(), 0,
				FilmParams.RECIPE_NAMES.length - 1)]).append('\n');
		int own = CustomRecipes.editingSlot(FilterSession.getRecipeIndex());
		if (own >= 0 && !withUi) {
			b.append("custom=").append(CustomRecipes.text(own)).append('\n');   // the name alone is another look on another PC
		}
		b.append("strength=").append(FilterSession.strengthIndex()).append('\n');
		b.append("tweaks=").append(TWEAK[0]).append(',').append(TWEAK[1]).append(',').append(TWEAK[2]).append(',')
				.append(TWEAK[3]).append(',').append(TWEAK[4]).append('\n');
		b.append("effects=").append(vignette).append(',').append(bloom ? 1 : 0).append(',').append(bloomStrength).append(',')
				.append(bloomSize).append(',').append(bloomThreshold).append(',').append(ca ? 1 : 0).append(',')
				.append(caStrength).append(',').append(showEdit ? 1 : 0).append('\n');
		b.append("editor=").append(floats(FULL.v, COUNT)).append('\n');
		b.append("editor_point_curve=").append(curveText(FULL)).append('\n');
		if (cube != null) {
			ByteBuffer raw = ByteBuffer.allocate(cube.length * 4);
			raw.asFloatBuffer().put(cube);
			b.append("\n[lut]\nname=").append(cubeName).append("\nsize=").append(cubeSize).append("\ncube=")
					.append(Base64.getEncoder().encodeToString(raw.array())).append('\n');
		}
		b.append("\n[masks]\ncount=").append(MASKS.size()).append('\n');
		for (int i = 0; i < MASKS.size(); i++) {
			Layer L = MASKS.get(i);
			b.append("mask_").append(i).append('=').append(L.type).append(',').append(L.on ? 1 : 0).append(',')
					.append(L.invert ? 1 : 0).append(',').append(L.outline ? 1 : 0).append(',').append(L.feather).append(',')
					.append(L.range).append(',').append(L.sx).append(',').append(L.sy).append(',').append(L.ex).append(',')
					.append(L.ey).append('\n');
			b.append("mask_").append(i).append("_edit=").append(floats(L.v, COUNT)).append('\n');
			b.append("mask_").append(i).append("_curve=").append(curveText(L)).append('\n');
		}
		if (withUi) {
			b.append("\n[ui]\nfolded=");
			for (Map.Entry<String, Boolean> e : FOLDED.entrySet()) {
				if (e.getValue()) {
					b.append(e.getKey()).append('|');
				}
			}
			b.append('\n');
		}
		return b.toString();
	}

	/** @return null if read, else what was wrong (the toast). Nothing is changed unless the whole file reads. */
	public static String read(String text, boolean withRecipe) {
		Map<String, String> kv = new LinkedHashMap<>();
		String sec = "";
		for (String line : text.split("\r?\n")) {
			line = line.strip();
			if (line.startsWith("﻿")) {
				line = line.substring(1);
			}
			if (line.startsWith("[") && line.endsWith("]")) {
				sec = line.substring(1, line.length() - 1);
			} else if (line.contains("=")) {
				int eq = line.indexOf('=');
				kv.put(sec + "." + line.substring(0, eq).strip(), line.substring(eq + 1).strip());
			}
		}
		String ver = kv.get("photomode_recipe.version");
		if (!"1".equals(ver) && !"2".equals(ver)) {
			return "Unsupported recipe version";
		}
		if (!kv.containsKey("grade.editor") || !kv.containsKey("grade.effects")) {
			return "Recipe has a missing or invalid Editor setting";
		}
		Layer full = new Layer(false);
		List<Layer> masks = new ArrayList<>();
		float[] fx = new float[8], tw = new float[5];
		float[] newCube = null;
		int newSize = 0;
		try {
			readFloats(kv.get("grade.editor"), full.v);
			readFloats(kv.get("grade.effects"), fx);
			readFloats(kv.getOrDefault("grade.tweaks", "0,0,0,0,0"), tw);
			try {
				readCurve(kv.getOrDefault("grade.editor_point_curve", ""), full);
			} catch (RuntimeException e) {
				return "Recipe contains an invalid point curve";
			}
			if (kv.containsKey("lut.cube")) {
				try {
					newSize = Integer.parseInt(kv.get("lut.size"));
					ByteBuffer raw = ByteBuffer.wrap(Base64.getDecoder().decode(kv.get("lut.cube")));
					newCube = new float[raw.remaining() / 4];
					raw.asFloatBuffer().get(newCube);
					if (newSize < 2 || newSize > 65 || newCube.length != newSize * newSize * newSize * 3) {
						return "Recipe contains an invalid LUT";
					}
				} catch (RuntimeException e) {
					return "Recipe contains an invalid LUT";
				}
			}
			int count = Integer.parseInt(kv.getOrDefault("masks.count", "0"));
			try {
				for (int i = 0; i < count && i < MAX_MASKS; i++) {
					Layer L = new Layer(true);
					float[] m = new float[10];
					readFloats(kv.get("masks.mask_" + i), m);
					L.type = Mc.clamp(Math.round(m[0]), 1, 3);
					L.on = m[1] != 0;
					L.invert = m[2] != 0;
					L.outline = m[3] != 0;
					L.feather = Mc.clamp(m[4], 0, 100);
					L.range = Mc.clamp(m[5], 0.05f, 3.0f);
					L.sx = m[6];
					L.sy = m[7];
					L.ex = m[8];
					L.ey = m[9];
					readFloats(kv.get("masks.mask_" + i + "_edit"), L.v);
					readCurve(kv.getOrDefault("masks.mask_" + i + "_curve", ""), L);
					masks.add(L);
				}
			} catch (RuntimeException e) {
				return "Recipe contains an invalid mask";
			}
		} catch (RuntimeException e) {
			return "Recipe has a missing or invalid Editor setting";
		}
		System.arraycopy(full.v, 0, FULL.v, 0, COUNT);
		FULL.curve.clear();
		FULL.curve.addAll(full.curve);
		MASKS.clear();
		MASKS.addAll(masks);
		picked = 0;
		vignette = Mc.clamp(Math.round(fx[0]), -100, 100);
		bloom = fx[1] != 0;
		bloomStrength = Math.round(fx[2]);
		bloomSize = Math.round(fx[3]);
		bloomThreshold = Math.round(fx[4]);
		ca = fx[5] != 0;
		caStrength = Math.round(fx[6]);
		showEdit = fx[7] != 0;
		for (int i = 0; i < 5; i++) {
			TWEAK[i] = Mc.clamp(Math.round(tw[i]), -5, 5);
		}
		cube = newCube;
		cubeSize = newSize;
		cubeName = newCube == null ? "" : kv.getOrDefault("lut.name", "LUT");
		if (withRecipe) {
			String name = kv.getOrDefault("grade.recipe", "");
			if (kv.containsKey("grade.custom")) {
				int slot = CustomRecipes.adopt(name, kv.get("grade.custom"));
				if (slot < 0) {
					noSlot = true;
					name = "";
				} else {
					name = CustomRecipes.slotName(slot);
				}
			}
			for (int i = 0; i < FilmParams.RECIPE_NAMES.length; i++) {
				if (FilmParams.RECIPE_NAMES[i].equals(name)) {
					FilterSession.setRecipeIndex(i);
				}
			}
			try {
				FilterSession.setStrengthIndex(Integer.parseInt(kv.getOrDefault("grade.strength", "10")));
			} catch (RuntimeException e) {
				// keep the strength
			}
		}
		FOLDED.clear();
		for (String s : kv.getOrDefault("ui.folded", "").split("\\|")) {
			if (!s.isEmpty()) {
				FOLDED.put(s, true);
			}
		}
		allDirty();
		return null;
	}

	/** A table made for the colours lo..hi, as one for 0..1 of the same size (colours outside lo..hi get its edge). */
	static float[] toUnit(float[] c, int n, float[] lo, float[] hi) {
		boolean unit = true;
		for (int i = 0; i < 3; i++) {
			if (!(hi[i] > lo[i])) {
				throw new IllegalArgumentException("DOMAIN");
			}
			unit &= lo[i] == 0.0f && hi[i] == 1.0f;
		}
		if (unit) {
			return c;
		}
		float[] out = new float[c.length];
		int[] at = new int[3];
		float[] f = new float[3];
		for (int b = 0; b < n; b++) {
			for (int g = 0; g < n; g++) {
				for (int r = 0; r < n; r++) {
					int[] rgb = {r, g, b};
					for (int i = 0; i < 3; i++) {
						float p = Mc.clamp((rgb[i] / (n - 1.0f) - lo[i]) / (hi[i] - lo[i]), 0.0f, 1.0f) * (n - 1);
						at[i] = Math.min(n - 2, (int) p);
						f[i] = p - at[i];
					}
					for (int k = 0; k < 8; k++) {
						float w = 1.0f;
						int from = 0;
						for (int i = 2; i >= 0; i--) {
							int up = k >> i & 1;
							w *= up == 1 ? f[i] : 1.0f - f[i];
							from = from * n + at[i] + up;
						}
						for (int ch = 0; ch < 3; ch++) {
							out[((b * n + g) * n + r) * 3 + ch] += w * c[from * 3 + ch];
						}
					}
				}
			}
		}
		return out;
	}

	/** Reads a text .cube table (spec 7b.5). @return null if loaded, else the toast. */
	public static String readCube(File f) {
		try {
			if (f.length() > 16L * 1024 * 1024) {
				return "Could not read a supported 3D .cube LUT";
			}
			int size = 0;
			List<Float> vals = new ArrayList<>();
			float[] lo = {0, 0, 0}, hi = {1, 1, 1};
			for (String line : SafeFiles.read(f.toPath()).split("\\R")) {
				line = line.strip();
				if (line.startsWith("﻿")) {
					line = line.substring(1).strip();
				}
				if (line.isEmpty() || line.startsWith("#")) {
					continue;
				}
				if (line.startsWith("LUT_3D_SIZE")) {
					size = Integer.parseInt(line.substring(11).strip());
				} else if (line.startsWith("DOMAIN_M") && line.length() > 11) {
					String[] p = line.substring(10).strip().split("\\s+");
					for (int i = 0; i < 3; i++) {
						(line.startsWith("DOMAIN_MIN") ? lo : hi)[i] = Float.parseFloat(p[i]);
					}
				} else if (Character.isLetter(line.charAt(0))) {
					if (line.startsWith("LUT_1D")) {
						return "Could not read a supported 3D .cube LUT";
					}
				} else {
					String[] p = line.split("\\s+");
					if (p.length != 3) {
						return "Could not read a supported 3D .cube LUT";
					}
					for (String s : p) {
						float v = Float.parseFloat(s);
						if (!Float.isFinite(v) || Math.abs(v) > 10000.0f) {
							return "Could not read a supported 3D .cube LUT";
						}
						vals.add(v);
					}
				}
			}
			if (size < 2 || size > 65 || vals.size() != size * size * size * 3) {
				return "Could not read a supported 3D .cube LUT";
			}
			float[] c = new float[vals.size()];
			for (int i = 0; i < c.length; i++) {
				c[i] = vals.get(i);
			}
			cube = toUnit(c, size, lo, hi);
			cubeSize = size;
			cubeName = f.getName();
			FULL.v[LUT_AMOUNT] = 100.0f;
			allDirty();
			return null;
		} catch (Exception e) {
			return "Could not read a supported 3D .cube LUT";
		}
	}

	private static File recipeDir() {
		File d = new File(Minecraft.getInstance().gameDirectory, "realcamera/recipes");
		d.mkdirs();
		return d;
	}

	public static boolean saveTo(File f) {
		return saveTo(f, write(false));
	}

	private static boolean saveTo(File f, String text) {
		try {
			SafeFiles.write(f.toPath(), text);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	private static boolean noSlot;

	public static String loadFrom(File f) {
		noSlot = false;
		if (f.getName().toLowerCase(Locale.ROOT).endsWith(".cube")) {
			String err = readCube(f);
			return err == null ? "Loaded LUT " + f.getName() : err;
		}
		try {
			String err = read(SafeFiles.read(f.toPath()), saved == null);
			return err != null ? err : noSlot ? "Loaded, but not its film recipe: Custom 1, 2 and 3 are all in use" : "Loaded recipe " + f.getName();
		} catch (Exception e) {
			return "Could not read the recipe file";
		}
	}

	public static void exportDialog() {
		String text = write(false);   // as it is now: the game runs on while the window is open
		try {
			Dialogs.save("Save photo recipe", "Photo recipe (*.pmrecipe)", new File(recipeDir(), "Look.pmrecipe"), got -> {
				File f = got.getName().endsWith(".pmrecipe") ? got : new File(got.getPath() + ".pmrecipe");
				Toast.show(saveTo(f, text) ? "Saved recipe " + f.getName() : "Could not save the recipe");
			}, "pmrecipe");
		} catch (Throwable t) {
			Toast.show("Could not open the recipe file picker");
		}
	}

	public static void importDialog() {
		int forEdit = edits;
		try {
			Dialogs.open("Import recipe or 3D LUT", "Recipe or LUT (*.pmrecipe;*.cube)", recipeDir(),
					got -> {
						if (forEdit == edits) {   // else an edit screen was closed or opened meanwhile: it is not for that
							Toast.show(loadFrom(got));
						}
					}, "pmrecipe", "cube");
		} catch (Throwable t) {
			Toast.show("Could not open the recipe file picker");
		}
	}

	// ---- kept between game starts

	private static File stateFile() {
		return new File(Minecraft.getInstance().gameDirectory, "config/realcamera_editor.ini");
	}

	public static void load() {
		try {
			File f = stateFile();
			if (f.isFile()) {
				String err = read(SafeFiles.read(f.toPath()), false);
				if (err != null) {
					SafeFiles.keepBad(f.toPath());
					PhotoControls.LOGGER.warn("[Photo Mode] editor settings not read: {}", err);
				}
			}
		} catch (Exception e) {
			PhotoControls.LOGGER.warn("[Photo Mode] editor settings not read: {}", e.toString());
		}
		changed = false;
	}

	public static void saveIfChanged() {
		if (!changed || saved != null) {
			return;
		}
		changed = false;
		try {
			SafeFiles.write(stateFile().toPath(), write(true));
		} catch (Exception e) {
			PhotoControls.LOGGER.warn("[Photo Mode] editor settings not saved: {}", e.toString());
		}
	}

	// ------------------------------------------------------------------ for the background test

	/** One number of the loaded LUT; -1 = no LUT. */
	public static float testCube(int i) {
		return cube == null ? -1.0f : cube[i];
	}

	public static void testNoCube() {
		cube = null;
		allDirty();
	}

	public static void testSet(int layerIndex, int index, float value) {
		Layer L = layer(layerIndex);
		if (L != null) {
			set(L, layerIndex, index, value);
		}
	}

	/** The curve through (0, 0.2), (0.5, 0.6) and the fixed (1, 1), read at nine places (a test of the end points). */
	public static String testCurveText() {
		float[] t = curveTable(List.of(new float[] {0.0f, 0.2f}, new float[] {0.5f, 0.6f}));
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i <= 8; i++) {
			sb.append(String.format(java.util.Locale.ROOT, "%.3f ", look(t, i / 8.0f)));
		}
		return sb.toString().trim();
	}

	public static void testCurve(float x, float y) {
		FULL.curve.add(new float[] {x, y});
		FULL.curve.sort((a, b) -> Float.compare(a[0], b[0]));
		DIRTY[0] = true;
	}

	public static void testPick(int i) {
		picked = Mc.clamp(i, 0, MASKS.size());
	}

	public static String describe() {
		return "masks " + MASKS.size() + ", picked " + picked + ", full frame plain " + FULL.plainColour(false)
				+ ", saturation " + Math.round(FULL.v[SATURATION]) + ", vignette " + vignette + ", bloom " + bloom + ", ca " + ca + ", grain " + Math.round(FULL.v[GRAIN]);
	}
}
