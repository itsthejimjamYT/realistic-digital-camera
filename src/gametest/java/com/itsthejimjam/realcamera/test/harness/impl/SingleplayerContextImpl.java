package com.itsthejimjam.realcamera.test.harness.impl;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.context.TestServerConnection;
import com.itsthejimjam.realcamera.test.harness.context.TestServerContext;
import com.itsthejimjam.realcamera.test.harness.context.TestSingleplayerContext;
import com.itsthejimjam.realcamera.test.harness.world.TestWorldSave;

import net.minecraft.server.MinecraftServer;

public final class SingleplayerContextImpl implements TestSingleplayerContext {
	private final ClientGameTestContext context;
	private final TestWorldSave save;
	private final ServerContextImpl server;
	private final ConnectionImpl connection;

	public SingleplayerContextImpl(ClientGameTestContext context, TestWorldSave save, MinecraftServer server) {
		this.context = context;
		this.save = save;
		this.server = new ServerContextImpl(server);
		this.connection = new ConnectionImpl(context);
	}

	@Override
	public TestWorldSave getWorldSave() {
		return save;
	}

	@Override
	public TestServerConnection getConnection() {
		return connection;
	}

	@Override
	public TestServerContext getServer() {
		return server;
	}

	@Override
	public void close() {
		Lockstep.checkTestThread("close");
		context.runOnClient(mc -> {
			if (!Mcx.inWorld(mc)) {
				throw new IllegalStateException("Exited the world before closing singleplayer context");
			}
			Mcx.saveAndLeave(mc);
		});
		context.waitFor(mc -> !Lockstep.serverRunning && !Mcx.inWorld(mc), 1200);
		context.waitTicks(2);
		context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
	}
}
