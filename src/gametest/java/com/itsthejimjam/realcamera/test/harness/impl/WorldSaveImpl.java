package com.itsthejimjam.realcamera.test.harness.impl;

import java.nio.file.Path;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.context.TestSingleplayerContext;
import com.itsthejimjam.realcamera.test.harness.world.TestWorldSave;

public final class WorldSaveImpl implements TestWorldSave {
	private final ClientGameTestContext context;
	private final Path directory;

	public WorldSaveImpl(ClientGameTestContext context, Path directory) {
		this.context = context;
		this.directory = directory;
	}

	@Override
	public Path getSaveDirectory() {
		return directory;
	}

	@Override
	public TestSingleplayerContext open() {
		Lockstep.checkTestThread("open");
		if (Lockstep.serverRunning) {
			throw new IllegalStateException("Cannot open a world when a server is running");
		}
		context.runOnClient(mc -> Mcx.openWorld(mc, directory.getFileName().toString()));
		WorldBuilderImpl.waitForWorldLoad(context);
		return new SingleplayerContextImpl(context, this, context.computeOnClient(mc -> mc.getSingleplayerServer()));
	}
}
