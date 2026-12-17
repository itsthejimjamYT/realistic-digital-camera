package com.itsthejimjam.realcamera.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;


/**
 * User-tunable rendering settings, saved to {@code config/realcamera.json}.
 * Everything here is a multiplier or offset on top of the built-in tuned formulas, so a
 * fresh file (all defaults) renders identically to having no config at all.
 *
 * <p>Read live every frame by {@link DofParams} and {@link ExposureParams}, so edits
 * from the panel's "Mod Settings" tab take effect immediately. The getters clamp, so a
 * hand-edited file can't break rendering.
 */
public final class JbsConfig {

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH =
			Loader.configDir().resolve("realcamera.json");

	private static JbsConfig instance = new JbsConfig();

	// ---- Depth of field ----
	/** Multiplies the CoC ramp rate. 1 = as tuned. */
	public float blurIntensity = 1.0f;
	/** Multiplies the peak bokeh radius. 1 = as tuned. */
	public float blurRadius = 1.0f;
	/** Extra gain on the far "no depth" layer (sky + LOD terrain with no depth). */
	public float backgroundBlurGain = 1.3f;
	/** Dioptric knee width — how gently blur eases in around the focus plane. */
	public float focusTransitionSoftness = 0.045f;
	/** How much out-of-focus highlights bloom toward bright discs. 0 = off. */
	public float highlightBloom = 0.25f;
	/** Luma above which a sample counts as a highlight for the bloom. */
	public float highlightThreshold = 0.80f;
	/** Blur radius, in reference pixels, at which the effect is fully faded in. */
	public float blurOnsetPixels = 5.5f;

	// ---- Grain ----
	/** Multiplies ISO-driven grain. 0 = never any grain, 1 = as tuned. */
	public float grainAmount = 1.0f;
	/** Grain cell size. 1 = as tuned, higher = coarser. */
	public float grainSize = 1.0f;
	/** ISO at which grain begins to appear. */
	public int grainOnsetIso = 3200;


	// ---- Long exposure ----
	/** How strongly transient highlights (star trails) are recovered above the plain
	 *  average. 0 = off (plain averaged blur only), 1 = up to the brightest value seen.
	 *  Default kept low — at full strength recovered stars read as noticeably harsher/
	 *  punchier than a real trail should look. */
	public float starTrailIntensity = 0.15f;

	// ---- RAW Mode ----
	/** Also save a second, high-precision 16-bit file alongside the normal photo — the
	 *  camera-accurate exposure/white-balance only, skipping the destructive contrast
	 *  crush / film recipe / highlight clamp the normal 8-bit photo applies, so real
	 *  shadow/highlight detail survives for recovery in an editor. Off by default: it's
	 *  extra capture time and disk space, and most shots don't need it. */
	// Config key was "saveEnhancedFile" before the rename — still read from older config files.
	@SerializedName(value = "saveRawFile", alternate = {"saveEnhancedFile"})
	public boolean saveRawFile = false;

	// ---- HDR bracket merge ----
	/** When a bracket sequence finishes, fuse the frames in-mod into one 16-bit HDR file
	 *  instead of saving each bracket frame separately. On by default — separate JPEG
	 *  brackets merged externally lose shadow detail before the merge even happens (JPEG's
	 *  8-bit + lossy compression), so the in-mod merge is strictly the better default; the
	 *  "Save Each" option stays available for anyone who wants to merge with different
	 *  tools/settings themselves. */
	public boolean autoMergeHdr = true;

	/** The values as they are in the file (the settings screen edits them, then calls {@link #save}). */
	public static JbsConfig get() {
		return instance;
	}

	// ---- clamped accessors ----

	public static float blurIntensity() {
		return Mc.clamp(instance.blurIntensity, 0.25f, 3.0f);
	}

	public static float blurRadius() {
		return Mc.clamp(instance.blurRadius, 0.25f, 3.0f);
	}

	public static float backgroundBlurGain() {
		return Mc.clamp(instance.backgroundBlurGain, 0.5f, 3.0f);
	}

	public static float focusTransitionSoftness() {
		return Mc.clamp(instance.focusTransitionSoftness, 0.01f, 0.15f);
	}

	public static float highlightBloom() {
		return Mc.clamp(instance.highlightBloom, 0.0f, 1.0f);
	}

