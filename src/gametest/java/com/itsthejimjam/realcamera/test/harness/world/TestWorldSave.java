package com.itsthejimjam.realcamera.test.harness.world;

import java.nio.file.Path;

import com.itsthejimjam.realcamera.test.harness.context.TestSingleplayerContext;

public interface TestWorldSave {
	Path getSaveDirectory();
	TestSingleplayerContext open();
}
