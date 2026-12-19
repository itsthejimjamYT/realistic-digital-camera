package com.itsthejimjam.realcamera.test.harness.impl;

import java.nio.file.Path;

import com.itsthejimjam.realcamera.test.harness.screenshot.TestScreenshotOptions;

public final class ScreenshotOptionsImpl implements TestScreenshotOptions {
	public final String name;
	public boolean counterPrefix = true;
	public float deltaTicks = 1;
	public int width;
	public int height;
	public Path destinationDir;

	public ScreenshotOptionsImpl(String name) {
		this.name = name;
	}

	@Override
	public TestScreenshotOptions disableCounterPrefix() {
		counterPrefix = false;
		return this;
	}

	@Override
	public TestScreenshotOptions withDeltaTicks(float deltaTicks) {
		if (!(deltaTicks >= 0 && deltaTicks <= 1)) {
			throw new IllegalArgumentException("deltaTicks must be between 0 and 1");
		}
		this.deltaTicks = deltaTicks;
		return this;
	}

	@Override
	public TestScreenshotOptions withSize(int width, int height) {
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException("size must be positive");
		}
		this.width = width;
		this.height = height;
		return this;
	}

	@Override
	public TestScreenshotOptions withDestinationDir(Path destinationDir) {
		this.destinationDir = java.util.Objects.requireNonNull(destinationDir, "destinationDir");
		return this;
	}
}
