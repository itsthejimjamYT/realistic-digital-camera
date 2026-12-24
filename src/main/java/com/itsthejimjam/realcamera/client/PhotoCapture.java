package com.itsthejimjam.realcamera.client;

import java.io.File;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.util.Util;

import org.lwjgl.glfw.GLFW;

/**
 * The shutter. On request {@link WindowSizeMixin} reports the chosen output resolution ({@link Framing}) as the window's
 * size, so the game draws at it; the real window is never touched (it grew to the photo's size up to 1.1.1, issue 1),
 * and the frame is grabbed at the end of {@code renderFrame}, and written to {@code <gameDir>/photos/}
 * (Shot tab, Save To).
 *
 * <p>The world stands still from the press until the photo is done. Slow shutters (see {@link LongExposure}) step it
 * forward by exactly the shutter's worth of ticks, spread over the sub-frames, and stack those on the CPU; the stack
 * then goes back through the effect chain so blur, look and grain still apply. A bracket ({@link Bracket}) draws its
 * frames one after the other, each at its own exposure, and saves them or fuses them ({@link HdrMerge}).
 */
public final class PhotoCapture {

	private static final int IDLE = 0;
	private static final int RESIZING = 1;
	private static final int EXPOSING = 2;
	private static final int DEVELOP = 3;

	private static volatile int phase = IDLE;
	private static volatile boolean grabQueued = false;
	private static volatile boolean chainReady = false;
	private static int waitFrames = 0;
	/**
	 * With a shader pack, frames drawn at the photo's size before it is taken: a pack starts its own exposure, clouds
	 * and other smoothing over frames again when the picture changes size, so the first frame at the new size is
	 * darker and has no clouds (James 2026-12-13: "in game preview vs actual photo, much different").
	 */
	public static int packSettleFrames = 90;
	private static int packSettled = 0;
	private static boolean packNeedsSettle = false;
	private static final int MAX_WAIT_FRAMES = 24;
	/** Hard ceiling on the resize wait so a stuck resize fails loudly instead of hanging. */
	private static int resizeWaitFrames = 0;
	private static final int MAX_RESIZE_WAIT_FRAMES = 200;


	// --- long exposure: the frozen world is stepped by exactly the shutter's worth of ticks ---
	private static boolean longExposure = false;
	private static int subFrames = 0;
	private static int stacked = 0;
	private static int lastStackFrames = 0;
	private static double exposureSeconds = 0.0;
	private static int totalExposureTicks = 0;
	private static int ticksSteppedSoFar = 0;
	private static boolean waitingForStep = false;
	/** Frames to let the picture settle after the resize before the first one counts. */
	private static int warmupLeft = 0;
	private static volatile boolean readbackInFlight = false;
	/** Decided once per frame, before the HUD renders — see {@link #beginFrame()}. */
	private static volatile boolean sampleThisFrame = false;
	private static final String NO_MEMORY = "Not enough memory for a long exposure this big: pick a smaller Photo Size";
	private static final ExposureStack STACK = new ExposureStack();
	private static GpuTexture stackTex;
	private static GpuTextureView stackView;

	// --- exposure bracketing ---
	private static float[] bracketEvs = null;   // null = not a bracketed capture
	private static int bracketIdx = 0;
	private static volatile float bracketBiasEv = 0.0f;

	/** EV bias for the bracket frame being drawn now, read by {@link ExposureParams}. */
	public static float bracketBiasEv() {
		return bracketBiasEv;
	}

	/** The start of this shot's file names, from the moment the shutter was pressed: the photo, its RAW file and the
	 *  frames of a bracket belong together. */
	private static String shotStem = "";

	private PhotoCapture() {
	}

	private static volatile File lastSaved;
	private static volatile int savedCount;

	/** The photo file written last (null before the first), once it is completely on disk. */
	public static File lastSavedFile() {
		return lastSaved;
	}

	/** How many photos have been written this session. */
	public static int savedCount() {
		return savedCount;
	}

	private static volatile String lastNote = "";

	/** What the last photo did about its size (test and log). */
	public static String lastNote() {
		return lastNote;
	}

	public static void request() {
		if (phase != IDLE || !FilterSession.isActive()) {
			return;
		}
		if (PhotoModeSession.noLensAttached()) {
			Toast.error("Attach a lens to shoot");   // no glass on the mount: the shutter is dead, as on a real body
			return;
		}
		String noRoom = PhotoModeSession.cardProblem(filesPerShot());
		if (noRoom != null) {
			Toast.error(noRoom);
			return;
		}
		cardWriter = PhotoModeSession.cardWriter();
		cardEraser = cardWriter == null ? null : PhotoModeSession.cardEraser();
		progressAt = System.currentTimeMillis();
		CameraSounds.shutter(PhotoModeSession.deviceItem());
		// The world stands still from the press until the photo is done: the resize, the settling and every frame of a
		// bracket take real time, and the sun, the clouds and the mobs must not move on from the moment that was
		// clicked. A long exposure steps it forward by its own exact ticks (see beginFrame).
		boolean still = Freeze.worldFrozen() || Freeze.frozenByPlayer();
		Freeze.holdForShot();
		frozeForShot = true;
		double sec = FilterSession.getShutterSeconds();
		bracketEvs = bracketing() ? Bracket.offsets() : null;   // a bracket takes the place of a long exposure
		bracketIdx = 0;
		bracketBiasEv = 0.0f;
		longExposure = longExposing();
		subFrames = longExposure ? LongExposure.subFrames(sec) : 1;
		if (longExposure && PhotoModeSession.handheldShakeShot()) {
			subFrames = Math.max(subFrames, 18);   // smoother sweep, and the pack's dither averages out
		}
		exposureSeconds = sec;
		// Freeze Time (or the player's own /tick freeze) was on already: the world stays as it is, only the camera's own shake blurs
		totalExposureTicks = longExposure && !still ? LongExposure.totalTicks(sec) : 0;
		ticksSteppedSoFar = 0;
		waitingForStep = false;
		stacked = 0;
		shotStem = newStem();
		plan(false);
		phase = RESIZING;
		grabQueued = false;
		chainReady = false;
		waitFrames = 0;
		packSettled = 0;
		var live = Mc.main();
		if (live == null || live.width != planW || live.height != planH || tiled) {
			HeldFrame.hold();   // the window keeps the live picture while the game draws at the photo's size
		}
		packNeedsSettle = ShaderPackCompat.shaderPackActive()
				&& (live == null || live.width != planW || live.height != planH);
		resizeWaitFrames = 0;
		warmupLeft = packNeedsSettle ? packSettleFrames : bracketEvs != null ? 8 : 3;
		readbackInFlight = false;
		sampleThisFrame = false;
		if (EXPERIMENTAL && JbsConfig.get().saveRawFile && bracketEvs == null && doubleExposure == 0 && !wantsRawFile()) {
			Toast.show(rawRefusal("RAW file"));
		}
		if (bracketEvs != null && JbsConfig.get().autoMergeHdr && !wantsHdrMerge()) {
			Toast.show(rawRefusal("HDR merge") + ": saving each frame");
		}
	}

	/** Where this shot's files are noted down (see {@link PhotoModeSession#cardWriter}); null = no card. */
	private static volatile java.util.function.Function<String, com.itsthejimjam.realcamera.card.CardPayloads.Taken> cardWriter;

