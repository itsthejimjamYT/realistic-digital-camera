package com.itsthejimjam.realcamera.client;

import java.nio.ByteBuffer;
import java.util.Map;

import com.itsthejimjam.realcamera.client.mixin.PostChainAccessor;
import com.itsthejimjam.realcamera.client.mixin.PostPassAccessor;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

import org.lwjgl.system.MemoryUtil;

/**
 * Pushes live depth-of-field settings into the {@code DofConfig} uniform block of a
 * loaded post chain, so aperture / virtual focal length / focus point can change
 * without rebuilding the chain.
 *
 * <p>The circle of confusion is dioptric (scale-tolerant); this class only supplies the
 * ramp rate ({@code BlurStrength}) and the peak blur radius ({@code MaxRadiusFrac}). A
 * longer virtual focal length and a wider aperture raise both, the same as a real lens.
 */
public final class DofParams {
	private static final String BLOCK = "DofConfig";
	/** std140: float + float + vec2 + 7 float = 44 bytes, padded to 48, then the tilt lens's vec4 and the depth mapping's = 80. */
	static final int SIZE = 80;
	private static final ByteBuffer SCRATCH = MemoryUtil.memAlloc(SIZE);

	/** focalFactor of the 35mm reference: 1 / tan(35 deg) — arbitrary but tuned scale. */
	private static final float REF_FOCAL = 1.428f;
	private static final float RADIUS_WIDE = 0.010f;    // peak blur radius frac at the reference focal length
	private static final float RADIUS_MAX = 0.022f;     // cap at the longest virtual focal length
	private static final float BLUR_SCALE = 0.52f;      // global bokeh trim (~one stop)
	private static final double WIDE_FALLOFF_EXP = 2.3; // how fast bokeh collapses below the reference lens
	private static final float TELE_SLOPE = 0.7f;       // sub-linear growth above the reference lens

	// The blur-shape tuning below is live-editable from the panel's "Mod Settings" tab
	// (see JbsConfig); a fresh config renders identically to the old fixed constants.

	private static GpuBuffer buffer;
	private static boolean focusRemapLogged = false;
	private static boolean noPassLogged = false;

	/** A camera was raised: the "no blur" line may be written again. */
	static void newSession() {
		noPassLogged = false;
	}

	private DofParams() {
	}

