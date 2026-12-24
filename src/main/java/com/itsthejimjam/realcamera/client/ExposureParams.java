package com.itsthejimjam.realcamera.client;

import java.nio.ByteBuffer;
import java.util.Map;

import com.itsthejimjam.realcamera.client.mixin.PostChainAccessor;
import com.itsthejimjam.realcamera.client.mixin.PostPassAccessor;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

import org.lwjgl.system.MemoryUtil;

/**
 * Live "film" settings for the finishing pass: overall exposure from the full
 * aperture / shutter / ISO triangle plus a compensation dial, and ISO-driven grain.
 *
 * <p>Opening the aperture, slowing the shutter, or raising ISO all brighten the frame;
 * the reverse darkens it — same direction as a real exposure. An ND filter subtracts
 * whole stops of light on top of that.
 */
public final class ExposureParams {
	private static final String BLOCK = "FilmConfig";
	/** std140: float × 4 = 16 bytes. */
	private static final int SIZE = 16;
	private static final ByteBuffer SCRATCH = MemoryUtil.memAlloc(SIZE);

	private static final double CALIBRATION_EV = 0.0;
	/** Baseline shutter, in seconds (the exposure triangle's reference). */
	private static final double SHUTTER_BASE_S = 1.0 / 1000.0;
	private static final double EV_MIN = -8.0;
	private static final double EV_MAX = 10.0;

	private static final double EV_PER_SHUTTER_STOP = 0.30;
	private static final double EV_PER_ISO_STOP = 0.50;
	private static final double EV_PER_APERTURE_STOP = 0.40;
	// Soft shoulder on the bright side: above the knee, EV keeps rising but with
	// diminishing returns, so a pushed setting doesn't explode to pure white.
	private static final double SHOULDER_KNEE = 1.5;
	private static final double SHOULDER_WIDTH = 2.0;

	// Camera vs eyes: the shader pack auto-exposes the scene so a player can always see.
	// Before the photographic exposure we darken the frame back down by the real scene
	// light (time of day, moon, weather), so a night shot is genuinely dark at base
	// settings, like a real sensor.
	private static final double NIGHT_FLOOR = 0.03;
	private static final double MOON_GAIN = 0.10;
	private static final float WB_STRENGTH = 0.22f;

	private static final float GRAIN_DENSITY = 800.0f;
	private static final double GRAIN_RANGE_STOPS = 4.0;

	private static GpuBuffer buffer;

	private ExposureParams() {
	}

	private static double softShoulder(double ev) {
		if (ev <= SHOULDER_KNEE) {
			return ev;
		}
		return SHOULDER_KNEE + SHOULDER_WIDTH * Math.log1p((ev - SHOULDER_KNEE) / SHOULDER_WIDTH);
	}

	/** 0..~1 real scene light: 1 in full daylight, {@link #NIGHT_FLOOR} at deep night,
	 *  with a little moonlight lift. */
	private static double sceneLight() {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) {
			return 1.0;
		}
		double daylight = 1.0 - Mc.clamp(McWorld.skyDarken(level) / 11.0, 0.0, 1.0);
		double night = 1.0 - daylight;
		return Mc.clamp(NIGHT_FLOOR + (1.0 - NIGHT_FLOOR) * daylight + night * MOON_GAIN, NIGHT_FLOOR, 1.1);
	}

	/** The stops Realistic Exposure brightens (+) or darkens the game's picture by, with these settings. */
	static double realisticStops(float aperture, double shutterSeconds, int iso, float expComp, float ndStops) {
		double log2 = Math.log(2.0);
		double apStops = -2.0 * Math.log(Math.max(aperture, 0.5f) / 2.8) / log2;
		double shStops = Math.log(Math.max(shutterSeconds, 1e-6) / SHUTTER_BASE_S) / log2;
		double isoStops = Math.log(Math.max(iso, 1) / 100.0) / log2;

		// An ND stop weighs as much as a shutter stop, before the shoulder, so a shutter N stops slower makes up for
		// N stops of ND exactly, as on a real camera. Taken off as full stops at the end (up to 1.0.2), no shutter
		// could make up for it: f/4.5, 30 s in daylight was 2.9 stops under, nearly black (James, 2026-12-17).
		double rawEV = CALIBRATION_EV + expComp
				+ apStops * EV_PER_APERTURE_STOP
				+ (shStops - ndStops) * EV_PER_SHUTTER_STOP
				+ isoStops * EV_PER_ISO_STOP;
		double totalEV = softShoulder(rawEV);
		totalEV = Math.max(EV_MIN, Math.min(EV_MAX, totalEV));
		double biasedEV = totalEV + PhotoCapture.bracketBiasEv();
		return biasedEV + Math.log(sceneLight()) / log2;
	}

	public static void apply(PostChain chain, float aperture, double shutterSeconds, int iso,
			float expComp, float whiteBalance, float ndStops) {
		if (!ensureBuffer(chain)) {
			return;
		}

		float exposureMult = exposureMultiplier(aperture, shutterSeconds, iso, expComp, ndStops);

		// Grain onset is keyed to the true ISO stops; onset ISO + amount are config knobs.
		double log2 = Math.log(2.0);
		double isoStops = Math.log(Math.max(iso, 1) / 100.0) / log2;
		double grainThresholdStops = Math.log(JbsConfig.grainOnsetIso() / 100.0) / log2;
		double gOver = (isoStops - grainThresholdStops) / GRAIN_RANGE_STOPS;
		float grain = (float) Math.pow(Math.max(0.0, Math.min(1.0, gOver)), 1.1);
		grain *= JbsConfig.grainAmount();
		grain = Math.max(0.0f, Math.min(3.0f, grain));

		// -1..+1 packed as an R/B channel scale for the shader.
		float wb = whiteBalanceShift(whiteBalance);

		SCRATCH.clear();
		Std140Builder.intoBuffer(SCRATCH)
				.putFloat(exposureMult)
				.putFloat(grain)
				.putFloat(GRAIN_DENSITY / JbsConfig.grainSize())
				.putFloat(wb);
		SCRATCH.rewind();

		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), SCRATCH);
	}

	/** What the picture is multiplied by: also for the RAW file and the HDR merge ({@link HdrCapture}), so they can
	 *  never drift from the photo. The bracket's offset is a clean number of stops on top. */
	public static float exposureMultiplier(float aperture, double shutterSeconds, int iso, float expComp, float ndStops) {
		if (!FilterSession.realisticExposure()) {
			// Realistic Exposure: Off: aperture, shutter and ISO only change depth of field
			// and motion blur; brightness follows Exposure Comp. alone.
			return (float) Math.pow(2.0, expComp + PhotoCapture.bracketBiasEv());
		}
		return (float) Math.pow(2.0, realisticStops(aperture, shutterSeconds, iso, expComp, ndStops));
	}

	/** -1..+1 packed as an R/B channel scale for the shader. */
	public static float whiteBalanceShift(float whiteBalance) {
		return Math.max(-1.0f, Math.min(1.0f, whiteBalance)) * WB_STRENGTH;
	}

	/** Make sure the FilmConfig pass is using our writable buffer. */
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
					buffer = Mc.buffer(
							() -> "realcamera FilmConfig",
							GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
							(long) SIZE);
				}
				uniforms.put(BLOCK, buffer);
				current.close();
				return true;
			}
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] Film uniform setup failed: {}", t.toString());
		}
		return false;
	}
}