	/** Takes a name off that card again; null = no card. */
	private static volatile java.util.function.Function<String, com.itsthejimjam.realcamera.card.CardPayloads.Erase> cardEraser;

	/** Photos the next press writes (the RAW file beside a photo is part of it). */
	private static int filesPerShot() {
		return !bracketing() || JbsConfig.get().autoMergeHdr && ShaderPackCompat.shaderPackActive() ? 1 : Bracket.offsets().length;
	}

	private static String rawRefusal(String what) {
		return !HdrCapture.SUPPORTED ? what + " is not on this Minecraft version"
				: ShaderPackCompat.shaderPackActive() ? what + " skipped, over " + RAW_MAX_EDGE + " pixels"
				: what + " needs a shader pack";
	}

	/** The next press fires a bracket (a double exposure takes single photos). */
	private static boolean bracketing() {
		return Bracket.on() && doubleExposure == 0;
	}

	/** The next press is a long exposure. */
	private static boolean longExposing() {
		return !bracketing() && PhotoModeSession.willLongExpose();
	}

	public static boolean wantsBigFrame() {
		return phase != IDLE;
	}

	/** A 16-bit photo can be taken now (not a double exposure: that blend is 8-bit; not a raw long-exposure frame). */
	public static boolean wants16() {
		return phase != IDLE && doubleExposure == 0 && bracketEvs == null && !isLongExposureStacking();
	}

	/** True only while a long exposure is stacking raw sub-frames — the effect chain is
	 *  held off then (each sub-frame must be the raw, ungraded scene) and the stack is
	 *  graded once at the end, in {@link #developStack}. */
	public static boolean isLongExposureStacking() {
		return phase == EXPOSING && longExposure;
	}

	/** This whole capture is a long exposure (any phase). */
	public static boolean isLongExposureCapture() {
		return phase != IDLE && longExposure;
	}

	/** Long-edge cap of the RAW file and the HDR merge: their own buffers come on top of the photo's. A large capture
	 *  once froze the whole PC (the graphics driver); after the causes were fixed (see HdrCapture) sizes up to the 8K
	 *  tier were tested one by one. Drop back at once if it ever misbehaves. */
	private static final int RAW_MAX_EDGE = 7680;

	/** Hard kill switch for the RAW file and the HDR merge, see {@link #RAW_MAX_EDGE}. */
	private static final boolean RAW_FILE_DISABLED = false;

	/** The high-precision path can run for this photo: only the shader-pack hook feeds {@link HdrCapture}, so without a
	 *  pack there would be no data and the file would silently be missing. */
	private static boolean hdrPossible() {
		return HdrCapture.SUPPORTED && !RAW_FILE_DISABLED && phase != IDLE && !tiled && ShaderPackCompat.shaderPackActive()
				&& Math.max(overrideWidth(), overrideHeight()) <= RAW_MAX_EDGE;
	}

	/**
	 * HDR bracketing and RAW files: still experimental, so off and out of the menu on every version (James 2026-12-19: "these
	 * are still experimental and not working properly yet"). The code stays; true brings both back. A setting saved while they
	 * were offered is kept in the config file but has no effect.
	 */
	public static final boolean EXPERIMENTAL = false;

	public static boolean experimental() {
		return EXPERIMENTAL;
	}

	/** A 16-bit RAW file is saved next to this photo (single shot or long exposure). */
	public static boolean wantsRawFile() {
		return EXPERIMENTAL && JbsConfig.get().saveRawFile && bracketEvs == null && doubleExposure == 0 && hdrPossible();
	}

	/** This bracket's frames are fused into one 16-bit file ({@link HdrMerge}) instead of saved one by one. */
	public static boolean wantsHdrMerge() {
		return JbsConfig.get().autoMergeHdr && bracketEvs != null && hdrPossible();
	}

	/** Progress through the sub-frame stack, 0..1 (0 when not stacking). Drives the
	 *  handheld motion-blur sweep in {@link PhotoModeSession#tickShake()}. */
	public static float exposureProgress01() {
		return isLongExposureStacking() && subFrames > 0 ? Math.min(1.0f, (float) stacked / subFrames) : 0.0f;
	}

	/** Which sub-frame the stack is on: the per-frame dither-decorrelation hash key. */
	public static int stackedFrames() {
		return stacked;
	}

	/** True only while the world is stepped on, on a frame that will NOT be grabbed as a
	 *  sample — the one window where a progress readout is safe to show without it
	 *  baking into the accumulated image. */
	public static boolean showProgressThisFrame() {
		return phase == EXPOSING && longExposure && warmupLeft <= 0 && !sampleThisFrame;
	}

	public static float exposureElapsedSeconds() {
		return (float) (exposureProgress01() * exposureSeconds);
	}

	public static float exposureTotalSeconds() {
		return (float) exposureSeconds;
	}

	/** The window's real size while a photo is taken ({@code Window} then answers with the photo's); 0 at other times. */
	public static int savedWindowWidth() {
		return phase != IDLE ? realW : 0;
	}

	public static int savedWindowHeight() {
		return phase != IDLE ? realH : 0;
	}

	/** The window as it was when the photo was asked for: the field of view of every frame of the photo is worked
	 *  out from it, so the photo holds what the bars showed. */
	private static int realW, realH;

	/** The window/framebuffer size the capture renders at. Long exposure is capped smaller. */
	public static int overrideWidth() {
		return renderSize()[0];
	}

	public static int overrideHeight() {
		return renderSize()[1];
	}

	// ---- the size this photo is drawn at, decided once when the shutter is pressed ----
	/** Graphics memory one drawn pixel of the big frame takes, in bytes. MEASURED 2026-12-12 on an RTX 5070 (free
	 *  memory before the photo minus the lowest during it, over the added pixels): plain game 61-62 at every size;
	 *  Iris + Alpha Piscium 608-632 at 2 megapixels, 422 at 9.8. Other packs differ: after each photo the figure
	 *  measured for the pack in use replaces the starting one. */
	static final double BYTES_PER_PIXEL_PACK = 640.0;
	static final double BYTES_PER_PIXEL_PLAIN = 64.0;
	private static double learnedPack = 0.0;
	/** Memory left alone for the rest of the PC (this mod's choice, not a measurement). */
	static final int RESERVE_MB = 1024;
	/** Long-edge cap of every photo (James 2026-12-18: "we really dont need bigger"); before that of shader-pack photos only. */
	public static int MAX_EDGE = 8192;
	/** Where the driver can't say how much is free (not NVIDIA or AMD): the most pixels drawn with a shader pack,
	 *  2560x1708 = about 2.7 GB at the measured 640 bytes a pixel. ESTIMATE: what such a card has free is not known. */
	static final long BLIND_PIXELS_PACK = 2560L * 1708L;

	private static int planW, planH, planSs = 1;
	private static int freeBeforeMb = -1, freeLowMb = -1;

