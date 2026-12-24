package com.itsthejimjam.realcamera.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Live histogram + reflected-light meter for the viewfinder. Every so often it reads the
 * finished frame back from the GPU, bins it on the CPU, and caches the result for
 * {@link SettingsOverlay} to draw. The meter's error-in-stops drives the P/A/S auto
 * exposure ({@link FilterSession#driveAutoExposure()}).
 */
public final class Histogram {
	private static final int BINS = 128;
	/** Readback cadence, in frames. A few updates a second is plenty for a live graph. */
	private static final int SAMPLE_EVERY_FRAMES = 12;
	private static final int PIXEL_STRIDE = 4;

	private static final int[] R = new int[BINS];
	private static final int[] G = new int[BINS];
	private static final int[] B = new int[BINS];
	private static final int[] L = new int[BINS];
	private static int maxRgb = 1;
	private static int maxLum = 1;
	private static boolean hasData = false;

	/** Center-weighted mean display luma (0..1) of the last sampled frame, for the meter. */
	private static volatile float meanLuma = 0.45f;
	private static volatile boolean meterHasData = false;
	/** Display luma we call a "correct" exposure — the meter reads 0 here. */
	private static final float METER_TARGET = 0.45f;

	private static int frame = 0;
	private static volatile boolean busy = false;
	/** Counts the steps auto exposure took; a reading belongs to the step its frame was drawn with. */
	private static volatile int step = 0;
	private static volatile int readingOf = -1;

	private Histogram() {
	}

	private static int clamp(int v, int lo, int hi) {
		return v < lo ? lo : (v > hi ? hi : v);
	}

	public static void clear() {
		hasData = false;
		meterHasData = false;
		readingOf = -1;
		if (readBuffer != null && !busy) {   // photo mode closed: the buffer goes (a reading under way keeps it)
			readBuffer.close();
			readBuffer = null;
		}
	}

	/** Reset the sample cadence when the filter is re-enabled. */
	public static void resetCadence() {
		frame = 0;
	}

	/** Exposure error in stops from the active metering pattern: negative = the framed
	 *  scene renders dark with the current settings, positive = bright. 0 until the first
	 *  sample lands. */
	public static float meterStops() {
		return meterHasData
				? (float) (Math.log(Math.max(meanLuma, 1.0e-3f) / METER_TARGET) / Math.log(2.0))
				: 0.0f;
	}

	/** True once a frame drawn with the current exposure has been metered — the auto-exposure driver waits for this. */
	public static boolean meterReady() {
		return meterHasData && readingOf == step;
	}

	/** Auto exposure changed a dial: the next reading has to come from a frame that shows it (using one reading twice
	 *  overshoots, and the exposure swings back and forth). */
	public static void stepped() {
		step++;
		frame = 0;
	}

	/** Called at the end of the frame while the filter is active and not capturing. */
	public static void maybeSample(RenderTarget target) {
		// Sample when the histogram or meter is shown, and always when an auto mode /
		// Auto ISO needs a fresh reading to drive.
		boolean needed = FilterSession.histogramOn() || FilterSession.meterOn()
				|| FilterSession.shootModeIndex() != 3 || FilterSession.isoAuto();
		if (target == null || busy || PhotoCapture.wantsBigFrame() || !needed) {
			return;
		}
		if (frame++ % SAMPLE_EVERY_FRAMES != 0) {
			return;
		}
		busy = true;
		int of = step;
		long t0 = System.nanoTime();
		// Only the sampled pixels are looked at, straight in the copied bytes: no picture of the whole frame is made
		// (until 2026-12-18 a full-size NativeImage was filled pixel by pixel at every reading: ~18 ms at 3840x1606,
		// 4 times a second, the camera stutter James saw on 1.18.2 .. 1.21.4). One buffer is kept between readings.
		int w = target.width, h = target.height;
		if (testOldWay) {
			oldWay(target, of, t0);
			return;
		}
		// before 1.21.5 the graphics card first makes the picture smaller: just the sampled pixels come over
		//? if >=1.21.5
		int by = 1;
		//? if <1.21.5
		/*int by = Math.min(w, h) >= PIXEL_STRIDE ? PIXEL_STRIDE : 1;*/
		int rw = w / by, rh = h / by;
		long size = (long) rw * rh * 4;   // the game's own screenshot takes the main picture as 4 bytes a pixel too
		try {
			if (readBuffer == null || readBuffer.isClosed() || readSize != size) {
				if (readBuffer != null) {
					readBuffer.close();
				}
				readBuffer = Mc.buffer(() -> "realcamera histogram read", GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, size);
				readSize = size;
			}
			GpuBuffer buffer = readBuffer;
			Runnable done = () -> {
				long c0 = System.nanoTime();
				try {
					if (!buffer.isClosed()) {
						Mc.read(buffer, data -> {
							java.nio.ByteBuffer d = data.duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN);
							// bytes R, G, B, A; the GPU's rows run bottom up
							compute(w, h, (x, y) -> {
								int v = d.getInt((Math.min(x / by, rw - 1) + Math.min((h - 1 - y) / by, rh - 1) * rw) * 4);
								return (v & 0xFF) << 16 | v & 0xFF00 | (v >> 16) & 0xFF;
							});
						});
						readingOf = of;
					}
					testComputeNs += System.nanoTime() - c0;
				} catch (Throwable t) {
					PhotoControls.LOGGER.warn("[Photo Mode] histogram compute failed: {}", t.toString());
				} finally {
					busy = false;
				}
			};
			//? if >=1.21.5
			Mc.copyToBuffer(Mc.colorTexture(target), buffer, done);
			//? if <1.21.5
			/*com.mojang.blaze3d.textures.CommandEncoder.copySmall(Mc.colorTexture(target), by, buffer, done);*/
		} catch (Throwable t) {
			busy = false;
		}
		testSamples++;
		testCallNs += System.nanoTime() - t0;
	}

	/** Test (PM_STUTTER): readings started, time inside the call that starts one (with the picture read at once before
	 *  1.21.5) and time spent working the picture out. */
	public static volatile int testSamples;
	public static volatile long testCallNs, testComputeNs;
	/** Test (PM_STUTTER): read as before 2026-12-18 (a full-size picture of the frame), to compare. */
	public static volatile boolean testOldWay;

	private static void oldWay(RenderTarget target, int of, long t0) {
		try {
			Mc.screenshot(target, 1, image -> {
				long c0 = System.nanoTime();
				try {
					compute(image.getWidth(), image.getHeight(), (x, y) -> Mc.pixel(image, x, y));
					readingOf = of;
				} catch (Throwable t) {
					PhotoControls.LOGGER.warn("[Photo Mode] histogram compute failed: {}", t.toString());
				} finally {
					image.close();
					busy = false;
				}
				testComputeNs += System.nanoTime() - c0;
			});
		} catch (Throwable t) {
			busy = false;
		}
		testSamples++;
		testCallNs += System.nanoTime() - t0;
	}

	private static GpuBuffer readBuffer;
	private static long readSize;

	/** A pixel of the frame, top row first: 0xRRGGBB. */
	private interface Pixels {
		int at(int x, int y);
	}

	private static void compute(int w, int h, Pixels image) {
		int[] nr = new int[BINS];
		int[] ng = new int[BINS];
		int[] nb = new int[BINS];
		int[] nl = new int[BINS];
		// Meter inside the framing crop — the letterbox bars aren't part of the shot.
		int[] crop = Framing.cropRect(w, h);
		int mx0 = crop[0];
		int my0 = crop[1];
		int mx1 = crop[0] + crop[2];
		int my1 = crop[1] + crop[3];
		int mcx = (mx0 + mx1) / 2;
		int mcy = (my0 + my1) / 2;
		// Metering pattern: 0 matrix (flat), 1 centre-weighted, 2 spot at the focus point.
		int meter = FilterSession.meteringMode();
		int spotCx = clamp(Math.round(FilterSession.getFocusU() * w), mx0, mx1 - 1);
		int spotCy = clamp(Math.round((1.0f - FilterSession.getFocusV()) * h), my0, my1 - 1);
		double spotR2 = Math.pow(Math.max(crop[2], crop[3]) * 0.06, 2.0);
		double lumaWeighted = 0.0;
		double weightTotal = 0.0;
		for (int y = 0; y < h; y += PIXEL_STRIDE) {
			for (int x = 0; x < w; x += PIXEL_STRIDE) {
				int p = image.at(x, y);
				int r = (p >> 16) & 0xFF;
				int g = (p >> 8) & 0xFF;
				int b = p & 0xFF;
				nr[r * BINS / 256]++;
				ng[g * BINS / 256]++;
				nb[b * BINS / 256]++;
				int lum = Math.min((r * 77 + g * 150 + b * 29) >> 8, 255);
				nl[lum * BINS / 256]++;
				if (x < mx0 || x >= mx1 || y < my0 || y >= my1) {
					continue;
				}
				double wgt;
				if (meter == 2) {
					double dx = x - spotCx;
					double dy = y - spotCy;
					if (dx * dx + dy * dy > spotR2) {
						continue;
					}
					wgt = 1.0;
				} else if (meter == 0) {
					wgt = 1.0;
				} else {
					boolean inner = Math.abs(x - mcx) * 5 < crop[2] && Math.abs(y - mcy) * 5 < crop[3];
					wgt = inner ? 4.0 : 1.0;
				}
				lumaWeighted += (lum / 255.0) * wgt;
				weightTotal += wgt;
			}
		}
		meanLuma = weightTotal > 0.0 ? (float) (lumaWeighted / weightTotal) : 0.45f;
		meterHasData = true;
		int mRgb = 1;
		int mLum = 1;
		for (int i = 0; i < BINS; i++) {
			mRgb = Math.max(mRgb, Math.max(nr[i], Math.max(ng[i], nb[i])));
			mLum = Math.max(mLum, nl[i]);
		}
		synchronized (Histogram.class) {
			System.arraycopy(nr, 0, R, 0, BINS);
			System.arraycopy(ng, 0, G, 0, BINS);
			System.arraycopy(nb, 0, B, 0, BINS);
			System.arraycopy(nl, 0, L, 0, BINS);
			maxRgb = mRgb;
			maxLum = mLum;
			hasData = true;
		}
	}

	private static final int COMPACT_COLS = 64;

	public static int compactWidth() {
		return COMPACT_COLS + 10;
	}

	public static int compactHeight() {
		return 52;
	}

	/** Bin height as a fraction of the plot span. Square-rooted so small populations
	 *  (mid-tones) stay visible instead of being crushed by one tall spike. */
	private static int barHeight(int count, int max, int span) {
		if (count <= 0) {
			return 0;
		}
		return (int) Math.round(Math.sqrt((double) count / max) * span);
	}

	/** Compact build for a pinned overlay corner. */
	public static synchronized void drawCompact(GuiGraphicsExtractor graphics, int x, int y) {
		int cols = COMPACT_COLS;
		int h = compactHeight();
		int w = cols + 10;
		graphics.fill(x, y, x + w, y + h, fade(0xC8000000));
		graphics.fill(x, y, x + w, y + 1, fade(0x40FFFFFF));
		graphics.fill(x, y + h - 1, x + w, y + h, fade(0x40FFFFFF));

		int plotTop = y + 13;
		int bottom = y + h - 4;
		int span = bottom - plotTop;

		Ui.text(graphics, FilterSession.histogramMode() == 2 ? "LUMA" : "RGB", x + 5, y + 1, Ui.FONT, fade(0xFF909090), false);

		graphics.fill(x + 5, bottom, x + 5 + cols, bottom + 1, fade(0x33FFFFFF));
		for (int q = 1; q < 4; q++) {
			Mc.verticalLine(graphics, x + 5 + q * cols / 4, plotTop, bottom, fade(0x18FFFFFF));
		}
		if (!hasData) {
			return;
		}

		boolean luma = FilterSession.histogramMode() == 2;
		for (int c = 0; c < cols; c++) {
			int b0 = c * BINS / cols;
			int b1 = Math.max(b0 + 1, (c + 1) * BINS / cols);
			int r = 0;
			int g = 0;
			int b = 0;
			int l = 0;
			for (int i = b0; i < b1; i++) {
				r = Math.max(r, R[i]);
				g = Math.max(g, G[i]);
				b = Math.max(b, B[i]);
				l = Math.max(l, L[i]);
			}
			int bx = x + 5 + c;
			if (luma) {
				Mc.verticalLine(graphics, bx, bottom, bottom - barHeight(l, maxLum, span), fade(0xE0FFFFFF));
			} else {
				Mc.verticalLine(graphics, bx, bottom, bottom - barHeight(b, maxRgb, span), fade(0x907090FF));
				Mc.verticalLine(graphics, bx, bottom, bottom - barHeight(g, maxRgb, span), fade(0x9070FF70));
				Mc.verticalLine(graphics, bx, bottom, bottom - barHeight(r, maxRgb, span), fade(0x90FF7070));
			}
		}
	}

	/** Scale an ARGB colour's alpha by the overlay-opacity setting. */
	static int fade(int argb) {
		float a = FilterSession.hudAlpha();
		int alpha = Math.round(((argb >>> 24) & 0xFF) * a);
		return (alpha << 24) | (argb & 0x00FFFFFF);
	}
}
