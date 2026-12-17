package com.itsthejimjam.realcamera.client;

/** One short line of text shown for 2.5 s, fading over the last half second (as the Zelda menu's) (flight speed, floating camera ...). */
public final class Toast {
	private static String text = "";
	private static long until = 0L;
	private static boolean error;

	private Toast() {
	}

	public static void show(String s) {
		text = s;
		error = false;
		until = System.currentTimeMillis() + 2500L;
	}

	/** An error (spec: ERROR_COLOR 0xFFF25C5C, shown 5 s). */
	public static void error(String s) {
		text = s;
		error = true;
		until = System.currentTimeMillis() + 5000L;
	}

	public static boolean isError() {
		return error;
	}

	public static String current() {
		return System.currentTimeMillis() < until ? text : null;
	}

	/** 1 while showing, falling to 0 over the last 0.5 s. */
	public static float alpha() {
		long left = until - System.currentTimeMillis();
		return left <= 0 ? 0.0f : Math.min(1.0f, left / 500.0f);
	}
}