	/** {@code lockedDistance} / {@code locked} are a reserved hook for a future focus lock —
	 *  the shader still supports it, but nothing currently sets {@code locked} true. */
	public static void apply(PostChain chain, float aperture, float focusU, float focusV,
			float lockedDistance, boolean locked) {
		if (!ensureBuffer(chain)) {
			if (!noPassLogged) {
				noPassLogged = true;
				PhotoControls.LOGGER.warn("[Photo Mode] no blur this session: the picture chain has no DofConfig pass");
			}
			return;
		}

		double ratio = FilterSession.focalLengthMm() / 35.0;
		double focalFactor = ratio * REF_FOCAL;
		float clampAperture = Math.max(aperture, 0.5f);

		// Dioptric CoC ramp: gentle, a touch steeper at longer focal lengths. "How
		// blurry" is carried mostly by the bokeh radius below, not this.
		float blurStrength = (float) (6.0 + 1.5 * focalFactor / clampAperture);
		blurStrength = Math.max(6.0f, Math.min(40.0f, blurStrength));
		blurStrength *= JbsConfig.blurIntensity();
		// Live Blur off (spec 3.8): the blur shows only in the photo
		boolean dofOff = !FilterSession.depthOfField() || (!FilterSession.liveBlur() && !PhotoCapture.wantsBigFrame());

		// Peak bokeh radius: grows with focal length, opens with aperture. Below the
		// reference lens it collapses steeply (a wide virtual lens ~ everything sharp);
		// above it, sub-linear so a long virtual lens doesn't just peg the cap.
		double focalTerm = ratio <= 1.0
				? Math.pow(ratio, WIDE_FALLOFF_EXP)
				: 1.0 + (ratio - 1.0) * TELE_SLOPE;
		float maxRadius = (float) (RADIUS_WIDE * focalTerm * (2.8f / clampAperture) * BLUR_SCALE);
		maxRadius = Math.min(RADIUS_MAX, maxRadius);
		maxRadius *= JbsConfig.blurRadius();
		maxRadius = Math.min(maxRadius, 0.060f);
		if (dofOff) {
			maxRadius = 0.0f;   // Depth of Field: Off
		}
		if (!previewBlur && !PhotoCapture.wantsBigFrame()) {
			maxRadius = 0.0f;   // B: blur hidden in the live view only
		} // safety cap so a big multiplier can't tank perf

		// The focus point is a screen UV. In the live preview that UV is relative to the
		// whole window; in a capture the framebuffer is the letterboxed crop, so the same
		// reticle position must be re-expressed relative to that crop or the shader
		// samples depth at the wrong world point and the subject goes soft.
		float fu = focusU;
		float fv = focusV;
		if (PhotoCapture.wantsBigFrame()) {
			int sw = PhotoCapture.savedWindowWidth();
			int sh = PhotoCapture.savedWindowHeight();
			if (sw <= 0 || sh <= 0) {
				Window win = Minecraft.getInstance().getWindow();
				sw = win.getScreenWidth();
				sh = win.getScreenHeight();
			}
			if (sw > 0 && sh > 0) {
				int[] crop = Framing.cropRect(sw, sh);       // [x, y, w, h], top-left origin
				float cu = (focusU * sw - crop[0]) / (float) crop[2];
				float cropBottom = sh - crop[1] - crop[3];   // to bottom-left origin
				float cv = (focusV * sh - cropBottom) / (float) crop[3];
				fu = Math.max(0.0f, Math.min(1.0f, cu));
				fv = Math.max(0.0f, Math.min(1.0f, cv));
				if (!focusRemapLogged) {
					focusRemapLogged = true;
					PhotoControls.LOGGER.info(
							"[Photo Mode] focus remap: win={}x{} crop=[{},{},{},{}] in=({},{}) out=({},{})",
							sw, sh, crop[0], crop[1], crop[2], crop[3],
							String.format(java.util.Locale.ROOT, "%.3f", focusU),
							String.format(java.util.Locale.ROOT, "%.3f", focusV),
							String.format(java.util.Locale.ROOT, "%.3f", fu),
							String.format(java.util.Locale.ROOT, "%.3f", fv));
				}
			}
		} else {
			focusRemapLogged = false;
		}

		float[] depth = AutoFocus.depthMapping(false);   // A and B, the same for both kinds of depth
		float[] tilt = Lens.dofTilt(Mc.projection(), fu, fv);
		SCRATCH.clear();
		Std140Builder.intoBuffer(SCRATCH)
				.putFloat(blurStrength)
				.putFloat(maxRadius)
				.putVec2(fu, fv)
				.putFloat(JbsConfig.backgroundBlurGain())
				.putFloat(JbsConfig.focusTransitionSoftness())
				.putFloat(JbsConfig.highlightBloom())
				.putFloat(JbsConfig.highlightThreshold())
				.putFloat(JbsConfig.blurOnsetPixels())
				.putFloat(lockedDistance)
				.putFloat(locked ? 1.0f : 0.0f)
				.putFloat(liveQuality())
				.putVec4(tilt[0], tilt[1], tilt[2], tilt[3])
				.putVec4(depth[0], depth[1], 0.0f, 0.0f);
		SCRATCH.rewind();

		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), SCRATCH);
	}

	/** This frame's block, as the chain has it, into a buffer of {@link #SIZE} bytes: for {@link HdrCapture}'s own blur. */
	static void copyTo(GpuBuffer target) {
		SCRATCH.rewind();
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(target.slice(), SCRATCH);
	}

	/** Make sure the DofConfig passes are using our writable buffer. */
	private static boolean ensureBuffer(PostChain chain) {
		boolean any = false;
		try {
			for (PostPass pass : ((PostChainAccessor) chain).realcamera$passes()) {
				Map<String, GpuBuffer> uniforms = ((PostPassAccessor) pass).realcamera$customUniforms();
				GpuBuffer current = uniforms.get(BLOCK);
				if (current == null) {
					continue;
				}
				if (current == buffer) {
					any = true;
					continue;
				}
				if (buffer == null || buffer.isClosed()) {   // closed with its chain: resource packs were reloaded
					buffer = Mc.buffer(
							() -> "realcamera DofConfig",
							GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
							(long) SIZE);
				}
				uniforms.put(BLOCK, buffer);
				current.close();
				any = true;
			}
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] DoF uniform setup failed: {}", t.toString());
		}
		return any;
	}

	/**
	 * Share of the blur's samples taken per pixel. A photo always takes all of them. The
	 * live view takes fewer the more pixels there are, so the blur costs about the same at
	 * 4K as at 1080p (measured 2026-12-11 at 3840x2160, RTX 5070, no shader pack: the full
	 * count cost 18 ms a frame at f/2.8 and 45 ms at f/1.4). The live picture is a little
	 * grainier in the blurred areas for it. ESTIMATE: the shares are a design choice.
	 */
	/** Background test only: the live view takes every sample, as before the change. */
	public static boolean testFullQuality;

	private static float liveQuality() {
		if (PhotoCapture.wantsBigFrame() || testFullQuality) {
			return 1.0f;
		}
		int h = net.minecraft.client.Minecraft.getInstance().getWindow().getHeight();
		float q = h <= 1100 ? 0.5f : 0.5f * (1080.0f * 1080.0f) / ((float) h * h);
		// Advanced > Blur Quality: the Zelda build's four steps; here half, the usual, twice and four times the
		// live view's share (never more than a photo takes). Show Depth rides in the tens: 10 = Depth, 20 = Focus.
		float[] step = {0.5f, 1.0f, 2.0f, 4.0f};
		return Math.min(1.0f, Math.max(0.06f, Math.max(0.12f, q) * step[FilterSession.blurQuality]))
				+ 10.0f * FilterSession.showDepth;
	}

	/** B key: blur shown in the live view (photos always have it). */
	private static boolean previewBlur = true;

	public static boolean previewBlur() {
		return previewBlur;
	}

	public static void setPreviewBlur(boolean on) {
		previewBlur = on;
	}
}