	// ---- tiled photo (spec 7b.4): N x N frames of the framed picture, each drawn with a margin, put together on the
	// graphics card (picture and depth), then blur / lights / look run once over the whole photo ----
	/** Margin drawn round each tile and thrown away, so a shader pack's screen effects have picture to read past the
	 *  tile's edge (the Zelda build overlaps its tiles by 48 px). */
	private static final int TILE_MARGIN = 48;
	private static final int TILING = 4;
	private static final int FINAL = 5;
	private static boolean tiled;
	private static int tN, tIndex, tSettle, tMx, tMy, tBw, tBh;
	private static boolean tCopyNow, tCopied, frozeForShot;
	private static GpuTexture bigColor, bigDepth;
	private static GpuTextureView bigColorView, bigDepthView;
	private static com.mojang.blaze3d.pipeline.TextureTarget bigTarget;
	/** Advanced Settings, Settle Frames: frames waited before a tile is taken (spec 3.8: 0..8, default 2). */
	public static int settleFrames = 2;
	/** Test only: 1 = always one big frame, 2 = always tiles, 3 = tiles with no effects (the bare stitch). */
	public static int testRoute = 0;

	public static boolean tiling() {
		return phase == TILING || phase == FINAL;
	}

	/** While a tiled photo is taken the chain does not run on the game's frames. */
	public static boolean holdsChain() {
		return isLongExposureStacking() || tiling() || (tiled && phase == RESIZING);
	}

	/** What to put in front of the game's projection this frame, or null. */
	public static org.joml.Matrix4f tileMatrix() {
		if (!tiled || phase == IDLE) {
			return null;
		}
		// the game built its projection for the tile's shape (with margins); the whole photo has the frame's shape
		float sx = ((float) planW / planH) / ((float) tBw / tBh);
		org.joml.Matrix4f m = new org.joml.Matrix4f();
		if (phase == TILING && tIndex < tN * tN) {
			int i = tIndex % tN, j = tIndex / tN;   // j counts from the bottom
			float hx = (float) planW / (tN * tBw), hy = (float) planH / (tN * tBh);
			float cx = (2 * i + 1) / (float) tN - 1.0f, cy = (2 * j + 1) / (float) tN - 1.0f;
			m.scale(1.0f / hx, 1.0f / hy, 1.0f).translate(-cx, -cy, 0.0f);
		}
		return m.scale(sx, 1.0f, 1.0f);
	}

	/** Pick the drawn size for the photo about to be taken: one big frame where it fits the free graphics memory,
	 *  else tiles, else a smaller photo. */
	private static void plan(boolean preview) {
		realW = Minecraft.getInstance().getWindow().getWidth();
		realH = Minecraft.getInstance().getWindow().getHeight();
		int[] base = Framing.baseSize();
		int n = doubleExposure != 0 ? 1 : Framing.factor();
		int outW = base[0] * n, outH = base[1] * n;
		boolean pack = ShaderPackCompat.shaderPackActive();
		double bpp = pack ? (learnedPack > 0 ? learnedPack : BYTES_PER_PIXEL_PACK) : BYTES_PER_PIXEL_PLAIN;
		planPack = pack;
		int free = GpuMemory.freeMb();
		freeBeforeMb = free;
		freeLowMb = free;
		double budget = free >= 0 ? Math.max(0, free - RESERVE_MB) * 1048576.0 : -1;
		long most = free >= 0 ? (long) (budget / bpp) : pack ? BLIND_PIXELS_PACK : Long.MAX_VALUE;
		Window win = Minecraft.getInstance().getWindow();
		long live = (long) win.getScreenWidth() * win.getScreenHeight();
		most = Math.max(most, live);   // never below the live view
		int maxEdge = Math.min(GpuMemory.maxTextureSize(), MAX_EDGE);
		if (pack) {
			// With a shader pack: one frame at the size asked for (hotsampling), as James's Realistic Digital Camera
			// does it ("we had it working fine with my camera mod", 2026-12-14): no free-memory cut (the driver pages
			// what doesn't fit), the long edge capped as for every photo (15360 crashed a 12 GB card).
			// No tiles: the pack's own exposure, clouds and frame-to-frame smoothing differ in every tile.
			most = Long.MAX_VALUE;
		}
		tiled = false;
		sizeNote = "";
		int asked = n;
		boolean longExp = preview ? longExposing() : longExposure;
		boolean whole = longExp || (preview ? bracketing() : bracketEvs != null);   // never tiled
		if (longExp) {
			// a long exposure adds up whole frames on the CPU: smaller only when the memory can't hold them
			int edge = Math.max(outW, outH), fits = longExposureEdge(outW, outH);
			if (fits < edge) {
				double k = (double) fits / edge;
				outW = (int) Math.round(outW * k) & ~1;
				outH = (int) Math.round(outH * k) & ~1;
				sizeNote = "Long exposure made " + outW + "x" + outH + ": not enough memory for more";
			}
		}
		boolean oneFrame = (long) outW * outH <= most && Math.max(outW, outH) <= maxEdge;
		if (testRoute == 1) {
			oneFrame = true;
		} else if (testRoute >= 2 && n > 1 && !whole) {
			oneFrame = false;
		}
		boolean canTile = !pack
				&& TileBlit.usable(Mc.colorTexture(Mc.main()));
		if (!oneFrame && n > 1 && !whole && canTile) {
			// tiles: each frame is the screen's size; what must fit is the whole photo's picture, depth and our own
			// passes (the plain game's measured figure covers those)
			long mostBig = free >= 0 ? (long) (budget / BYTES_PER_PIXEL_PLAIN) : Long.MAX_VALUE;
			while (n > 1 && ((long) base[0] * n * base[1] * n > mostBig || Math.max(base[0], base[1]) * n > maxEdge)
					&& testRoute < 2) {
				n--;
			}
			if (n > 1) {
				tiled = true;
				tN = n;
				tBw = base[0];
				tBh = base[1];
				tMx = TILE_MARGIN;
				tMy = Math.max(2, Math.round(TILE_MARGIN * (float) tBh / tBw) & ~1);
				planW = tBw + 2 * tMx;
				planH = tBh + 2 * tMy;
				planSs = 1;
				outW = base[0] * n;
				outH = base[1] * n;
			} else {
				outW = base[0];
				outH = base[1];
			}
			if (n != asked) {
				sizeNote = "Photo Size " + Framing.SIZE_OPTIONS[n - 1] + " used: " + (Math.max(base[0], base[1]) * asked > maxEdge
						? MAX_EDGE + " pixels a side is the most" : "not enough graphics memory for " + Framing.SIZE_OPTIONS[asked - 1]);
			}
		}
		if (!tiled) {
			int w = outW, h = outH;
			if (((long) w * h > most || Math.max(w, h) > maxEdge) && testRoute != 1) {
				double k = Math.min(Math.sqrt((double) most / ((double) w * h)), (double) maxEdge / Math.max(w, h));
				w = Math.max(2, (int) (w * k) & ~1);
				h = Math.max(2, (int) (h * k) & ~1);
				sizeNote = "Photo made " + w + "x" + h + (Math.max(outW, outH) > maxEdge ? ": " + MAX_EDGE + " pixels a side is the most"
						: ": not enough graphics memory for " + outW + "x" + outH);
			}
			planSs = 1;
			planW = w;
			planH = h;
		}
		if (preview) {
			return;
		}
		lastNote = String.format(java.util.Locale.ROOT, "asked %s %dx%d, %s, drawn %dx%d, free %d MB, %s%s",
				Framing.SIZE_OPTIONS[asked - 1], base[0] * asked, base[1] * asked,
				tiled ? tN + "x" + tN + " tiles" : "one frame", planW, planH, free, pack ? "shader pack" : "plain",
				longExposure ? ", long exposure" : bracketEvs != null ? ", bracket" : "");
		PhotoControls.LOGGER.info("[Photo Mode] photo size: {}", lastNote);
	}

