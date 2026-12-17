package com.itsthejimjam.realcamera.client;

import java.util.Locale;

import org.joml.Matrix4f;

/**
 * Tilt-shift lens (James 2026-12-16: "lets add a way to do tilt shift").
 *
 * <p>TILT (Scheimpflug): a lens of focal length f tilted by T puts the sharp plane through a hinge line at
 * J = f / sin T from the lens. For a view ray whose tangent along the tilt direction is t (image height over distance
 * ahead) the sharp distance D is 1/D = 1/D0 - t sin T / f. The plane pivots about the focus point, so what is focused
 * on stays sharp: 1/D(uv) = 1/Dfocus - (t(uv) - t(focus)) sin T / f. t is linear in the picture's uv, so the blur
 * shader gets that as a gradient of the focus dioptre over uv ({@link #dofTilt}). Positive tilt = the lens tilted
 * down: the sharp plane leans towards the floor (nearer at the bottom of the picture). Direction 0 = up / down tilt,
 * 90 = left / right swing (positive: nearer on the left).
 *
 * <p>SHIFT: the lens moved by s mm across the sensor: an off-axis projection, the picture slides over the image
 * circle without the camera turning, so upright edges stay upright. A shift of s mm turns the ray at the picture's
 * centre to tangent s / f, i.e. the projection gets an offset in front of it ({@link #shift}). Positive X = right,
 * positive Y = up (rising front). The game's culling is moved the same way (CameraTileMixin).
 *
 * <p>Everything 0 = a straight lens: no extra matrix, the blur's tilt branch off.
 */
public final class Lens {
	private Lens() {
	}

	/** Tilt -12 .. +12 degrees in 0.5 steps (real tilt lenses reach about 8 to 12). */
	public static final String[] TILT_OPTIONS = halves("%+.1f°", "0°");
	/** Shift -12 .. +12 mm in 0.5 steps, on the 36 x 24 sensor. */
	public static final String[] SHIFT_OPTIONS = halves("%+.1f mm", "0 mm");
	/** Tilt direction 0 .. 180 degrees in 5 degree steps. */
	public static final String[] DIR_OPTIONS = dirs();
	private static final int ZERO = 24;

	private static int tilt = ZERO;
	private static int dir = 0;
	private static int shiftX = ZERO;
	private static int shiftY = ZERO;
	/** Test only: the game's culling is not moved with the shift (shows what the culling hook is for). */
	public static boolean testNoCullShift;

	private static String[] halves(String fmt, String zero) {
		String[] o = new String[49];
		for (int i = 0; i < o.length; i++) {
			float v = (i - ZERO) * 0.5f;
			o[i] = i == ZERO ? zero : String.format(Locale.ROOT, fmt, v);
		}
		return o;
	}

	private static String[] dirs() {
		String[] o = new String[37];
		for (int i = 0; i < o.length; i++) {
			o[i] = (i * 5) + "°";
		}
		return o;
	}

	public static int tiltIndex() { return tilt; }
	public static void setTiltIndex(int i) { tilt = Mc.clamp(i, 0, TILT_OPTIONS.length - 1); }
	public static int dirIndex() { return dir; }
	public static void setDirIndex(int i) { dir = Mc.clamp(i, 0, DIR_OPTIONS.length - 1); }
	public static int shiftXIndex() { return shiftX; }
	public static void setShiftXIndex(int i) { shiftX = Mc.clamp(i, 0, SHIFT_OPTIONS.length - 1); }
	public static int shiftYIndex() { return shiftY; }
	public static void setShiftYIndex(int i) { shiftY = Mc.clamp(i, 0, SHIFT_OPTIONS.length - 1); }

	public static float tiltDeg() { return (tilt - ZERO) * 0.5f; }
	public static float dirDeg() { return dir * 5.0f; }
	public static float shiftXMm() { return (shiftX - ZERO) * 0.5f; }
	public static float shiftYMm() { return (shiftY - ZERO) * 0.5f; }

