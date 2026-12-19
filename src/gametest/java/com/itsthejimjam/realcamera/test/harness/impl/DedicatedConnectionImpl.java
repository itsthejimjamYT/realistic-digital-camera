package com.itsthejimjam.realcamera.test.harness.impl;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.context.TestDedicatedServerConnection;

public final class DedicatedConnectionImpl extends ConnectionImpl implements TestDedicatedServerConnection {
	public DedicatedConnectionImpl(ClientGameTestContext context) {
		super(context);
	}

	@Override
	public void close() {
		Lockstep.checkTestThread("close");
		context.runOnClient(mc -> {
			if (!Mcx.inWorld(mc)) {
				throw new AssertionError("Disconnected from server before closing the test server connection");
			}
			Mcx.leaveServer(mc);
		});
		context.waitFor(mc -> !Mcx.inWorld(mc));
		context.waitTicks(2);
		context.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
	}
}