	private static String sizeNote = "";
	private static int[] previewSize;
	private static long previewAt;
	private static String previewKey;

	/**
	 * The size the photo will really be saved at, worked out the same way as when the shutter is pressed (shader pack
	 * cap, graphics memory, tiles), for the Photo Size row: James 2026-12-14, "so people dont think theyre taking a
	 * 10,000 pixel photo and end up with 8k". Worked out again when the size, frame or pack changes, and once a second (free memory moves).
	 */
	public static int[] realSize() {
		if (phase != IDLE) {
			return tiled ? new int[] {tBw * tN, tBh * tN} : new int[] {planW, planH};
		}
		long now = System.currentTimeMillis();
		String key = Framing.outputWidth() + "x" + Framing.outputHeight() + " " + ShaderPackCompat.shaderPackActive()
				+ " " + doubleExposure + " " + MAX_EDGE + " " + bracketing() + longExposing();
		if (previewSize == null || now - previewAt > 1000 || !key.equals(previewKey)) {
			previewAt = now;
			previewKey = key;
			try {
				plan(true);   // only fills the plan fields, which nothing reads while no photo is being taken
				previewSize = tiled ? new int[] {tBw * tN, tBh * tN} : new int[] {planW, planH};
			} catch (Throwable t) {
				previewSize = new int[] {Framing.outputWidth(), Framing.outputHeight()};
			}
			tiled = false;
		}
		return previewSize;
	}
	private static final int[][] SIZE_FOR = new int[Framing.SIZE_OPTIONS.length][];
	private static long sizeForAt;
	private static String sizeForKey;

	/**
	 * The size a photo at Photo Size {@code index} (0 = Screen .. 3 = 4x) would really be saved at, for the row's list
	 * (James 2026-12-16: stop at the biggest size, show only the resolution). All four worked out together, once a
	 * second or when the frame / pack changes.
	 */
	public static int[] realSizeFor(int index) {
		long now = System.currentTimeMillis();
		int[] base = Framing.baseSize();
		String key = base[0] + "x" + base[1] + " " + ShaderPackCompat.shaderPackActive() + " " + doubleExposure + " "
				+ MAX_EDGE + " " + bracketing() + longExposing();
		if (phase == IDLE && (SIZE_FOR[0] == null || now - sizeForAt > 1000 || !key.equals(sizeForKey))) {
			sizeForAt = now;
			sizeForKey = key;
			int keep = Framing.getSizeIndex();
			try {
				for (int i = 0; i < SIZE_FOR.length; i++) {
					Framing.rawSizeIndex(i);
					try {
						plan(true);
						SIZE_FOR[i] = tiled ? new int[] {tBw * tN, tBh * tN} : new int[] {planW, planH};
					} catch (Throwable t) {
						SIZE_FOR[i] = new int[] {Framing.outputWidth(), Framing.outputHeight()};
					}
					tiled = false;
				}
			} finally {
				Framing.rawSizeIndex(keep);
			}
		}
		int[] r = SIZE_FOR[Math.max(0, Math.min(SIZE_FOR.length - 1, index))];
		return r != null ? r : new int[] {base[0], base[1]};
	}

	private static boolean planPack = false;

	private static int[] renderSize() {
		if (phase == IDLE) {
			return new int[] {Framing.outputWidth(), Framing.outputHeight()};
		}
		return new int[] {planW, planH};
	}


	/** Downscale applied when grabbing (1 for long exposure — it renders at output size). */
	private static int grabDownscale() {
		return planSs;
	}

	/** Called from the effect-chain hooks once the chain has run at the full capture
	 *  size. */
	public static void markChainReady() {
		if (phase == RESIZING || phase == DEVELOP || (phase == EXPOSING && bracketEvs != null)) {
			chainReady = true;
		}
	}

	/** Called at the HEAD of {@code Minecraft.renderFrame}, before anything — including
	 *  the HUD — renders this frame. Steps the world to the next sub-frame's place in the
	 *  exposure and decides whether this frame's render should be grabbed as the next long-exposure sub-frame, so the
	 *  HUD-suppression mixin and the overlay can hide the progress readout on exactly
	 *  that one frame and never bake it into the accumulated image. */
	public static void beginFrame() {
		sampleThisFrame = false;
		if (menuInTheWay()) {
			return;
		}
		if (phase != IDLE) {
			int now = java.util.Objects.hash(phase, grabQueued, stacked, warmupLeft, waitFrames, packSettled, resizeWaitFrames, bracketIdx, tIndex, tSettle);
			if (now != progress) {
				progress = now;
				progressAt = System.currentTimeMillis();
			} else if (System.currentTimeMillis() - progressAt > STUCK_MS) {
				PhotoControls.LOGGER.error("[Photo Mode] photo stuck in step {} ({} of {} frames), given up", phase, stacked, subFrames);
				cancel("Photo cancelled: nothing happened for " + STUCK_MS / 1000 + " seconds");
				return;
			}
		}
		if (phase != EXPOSING || !longExposure || readbackInFlight
				|| stacked >= subFrames || warmupLeft > 0) {
			return;
		}
		if (waitingForStep) {
			if (PhotoModeSession.isWorldStepping()) {
				return;   // still running the ticks before this sub-frame
			}
			waitingForStep = false;
		} else {
			// the ticks are shared out evenly: each sub-frame's place in the whole, minus what has run already
			int target = (int) Math.round((double) (stacked + 1) * totalExposureTicks / subFrames);
			int stepNow = Math.max(0, target - ticksSteppedSoFar);
			ticksSteppedSoFar = target;
			if (stepNow > 0) {
				PhotoModeSession.stepWorldTicks(stepNow);
				waitingForStep = true;
				return;
			}
		}
		sampleThisFrame = true;
	}

	/** A photo that gets no further is given up after this long (this mod's choice): the world stands still while it is taken. */
	private static final long STUCK_MS = 30_000L;
	private static int progress;
	private static long progressAt;

	/** The pause menu, the chat ...: it would be in the picture, and a paused world never gets to the end of an exposure. */
	private static boolean menuInTheWay() {
		if (phase == IDLE || grabQueued) {
			return false;
		}
		var screen = Mc.screen();
		if (screen == null || screen instanceof SettingsPanelScreen) {
			return false;
		}
		cancel("Photo cancelled: a menu was opened");
		return true;
	}

	/** The finished picture is being read: this photo is as good as saved. */
	public static boolean grabbed() {
		return grabQueued;
	}

	/** Drop the photo being taken and say why; the camera stays up. */
	public static void cancel(String why) {
		if (phase != IDLE) {
			reset();
			Toast.error(why);
		}
	}

