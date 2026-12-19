package com.itsthejimjam.realcamera.test;

import net.minecraft.client.Options;

/** The game's settings the tests change (plain fields before 1.19). */
public final class TestOptions {
	private TestOptions() {
	}

	public static void cloudsOff(Options o) {
		//? if >=1.19 {
		o.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
		//?} else
		/*o.renderClouds = net.minecraft.client.CloudStatus.OFF;*/
	}

	public static void frameLimit(Options o, int fps, boolean vsync) {
		//? if >=1.19 {
		o.framerateLimit().set(fps);
		o.enableVsync().set(vsync);
		//?} else {
		/*o.framerateLimit = fps;
		o.enableVsync = vsync;
		*///?}
	}
}
