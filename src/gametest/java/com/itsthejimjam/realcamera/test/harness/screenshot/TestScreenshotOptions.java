package com.itsthejimjam.realcamera.test.harness.screenshot;

import com.itsthejimjam.realcamera.test.harness.impl.ScreenshotOptionsImpl;

public interface TestScreenshotOptions extends TestScreenshotCommonOptions<TestScreenshotOptions> {
	static TestScreenshotOptions of(String name) {
		return new ScreenshotOptionsImpl(name);
	}
}