	/** Called at the end of {@code renderFrame}. Drives the state machine: wait for the
	 *  resize, run the exposure or the bracket, then grab. */
	public static void tick(RenderTarget mainTarget) {
		if (phase == IDLE || mainTarget == null || menuInTheWay()) {   // (before 26.1 a key opens its menu between beginFrame and here)
			return;
		}
		boolean atSize = mainTarget.width == overrideWidth() && mainTarget.height == overrideHeight();
		if (freeBeforeMb >= 0) {
			int f = GpuMemory.freeMb();
			if (f >= 0 && f < freeLowMb) {
				freeLowMb = f;
			}
		}

		if (phase == RESIZING) {
			if (!atSize) {
				if (resizeWaitFrames++ >= MAX_RESIZE_WAIT_FRAMES) {
					PhotoControls.LOGGER.error(
							"[Photo Mode] capture resize timed out ({}x{} never reached {}x{})",
							mainTarget.width, mainTarget.height, overrideWidth(), overrideHeight());
					announce(Minecraft.getInstance(), "Capture resize timed out — see log");
					reset();
				}
				return;
			}
			if (tiled) {
				// the first tile waits a little longer (spec 7b.4: 4 frames before the first)
				phase = TILING;
				tIndex = 0;
				tSettle = perTileSettle() + 4;
				tCopyNow = false;
				tCopied = false;
				Toast.show("Shooting tile 1/" + tN * tN + " (" + tBw * tN + "x" + tBh * tN + ")");
				return;
			}
			if (packNeedsSettle && (longExposure || bracketEvs != null)) {
				Toast.show("Developing...");
				packNeedsSettle = false;   // the warm-up does it
			}
			if (bracketEvs != null) {
				bracketBiasEv = bracketEvs[0];
				chainReady = false;
				waitFrames = 0;
				if (wantsHdrMerge()) {
					HdrMerge.begin(mainTarget.width, mainTarget.height, bracketEvs.length);
				}
				phase = EXPOSING;
				return;
			}
			if (!longExposure) {
				grabIfReady(mainTarget);
				return;
			}
			try {
				STACK.begin(mainTarget.width, mainTarget.height);
			} catch (OutOfMemoryError e) {   // the game's own memory (the launcher's setting), not the graphics card's
				PhotoControls.LOGGER.error("[Photo Mode] long exposure of {}x{}", mainTarget.width, mainTarget.height, e);
				cancel(NO_MEMORY);
				return;
			}
			phase = EXPOSING;
			return;
		}

		if (phase == EXPOSING && bracketEvs != null) {
			if (atSize && !readbackInFlight) {
				tickBracket(mainTarget);
			}
			return;
		}

		if (phase == EXPOSING) {
			if (!atSize) {
				return;
			}
			if (warmupLeft > 0) {
				warmupLeft--;
				return;
			}
			if (readbackInFlight) {
				return;
			}
			if (stacked < subFrames) {
				if (!sampleThisFrame) {
					return; // the world is still stepping to this sub-frame, see beginFrame()
				}
				readbackInFlight = true;
				String shot = shotStem;
				try {
					Mc.screenshot(mainTarget, 1, image -> {
						if (phase != EXPOSING || shot != shotStem) {   // that photo was dropped meanwhile
							image.close();
							return;
						}
						try (image) {
							STACK.add(image);
						} catch (Throwable t) {
							PhotoControls.LOGGER.warn(
									"[Photo Mode] stack add failed: {}", t.toString());
						} finally {
							stacked++;
							readbackInFlight = false;
						}
					});
				} catch (Throwable t) {
					readbackInFlight = false;
					PhotoControls.LOGGER.warn(
							"[Photo Mode] stack readback failed: {}", t.toString());
					stacked = subFrames; // bail to develop
				}
				return;
			}
			// stacking done -> develop the averaged image, then grab it like a normal shot.
			if (developStack(mainTarget.width, mainTarget.height)) {
				phase = DEVELOP;
			}
			return;
		}

		if (phase == DEVELOP) {
			grabIfReady(mainTarget);
		}
		if (phase == TILING && atSize) {
			if (tCopied) {
				tCopied = false;
				tIndex++;
				tSettle = perTileSettle();
				if (tIndex >= tN * tN) {
					phase = FINAL;
				} else {
					Toast.show("Shooting tile " + (tIndex + 1) + "/" + tN * tN);
				}
			} else if (tSettle > 0) {
				tSettle--;
			} else {
				tCopyNow = true;   // the next frame is this tile, settled: its hook copies it
			}
		}
	}

	/** Spec 7b.4: 8 frames a tile; the plain game has nothing that builds up over frames, so the Settle Frames
	 *  setting alone there. */
	private static int perTileSettle() {
		return planPack ? Math.max(packSettleFrames, settleFrames) : settleFrames;
	}

	/** From the frame hooks, with this frame's finished picture and depth: put the tile in its place. */
	public static void copyTile(GpuTexture color, GpuTexture depth) {
		if (phase != TILING || !tCopyNow || color == null || depth == null
				|| color.getWidth(0) != planW || color.getHeight(0) != planH
				|| depth.getWidth(0) != planW || depth.getHeight(0) != planH) {
			return;
		}
		try {
			int outW = tBw * tN, outH = tBh * tN;
			if (bigColor == null) {
				var dev = RenderSystem.getDevice();
				bigColor = Mc.edges(dev.createTexture("realcamera tiled picture",
						GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING, color.getFormat(), outW, outH, 1, 1));
				bigDepth = Mc.edges(dev.createTexture("realcamera tiled depth",
						GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, depth.getFormat(), outW, outH, 1, 1));
			}
			int i = tIndex % tN, j = tIndex / tN;
			TileBlit.copy(color, bigColor, tMx, tMy, i * tBw, j * tBh, tBw, tBh);
			TileBlit.copy(depth, bigDepth, tMx, tMy, i * tBw, j * tBh, tBw, tBh);
			tCopyNow = false;
			tCopied = true;
		} catch (Throwable t) {
			PhotoControls.LOGGER.error("[Photo Mode] tiled photo: tile copy failed", t);
			Toast.show("Not enough memory for a tiled photo that big");
			reset();
		}
	}

	public static boolean wantsFinal() {
		return phase == FINAL && !grabQueued;
	}

	/** After the last tile: blur, lights and the look run once over the whole photo, then it is saved. */
	public static void runFinal(PostChain chain) {
		if (!wantsFinal() || bigColor == null) {
			return;
		}
		grabQueued = true;
		int outW = tBw * tN, outH = tBh * tN;
		try {
			var dev = RenderSystem.getDevice();
			bigColorView = dev.createTextureView(bigColor);
			bigDepthView = dev.createTextureView(bigDepth);
			bigTarget = Mc.target("realcamera tiled photo", outW, outH, true);
			dev.createCommandEncoder().copyTextureToTexture(bigColor, Mc.colorTexture(bigTarget), 0, 0, 0, 0, 0, outW, outH);
			boolean sixteen = Photo16.isOurs(chain) && testRoute != 3;
			if (chain != null && testRoute != 3) {
				FilterSession.pushParams(chain);
				FilterSession.setColorViewOverride(bigColorView);
				FilterSession.setDepthViewOverride(bigDepthView);
				try {
					if (sixteen) {
						Photo16.process(chain, bigTarget, com.mojang.blaze3d.resource.GraphicsResourceAllocator.UNPOOLED);
					} else {
						chain.process(bigTarget, com.mojang.blaze3d.resource.GraphicsResourceAllocator.UNPOOLED);
					}
				} finally {
					FilterSession.setColorViewOverride(null);
					FilterSession.setDepthViewOverride(null);
				}
			}
			noteMemory(outW, outH);
			Toast.show("Tiled photo " + outW + "x" + outH + " captured, saving...");
			String note = sizeNote;
			if (sixteen && Photo16.ready(outW, outH)) {
				Photo16.read(rgb -> {
					finishCapture();
					save16(rgb, outW, outH, "", note, "tiled" + tN + "x" + tN);
				});
				return;
			}
			Mc.screenshot(bigTarget, 1, image -> {
				finishCapture();
				save(image, outW, outH, "", note, "tiled" + tN + "x" + tN);
			});
		} catch (Throwable t) {
			PhotoControls.LOGGER.error("[Photo Mode] tiled photo failed", t);
			Toast.show("Tiled photo failed (see the log)");
			reset();
		}
	}