	public static float highlightThreshold() {
		return Mc.clamp(instance.highlightThreshold, 0.5f, 0.95f);
	}

	public static float blurOnsetPixels() {
		return Mc.clamp(instance.blurOnsetPixels, 1.0f, 15.0f);
	}

	public static float grainAmount() {
		return Mc.clamp(instance.grainAmount, 0.0f, 3.0f);
	}

	public static float grainSize() {
		return Mc.clamp(instance.grainSize, 0.5f, 3.0f);
	}

	public static int grainOnsetIso() {
		return Mc.clamp(instance.grainOnsetIso, 200, 25600);
	}


	public static float starTrailIntensity() {
		return Mc.clamp(instance.starTrailIntensity, 0.0f, 1.0f);
	}

	// ---- panel wiring: each knob as a discrete option list, matching the panel's cell
	//      model. Editing one writes the live value; the file is re-saved when the panel
	//      closes (see saveIfDirty). ----

	private static boolean dirty = false;

	/** One tunable value presented as an evenly-stepped list of options. */
	public static final class Knob {
		private final float min;
		private final float step;
		private final float def;
		private final Supplier<Float> get;
		private final Consumer<Float> set;
		public final String[] options;

		private Knob(float min, float max, float step, float def, String fmt,
				Supplier<Float> get, Consumer<Float> set) {
			this.min = min;
			this.step = step;
			this.def = def;
			this.get = get;
			this.set = set;
			int n = Math.max(2, Math.round((max - min) / step) + 1);
			this.options = new String[n];
			for (int i = 0; i < n; i++) {
				this.options[i] = String.format(Locale.ROOT, fmt, min + i * step);
			}
		}

		public int index() {
			return Mc.clamp(Math.round((get.get() - min) / step), 0, options.length - 1);
		}

		public void select(int i) {
			set.accept(min + Mc.clamp(i, 0, options.length - 1) * step);
			dirty = true;
		}

		public void step(int dir) {
			select(index() + dir);
		}

		public void reset() {
			set.accept(def);
			dirty = true;
		}
	}

	private static JbsConfig c() {
		return instance;
	}

	public static final Knob BLUR_INTENSITY = new Knob(0.25f, 3.0f, 0.05f, 1.0f, "%.2fx",
			() -> c().blurIntensity, v -> c().blurIntensity = v);
	public static final Knob BLUR_RADIUS = new Knob(0.25f, 3.0f, 0.05f, 1.0f, "%.2fx",
			() -> c().blurRadius, v -> c().blurRadius = v);
	public static final Knob BACKGROUND_BLUR = new Knob(0.5f, 3.0f, 0.05f, 1.3f, "%.2fx",
			() -> c().backgroundBlurGain, v -> c().backgroundBlurGain = v);
	public static final Knob FOCUS_SOFTNESS = new Knob(0.01f, 0.15f, 0.005f, 0.045f, "%.3f",
			() -> c().focusTransitionSoftness, v -> c().focusTransitionSoftness = v);
	public static final Knob HIGHLIGHT_BLOOM = new Knob(0.0f, 1.0f, 0.05f, 0.25f, "%.2f",
			() -> c().highlightBloom, v -> c().highlightBloom = v);
	public static final Knob HIGHLIGHT_THRESHOLD = new Knob(0.5f, 0.95f, 0.01f, 0.80f, "%.2f",
			() -> c().highlightThreshold, v -> c().highlightThreshold = v);
	public static final Knob BLUR_ONSET = new Knob(1.0f, 15.0f, 0.5f, 5.5f, "%.1f px",
			() -> c().blurOnsetPixels, v -> c().blurOnsetPixels = v);
	public static final Knob GRAIN_AMOUNT = new Knob(0.0f, 3.0f, 0.05f, 1.0f, "%.2fx",
			() -> c().grainAmount, v -> c().grainAmount = v);
	public static final Knob GRAIN_SIZE = new Knob(0.5f, 3.0f, 0.05f, 1.0f, "%.2fx",
			() -> c().grainSize, v -> c().grainSize = v);
	public static final Knob STAR_TRAILS = new Knob(0.0f, 1.0f, 0.05f, 0.15f, "%.2f",
			() -> c().starTrailIntensity, v -> c().starTrailIntensity = v);

