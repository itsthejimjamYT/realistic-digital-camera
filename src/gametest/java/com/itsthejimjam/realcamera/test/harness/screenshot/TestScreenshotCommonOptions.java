package com.itsthejimjam.realcamera.test.harness.screenshot;

import java.nio.file.Path;

public interface TestScreenshotCommonOptions<SELF extends TestScreenshotCommonOptions<SELF>> {
	SELF disableCounterPrefix();
	/** Part of a tick between the last and the next one (0..1). */
	SELF withDeltaTicks(float deltaTicks);
	/** The name Fabric's API had before 26.1. */
	default SELF withTickDelta(float tickDelta) {
		return withDeltaTicks(tickDelta);
	}
	SELF withSize(int width, int height);
	SELF withDestinationDir(Path destinationDir);
}