	private static void closeBig() {
		for (AutoCloseable c : new AutoCloseable[] {bigColorView, bigDepthView, bigColor, bigDepth}) {
			try {
				if (c != null) {
					c.close();
				}
			} catch (Throwable ignored) {
			}
		}
		if (bigTarget != null) {
			try {
				bigTarget.destroyBuffers();
			} catch (Throwable ignored) {
			}
		}
		bigColorView = null;
		bigDepthView = null;
		bigColor = null;
		bigDepth = null;
		bigTarget = null;
		tiled = false;
	}

	/** The photo is done or dropped: time runs again, unless Freeze Time holds it. */
	private static void releaseWorld() {
		if (frozeForShot) {
			frozeForShot = false;
			Freeze.releaseAfterShot();
		}
		bracketEvs = null;
		bracketBiasEv = 0.0f;
	}

	private static void noteMemory(int w, int h) {
		if (freeBeforeMb < 0) {
			return;
		}
		int f = GpuMemory.freeMb();
		freeLowMb = f >= 0 ? Math.min(freeLowMb, f) : freeLowMb;
		long extra = (long) w * h - (long) realW * realH;
		double measured = extra > 0 ? (freeBeforeMb - freeLowMb) * 1048576.0 / extra : 0.0;
		if (planPack && !tiled && extra > 1_000_000L && measured > 32.0) {
			learnedPack = Math.min(measured, 4096.0);
		}
		lastNote += String.format(java.util.Locale.ROOT, "; lowest free %d MB = %.0f bytes a pixel", freeLowMb, measured);
		PhotoControls.LOGGER.info("[Photo Mode] photo memory: {}", lastNote);
	}

	/** False: it could not be put together, and the photo is dropped (it would be one sharp frame, not the exposure). */
	private static boolean developStack(int w, int h) {
		try {
			lastStackFrames = STACK.frames();
			NativeImage stackedImage = STACK.finish();
			if (stackTex == null || stackTex.getWidth(0) != w || stackTex.getHeight(0) != h) {
				closeStackTex();
				stackTex = Mc.texture("realcamera long-exposure",
						GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, w, h);
			}
			Mc.upload(stackTex, stackedImage);
			stackedImage.close();
			stackView = RenderSystem.getDevice().createTextureView(stackTex);
			FilterSession.setColorViewOverride(stackView);
			chainReady = false;
			waitFrames = 0;
			return true;
		} catch (Throwable t) {
			PhotoControls.LOGGER.error(
					"[Photo Mode] developing the exposure stack failed", t);
			cancel(t instanceof OutOfMemoryError ? NO_MEMORY : "The long exposure could not be put together: no photo saved");
			return false;
		}
	}

	/** One step of a bracket: the next frame's exposure, a few frames for the chain to show it, then the grab. */
	private static void tickBracket(RenderTarget mainTarget) {
		int total = bracketEvs.length;
		if (bracketIdx >= total) {
			boolean merged = wantsHdrMerge();
			String note = sizeNote;
			String size = mainTarget.width + "x" + mainTarget.height;
			finishCapture();
			announce(Minecraft.getInstance(), !note.isEmpty() ? note
					: merged ? "Merging " + total + " bracket frames..." : "Saved " + total + " bracket frames  " + size);
			return;
		}
		if (bracketBiasEv != bracketEvs[bracketIdx]) {
			bracketBiasEv = bracketEvs[bracketIdx];
			warmupLeft = 3;       // let the effect chain re-render at the new exposure
			chainReady = false;   // and re-confirm a full-res, settled pass before grabbing
			waitFrames = 0;
			return;
		}
		if (warmupLeft > 0) {
			warmupLeft--;
			return;
		}
		if (!chainReady && waitFrames++ < MAX_WAIT_FRAMES) {
			return;
		}
		float ev = bracketEvs[bracketIdx];
		int frameNo = ++bracketIdx;
		if (wantsHdrMerge()) {
			boolean last = frameNo == total;
			File hdrFile = new File(shotDir(), shotStem + "_HDR.png");
			PngWriter.Exif exif = exif(0.0f);
			// Runs on the render thread (see HdrCapture.readForMerge); addFrame and finishAsync only hand over to
			// HdrMerge's own thread, so this order holds there too.
			HdrCapture.readForMerge(last, (w, h, raw) -> {
				HdrMerge.addFrame(w, h, raw);
				if (last) {
					hdrFile.getParentFile().mkdirs();
					noted(hdrFile);
					HdrMerge.finishAsync(hdrFile, exif, () -> {
						saved(hdrFile);
						Minecraft mc = Minecraft.getInstance();
						mc.execute(() -> announce(mc, savedText(hdrFile)));
					});
				}
			});
			return;   // the merged file takes the place of the separate ones
		}
		readbackInFlight = true;
		// JPEG, not PNG: Lightroom's Photo Merge > HDR takes JPEG with EXIF, as real cameras write a bracket, and reads
		// the frames' order from the exposure bias
		File file = new File(shotDir(), shotStem + "_BRACKET_" + frameNo + "of" + total + "_"
				+ String.format(java.util.Locale.ROOT, "%+.1fEV", ev).replace("+0.0EV", "0.0EV") + ".jpg");
		PngWriter.Exif exif = exif(ev);
		try {
			Mc.screenshot(mainTarget, 1, image -> {
				readbackInFlight = false;
				Runnable failed = noted(file);
				Util.ioPool().execute(() -> {
					try (image) {
						file.getParentFile().mkdirs();
						PngWriter.writeJpeg(file, image, exif, 0.95f);
						saved(file);
					} catch (Throwable e) {   // also out of memory: the name must come off the card
						PhotoControls.LOGGER.error("[Photo Mode] failed to save bracket frame", e);
						failed.run();
					}
				});
			});
		} catch (Throwable t) {
			readbackInFlight = false;
			PhotoControls.LOGGER.warn("[Photo Mode] bracket frame readback failed: {}", t.toString());
		}
	}

	private static PngWriter.Exif exif(float evBias) {
		return new PngWriter.Exif(FilterSession.getShutterSeconds(), FilterSession.getAperture(), FilterSession.getIso(),
				FilterSession.getExposureComp() + evBias, System.currentTimeMillis());
	}

	/** Photos of a camera with a memory card stay on the card until the editing station saves them to the PC. */
	private static File shotDir() {
		return cardWriter != null ? com.itsthejimjam.realcamera.client.print.CardFiles.dir() : saveDir();
	}

	private static String savedText(File file) {
		return (cardWriter != null ? "On the memory card: " : "Saved ") + file.getName();
	}

	/** Photo files still being written. */
	private static final java.util.Set<File> WRITING = java.util.concurrent.ConcurrentHashMap.newKeySet();