	/** Grain-onset ISO, presented as full stops (ISO 200..25600). */
	public static final String[] GRAIN_ISO_OPTIONS = {
			"ISO 200", "ISO 400", "ISO 800", "ISO 1600", "ISO 3200", "ISO 6400", "ISO 12800", "ISO 25600"};

	public static int grainOnsetIsoIndex() {
		int stop = (int) Math.round(Math.log(c().grainOnsetIso / 100.0) / Math.log(2.0));
		return Mc.clamp(stop - 1, 0, GRAIN_ISO_OPTIONS.length - 1);
	}

	public static void setGrainOnsetIsoIndex(int i) {
		c().grainOnsetIso = 100 << (Mc.clamp(i, 0, GRAIN_ISO_OPTIONS.length - 1) + 1);
		dirty = true;
	}

	public static void stepGrainOnsetIso(int dir) {
		setGrainOnsetIsoIndex(grainOnsetIsoIndex() + dir);
	}

	public static void resetGrainOnsetIso() {
		c().grainOnsetIso = 3200;
		dirty = true;
	}

	/** Shot tab, Save To: where photos go; empty = the game's screenshots folder. */
	private String photoDir = "";

	public static String photoDir() {
		return c().photoDir;
	}

	public static void setPhotoDir(String dir) {
		c().photoDir = dir == null ? "" : dir;
		save();
	}

	/** Side windows' place and size, by window: "x y width height" (x, y as screen fractions; -1 = default). */
	private java.util.Map<String, String> sideLayout = new java.util.HashMap<>();

	public static String sideLayout(String key) {
		java.util.Map<String, String> m = c().sideLayout;
		return m == null ? null : m.get(key);
	}

	public static void setSideLayout(String key, String value) {
		if (c().sideLayout == null) {
			c().sideLayout = new java.util.HashMap<>();
		}
		if (value == null) {
			c().sideLayout.remove(key);
		} else {
			c().sideLayout.put(key, value);
		}
		save();
	}

	/** Shot > File Type: PNG 16-bit (spec default) or 8-bit. */
	private boolean png16 = true;

	public static boolean png16() {
		return c().png16;
	}

	public static void setPng16(boolean on) {
		c().png16 = on;
		save();
	}

	public static final String[] TOGGLE = {"Off", "On"};

	public static int rawFileIndex() {
		return c().saveRawFile ? 1 : 0;
	}

	public static void setRawFileIndex(int i) {
		c().saveRawFile = i == 1;
		dirty = true;
	}

	public static void stepRawFile(int dir) {
		c().saveRawFile = !c().saveRawFile;
		dirty = true;
	}

	public static void resetRawFile() {
		c().saveRawFile = false;
		dirty = true;
	}

	public static final String[] HDR_MERGE_OPTIONS = {"Save Each", "Auto Merge"};

	public static int hdrMergeIndex() {
		return c().autoMergeHdr ? 1 : 0;
	}

	public static void setHdrMergeIndex(int i) {
		c().autoMergeHdr = i == 1;
		dirty = true;
	}

	public static void stepHdrMerge(int dir) {
		c().autoMergeHdr = !c().autoMergeHdr;
		dirty = true;
	}

	public static void resetHdrMerge() {
		c().autoMergeHdr = true;
		dirty = true;
	}

	// ---- load / save ----

	/** Persist if a panel edit changed anything (called when the panel closes). */
	public static void saveIfDirty() {
		if (dirty) {
			dirty = false;
			save();
		}
	}

	public static void load() {
		if (Files.exists(PATH)) {
			try (Reader r = Files.newBufferedReader(PATH, StandardCharsets.UTF_8)) {
				JbsConfig loaded = GSON.fromJson(r, JbsConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (Exception e) {
				PhotoControls.LOGGER.warn(
						"[Photo Mode] could not read {} — using defaults: {}",
						PATH.getFileName(), e.toString());
			}
		}
		save(); // normalise / create the file so it's there to hand-edit
	}

	public static void save() {
		try {
			Files.createDirectories(PATH.getParent());
			try (Writer w = Files.newBufferedWriter(PATH, StandardCharsets.UTF_8)) {
				GSON.toJson(instance, w);
			}
		} catch (IOException e) {
			PhotoControls.LOGGER.error("[Photo Mode] could not write {}: {}",
					PATH.getFileName(), e.toString());
		}
	}

	private JbsConfig() {
	}
}
