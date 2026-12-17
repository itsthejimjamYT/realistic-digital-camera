package com.itsthejimjam.realcamera.client;

/**
 * Long exposure. It is automatic: whenever the shutter is slow enough that the world
 * would visibly move during it ({@link PhotoModeSession#motionBlurTriggerSeconds}), a capture steps the (still-frozen) world forward by a
 * fixed number of ticks between each of a fixed number of sub-frames — so the total
 * game-time covered is exactly the shutter's worth, regardless of how long each
 * sub-frame's render/readback actually takes in real time — stacks them for natural
 * motion blur, then unfreezes wherever it lands (no rollback) and runs the stacked
 * image through the normal DoF / grade / grain. Fast shutters take a single frame.
 */
public final class LongExposure {

	/** Smallest long edge a long exposure is ever stepped down to when the Java heap can't
	 *  hold a full-resolution stack (see {@code PhotoCapture.longExposureEdge}). */
	public static final int MIN_EDGE = 2048;

	private LongExposure() {
	}

	/** Sub-frames to stack for the given shutter. Low end is kept low so a moving subject
	 *  reads as a solid blur along its path rather than a faint ghost; the cap is set to
	 *  cover the full shutter range (30s) uncapped, since a low cap left star trails badly
	 *  undersampled — the sky rotates the same amount regardless of sample count, so fewer
	 *  samples just means bigger angular (pixel) gaps between them, which the trail-gap
	 *  bridging in ExposureStack can only spatially close up to a point. */
	public static int subFrames(double shutterSeconds) {
		int n = (int) Math.round(shutterSeconds * 5.0) + 4;
		return Math.max(6, Math.min(160, n));
	}

	/** Total game ticks the exposure should cover — exactly the shutter's worth (20
	 *  ticks/sec at normal speed), split evenly across the sub-frames. This is the whole
	 *  point of stepping ticks explicitly instead of running a boosted rate for a wall-
	 *  clock duration: the total is fixed by shutter speed alone, never by how long the
	 *  capture actually takes to render. */
	public static int totalTicks(double shutterSeconds) {
		return Math.max(1, (int) Math.round(shutterSeconds * 20.0));
	}
}