	/** Values (degrees, degrees, mm, mm), snapped to the steps; for saved camera placements and tests. */
	public static void set(float tiltDeg, float dirDeg, float shiftXMm, float shiftYMm) {
		setTiltIndex(Math.round(tiltDeg * 2.0f) + ZERO);
		setDirIndex(Math.round(dirDeg / 5.0f));
		setShiftXIndex(Math.round(shiftXMm * 2.0f) + ZERO);
		setShiftYIndex(Math.round(shiftYMm * 2.0f) + ZERO);
	}

	public static void reset() {
		tilt = ZERO;
		dir = 0;
		shiftX = ZERO;
		shiftY = ZERO;
	}

	public static boolean tilted() {
		return tilt != ZERO;
	}

	private static boolean shifted() {
		return (shiftX != ZERO || shiftY != ZERO) && FilterSession.isActive();
	}

	/** The lens's focal length in metres. */
	private static double focalM() {
		return FilterSession.currentFocalMm() / 1000.0;
	}

	/**
	 * Puts the shift in front of a projection (the drawn one, or the one the game culls with): the ray at tangent
	 * (sx / f, sy / f) lands on the picture's centre. Taken from the matrix's own scale, so a culling projection
	 * wider than the drawn one is moved by the same angle. Nothing changes with no shift.
	 */
	public static void shift(Matrix4f proj) {
		if (!shifted()) {
			return;
		}
		drawnTanX = 1.0f / proj.m00();
		drawnTanY = 1.0f / proj.m11();
		double f = focalM();
		float ox = (float) (shiftXMm() / 1000.0 / f) * proj.m00();
		float oy = (float) (shiftYMm() / 1000.0 / f) * proj.m11();
		// clip x' = x - ox * w: with w = -z this is the column-2 entry, so NDC x' = x - ox
		proj.mulLocal(new Matrix4f().translation(-ox, -oy, 0.0f));
	}

	/** Half the drawn view's width / height as tangents, before the shift (set by {@link #shift}). */
	private static float drawnTanX = 1.0f, drawnTanY = 1.0f;

	/**
	 * The culling projection: widened, centred, until it holds the shifted view. Not shifted itself: a shift bigger
	 * than half the sensor puts the view's axis outside the frustum, and the game then moves its frustum back without
	 * end to hold the camera's own block (hung 26.2 at 14 mm, Shift Y +12 mm). (A test can switch it off.)
	 */
	public static Matrix4f shiftCulling(Matrix4f proj) {
		if (testNoCullShift || !shifted()) {
			return proj;
		}
		double f = focalM();
		double needX = drawnTanX + Math.abs(shiftXMm()) / 1000.0 / f, needY = drawnTanY + Math.abs(shiftYMm()) / 1000.0 / f;
		double haveX = 1.0 / proj.m00(), haveY = 1.0 / proj.m11();
		proj.scaleLocal((float) Math.min(1.0, haveX / needX), (float) Math.min(1.0, haveY / needY), 1.0f);
		return proj;
	}

	/**
	 * The blur shader's Tilt: xy = change of the focus dioptre (1 / metres) per unit of the picture's uv, zw = the
	 * pivot (focus point uv). proj = the projection of the picture the blur runs over (its field of view).
	 */
	public static float[] dofTilt(Matrix4f proj, float focusU, float focusV) {
		if (!tilted() || !FilterSession.isActive()) {
			return new float[] {0.0f, 0.0f, focusU, focusV};
		}
		double k = Math.sin(Math.toRadians(tiltDeg())) / focalM();   // dioptres per unit of tangent
		double a = Math.toRadians(dirDeg());
		// t = sin(a) * tx + cos(a) * ty; tx = (2u - 1) / m00 + c, ty = (2v - 1) / m11 + c'
		double du = Math.sin(a) * 2.0 / Math.abs(proj.m00());
		double dv = Math.cos(a) * 2.0 / Math.abs(proj.m11());
		float gu = (float) (-k * du);
		float gv = (float) (-k * dv);
		if (!Float.isFinite(gu) || !Float.isFinite(gv)) {
			return new float[] {0.0f, 0.0f, focusU, focusV};
		}
		return new float[] {gu, gv, focusU, focusV};
	}
}