	/** Not on the game's thread: wait until this photo is wholly on the disk (at most a minute). */
	public static void awaitWritten(File file) {
		for (int n = 0; n < 1200 && WRITING.contains(file); n++) {
			try {
				Thread.sleep(50L);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	/**
	 * A photo is about to be written: its name goes on the card at once, while the camera that took it is still there. (Up to
	 * 1.1.1 only when it was written: the world left or another camera raised in those seconds lost it.) Returns what to do if
	 * the writing fails.
	 */
	private static Runnable noted(File file) {
		WRITING.add(file);
		var writer = cardWriter;
		var eraser = cardEraser;
		if (writer != null) {
			toWorld(() -> ClientPlayNetworking.send(writer.apply(file.getName())));
		}
		return () -> {
			WRITING.remove(file);
			if (eraser != null) {
				toWorld(() -> ClientPlayNetworking.send(eraser.apply(file.getName())));
			}
		};
	}

	private static void toWorld(Runnable send) {
		Minecraft.getInstance().execute(() -> {
			if (Minecraft.getInstance().getConnection() != null) {
				send.run();
			}
		});
	}

	private static void saved(File file) {
		WRITING.remove(file);
		lastSaved = file;
		savedCount++;
	}

	/** Long edge a long exposure of {@code w x h} can have: all of it when the Java heap has room for the stack
	 *  ({@link ExposureStack#BYTES_PER_PIXEL} a pixel, and headroom for the game), otherwise stepped down by quarters
	 *  to no less than {@link LongExposure#MIN_EDGE}. */
	private static int longExposureEdge(int w, int h) {
		Runtime rt = Runtime.getRuntime();
		long budget = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory()) - 512L * 1024 * 1024;
		int full = Math.max(w, h);
		int edge = full;
		while (edge > LongExposure.MIN_EDGE) {
			double s = (double) edge / full;
			if ((long) (w * s) * (long) (h * s) * ExposureStack.BYTES_PER_PIXEL <= budget) {
				break;
			}
			edge = Math.max(LongExposure.MIN_EDGE, edge * 3 / 4);
		}
		return edge;
	}

	private static void grabIfReady(RenderTarget mainTarget) {
		if (grabQueued) {
			return;
		}
		if (mainTarget.width != overrideWidth() || mainTarget.height != overrideHeight()) {
			return;
		}
		if (!chainReady && waitFrames++ < MAX_WAIT_FRAMES) {
			return;
		}
		if (!chainReady) {
			PhotoControls.LOGGER.warn(
					"[Photo Mode] capturing without a confirmed effect-chain pass");
		}
		if (packNeedsSettle && packSettled < packSettleFrames) {
			if (packSettled == 0) {
				Toast.show("Developing...");
			}
			packSettled++;
			return;
		}

		grabQueued = true;
		noteMemory(mainTarget.width, mainTarget.height);
		String note = sizeNote;
		int ss = grabDownscale();
		int outW = mainTarget.width / ss;
		int outH = mainTarget.height / ss;
		String modeNote = longExposure ? "  (long exposure · " + lastStackFrames + " frames)" : "";
		String tag = String.format(java.util.Locale.ROOT, "f%d_%ss_iso%d", Math.round(FilterSession.getAperture() * 10.0f),
				FilterSession.getShutterLabel().replace('/', '-').replace("\"", ""), FilterSession.getIso());
		File rawFile = wantsRawFile() ? new File(shotDir(), shotStem + "_" + tag + "_RAW.png") : null;
		PngWriter.Exif exif = exif(0.0f);
		String shot = shotStem;

		if (ss == 1 && Photo16.on() && doubleExposure == 0 && Photo16.ready(mainTarget.width, mainTarget.height)) {
			Photo16.read(rgb -> {
				if (shot != shotStem) {
					return;   // the camera went down and another photo has begun
				}
				finishCapture();
				saveRaw(rawFile, exif);
				save16(rgb, outW, outH, modeNote, note, tag);
			});
			return;
		}
		Mc.screenshot(mainTarget, ss, image -> {
			if (shot != shotStem) {
				image.close();
				return;
			}
			finishCapture();
			saveRaw(rawFile, exif);
			save(image, outW, outH, modeNote, note, tag);
		});
	}

	/** The RAW file beside the photo (null: none). It lets go of its own buffers once they are read. */
	private static void saveRaw(File file, PngWriter.Exif exif) {
		if (file == null) {
			return;
		}
		try {
			file.getParentFile().mkdirs();
			HdrCapture.readAndSave(file, exif);
		} catch (Exception e) {
			PhotoControls.LOGGER.error("[Photo Mode] RAW file capture failed", e);
		}
	}

	// ---- double exposure (spec 7b.3): the first photo is kept, the second is blended with it and saved ----
	/** 0 off, 1 waiting for the first photo, 2 waiting for the second. */
	private static int doubleExposure = 0;
	/** Test switch: a folder to write the two shots of a double exposure to, before the blend (null = off). */
	public static File doublePartsDir;
	private static NativeImage firstExposure;
	public static final String[] BLEND_OPTIONS = {"Even", "Screen", "Lighten", "Darken"};
	public static int doubleBlend = 0;
	/** Second shot's share = (index + 1) x 10 %. */
	public static int doubleBalance = 4;

	public static boolean doubleOn() {
		return doubleExposure != 0;
	}

	public static String doubleLabel() {
		return doubleExposure == 0 ? "Off" : doubleExposure == 1 ? "First shot" : "Second shot";
	}

	public static void toggleDouble() {
		if (doubleExposure != 0) {
			doubleOff();
		} else {
			doubleExposure = 1;
			Toast.show("Double exposure: take two photos at screen size");
		}
	}

	public static void doubleOff() {
		doubleExposure = 0;
		DoubleGhost.clear();
		if (firstExposure != null) {
			firstExposure.close();
			firstExposure = null;
		}
	}

	private static double lin(int c) {
		double v = c / 255.0;
		return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	private static int srgb(double v) {
		v = Math.max(0.0, Math.min(1.0, v));
		return (int) Math.round((v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 1.0 / 2.4) - 0.055) * 255.0);
	}

	/**
	 * Blend the second photo into the first, in place of the second: the Zelda build's Accumulator::Blend
	 * (core\src\logic\Shutter.cpp). Even = a mix by the second shot's share in linear light; Screen / Lighten /
	 * Darken work on the display values with the second shot scaled by twice its share (50 % = the plain blend).
	 */
	private static void blend(NativeImage first, NativeImage second) {
		float share = Math.max(0.0f, Math.min(1.0f, (doubleBalance + 1) / 10.0f));
		float k = share * 2.0f;
		double[] lut = new double[256];
		for (int i = 0; i < 256; i++) {
			lut[i] = lin(i);
		}
		for (int y = 0; y < second.getHeight(); y++) {
			for (int x = 0; x < second.getWidth(); x++) {
				int pa = Mc.pixel(first, x, y), pb = Mc.pixel(second, x, y);
				int out = 0xFF000000;
				for (int sh = 0; sh <= 16; sh += 8) {
					out |= blendChannel((pa >> sh) & 0xFF, (pb >> sh) & 0xFF, lut, share, k) << sh;
				}
				Mc.setPixel(second, x, y, out);
			}
		}
	}

	private static int blendChannel(int ca, int cb, double[] lut, float share, float k) {
		if (doubleBlend <= 0) {
			return srgb(lut[ca] * (1.0 - share) + lut[cb] * share);
		}
		float a = ca / 255.0f, b = cb / 255.0f, o;
		if (doubleBlend == 1) {
			o = 1.0f - (1.0f - a) * (1.0f - Math.min(1.0f, b * k));
		} else if (doubleBlend == 2) {
			o = Math.max(a, Math.min(1.0f, b * k));
		} else {
			o = Math.min(a, Math.max(0.0f, Math.min(1.0f, 1.0f - (1.0f - b) * k)));
		}
		return Math.round(Math.max(0.0f, Math.min(1.0f, o)) * 255.0f);
	}

	/** Test: each blend at 30 % and 50 % for the channel pairs (40, 200), (200, 40), (128, 128). */
	public static String testBlendText() {
		double[] lut = new double[256];
		for (int i = 0; i < 256; i++) {
			lut[i] = lin(i);
		}
		int keep = doubleBlend;
		StringBuilder sb = new StringBuilder();
		for (int m = 0; m < 4; m++) {
			doubleBlend = m;
			sb.append(BLEND_OPTIONS[m]).append(':');
			for (float share : new float[] {0.3f, 0.5f}) {
				for (int[] p : new int[][] {{40, 200}, {200, 40}, {128, 128}}) {
					sb.append(' ').append(blendChannel(p[0], p[1], lut, share, share * 2.0f));
				}
			}
			sb.append("  ");
		}
		doubleBlend = keep;
		return sb.toString().trim();
	}

	// ---- where photos go (Shot tab, Save To) ----
	private static File saveDir;

	public static File saveDir() {
		if (saveDir == null) {
			String s = JbsConfig.photoDir();
			saveDir = s == null || s.isEmpty() ? defaultDir() : new File(s);
		}
		return saveDir;
	}

	public static File defaultDir() {
		return new File(Minecraft.getInstance().gameDirectory, "screenshots");   // James 2026-12-17; "photos" before
	}

	public static void setSaveDir(File dir) {
		saveDir = dir == null ? defaultDir() : dir;
		JbsConfig.setPhotoDir(dir == null ? "" : dir.getAbsolutePath());
		Toast.show("Photos go to " + saveDir.getAbsolutePath());
	}

	/** Write the photo on the game's file thread and say so. */
	private static void save(NativeImage image, int outW, int outH, String modeNote, String note, String tag) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (doubleExposure == 1) {
				firstExposure = image;
				doubleExposure = 2;
				mc.execute(() -> {
					if (firstExposure == image) {
						DoubleGhost.set(image);   // shown over the view until the second shot
					}
					announce(mc, "First exposure kept. Line up the second photo.");
				});
				return;
			}
			boolean second = doubleExposure == 2 && firstExposure != null;
			if (second && (firstExposure.getWidth() != image.getWidth() || firstExposure.getHeight() != image.getHeight())) {
				image.close();
				mc.execute(() -> announce(mc, "Use the first exposure's aspect and render size, or cancel Double Exposure"));
				return;
			}
			NativeImage first = second ? firstExposure : null;
			if (second) {
				firstExposure = null;
				doubleExposure = 0;
				mc.execute(DoubleGhost::clear);
			}
			File dir = shotDir();
			// the time stamp is to the second: a second photo in the same second gets _2, _3 ...
			String stamp = shotStem + "_" + (second ? "double" : tag);
			File named = new File(dir, stamp + ".png");
			for (int n = 2; named.exists(); n++) {
				named = new File(dir, stamp + "_" + n + ".png");
			}
			File file = named;
			Runnable failed = noted(file);
			String done = savedText(file);
			Util.ioPool().execute(() -> {
				try (image) {
					if (first != null) {
						try (first) {
							if (doublePartsDir != null) {
								first.writeToFile(new File(doublePartsDir, "dx_part1.png"));
								image.writeToFile(new File(doublePartsDir, "dx_part2.png"));
							}
							blend(first, image);
						}
					}
					dir.mkdirs();
					image.writeToFile(file);
					saved(file);
					mc.execute(() -> announce(mc, note.isEmpty() ? done + modeNote : note));
				} catch (Throwable e) {   // also out of memory: the name must come off the card
					PhotoControls.LOGGER.error("[Photo Mode] failed to save photo", e);
					failed.run();
					mc.execute(() -> announce(mc, "Saving failed: " + file.getName()));
				}
			});
		} catch (Exception e) {
			PhotoControls.LOGGER.error("[Photo Mode] capture failed", e);
			image.close();
		}
	}

