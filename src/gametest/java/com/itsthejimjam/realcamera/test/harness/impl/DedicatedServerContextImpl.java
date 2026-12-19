package com.itsthejimjam.realcamera.test.harness.impl;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.context.TestDedicatedServerConnection;
import com.itsthejimjam.realcamera.test.harness.context.TestDedicatedServerContext;

import net.minecraft.server.dedicated.DedicatedServer;

public final class DedicatedServerContextImpl extends ServerContextImpl implements TestDedicatedServerContext {
	private final ClientGameTestContext context;

	public DedicatedServerContextImpl(ClientGameTestContext context, DedicatedServer server) {
		super(server);
		this.context = context;
	}

	@Override
	public TestDedicatedServerConnection connect() {
		Lockstep.checkTestThread("connect");
		String address = "127.0.0.1:" + server.getPort();
		context.runOnClient(mc -> Mcx.startConnecting(mc, address));
		WorldBuilderImpl.waitForWorldLoad(context);
		return new DedicatedConnectionImpl(context);
	}

	@Override
	public void close() {
		Lockstep.checkTestThread("close");
		if (Lockstep.serverRunning && server.getRunningThread().isAlive()) {
			server.halt(false);
			context.waitFor(mc -> !Lockstep.serverRunning && !server.getRunningThread().isAlive());
		} else {
			throw new AssertionError("Stopped the dedicated server before closing the dedicated server context");
		}
	}
}