	/** Photo names : {@code <game>_YYYYMMDD_HHMMSS}; the tag follows. */
	private static String newStem() {
		return "Minecraft_" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
	}

	/** A 16-bit photo (RGB, 16 bits a channel, big-endian rows top first): named as save() does, written on the
	 *  game's file thread. */
	private static void save16(byte[] rgb, int w, int h, String modeNote, String note, String tag) {
		Minecraft mc = Minecraft.getInstance();
		if (rgb == null) {
			announce(mc, "Saving failed: the 16-bit photo could not be read (try PNG 8-bit)");
			return;
		}
		File dir = shotDir();
		String stamp = shotStem + "_" + tag;
		File named = new File(dir, stamp + ".png");
		for (int n = 2; named.exists(); n++) {
			named = new File(dir, stamp + "_" + n + ".png");
		}
		File file = named;
		Runnable failed = noted(file);
		String done = savedText(file);
		Util.ioPool().execute(() -> {
			try {
				dir.mkdirs();
				Photo16.writePng(file, rgb, w, h);
				saved(file);
				mc.execute(() -> announce(mc, note.isEmpty() ? done + modeNote : note));
			} catch (Throwable e) {
				PhotoControls.LOGGER.error("[Photo Mode] failed to save photo", e);
				failed.run();
				mc.execute(() -> announce(mc, "Saving failed: " + file.getName()));
			}
		});
	}

	/** Runs in the screenshot callback: tear the capture state down. */
	private static void finishCapture() {
		Photo16.free();
		closeBig();
		releaseWorld();
		FilterSession.setColorViewOverride(null);
		closeStackView();
		closeStackTex();
		STACK.reset();
		phase = IDLE;
		grabQueued = false;
		longExposure = false;
	}

	public static void reset() {
		closeBig();
		releaseWorld();
		HdrCapture.release();
		FilterSession.setColorViewOverride(null);
		closeStackView();
		closeStackTex();
		STACK.reset();
		phase = IDLE;
		grabQueued = false;
		chainReady = false;
		waitFrames = 0;
		resizeWaitFrames = 0;
		stacked = 0;
		readbackInFlight = false;
		sampleThisFrame = false;
		waitingForStep = false;
		longExposure = false;
	}

	private static void closeStackView() {
		if (stackView != null) {
			try {
				stackView.close();
			} catch (Throwable ignored) {
			}
			stackView = null;
		}
	}

	private static void closeStackTex() {
		if (stackTex != null) {
			try {
				stackTex.close();
			} catch (Throwable ignored) {
			}
			stackTex = null;
		}
	}

	private static void announce(Minecraft mc, String text) {
		Toast.show(text);   // photo mode's own notice line, not the game's action bar
	}
}
