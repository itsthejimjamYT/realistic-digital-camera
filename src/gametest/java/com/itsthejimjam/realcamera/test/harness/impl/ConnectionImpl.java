package com.itsthejimjam.realcamera.test.harness.impl;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.context.TestServerConnection;

public class ConnectionImpl implements TestServerConnection {
	protected final ClientGameTestContext context;

	public ConnectionImpl(ClientGameTestContext context) {
		this.context = context;
	}

	@Override
	public int waitForChunksDownload(int timeout) {
		Lockstep.checkTestThread("waitForChunksDownload");
		return context.waitFor(Mcx::chunksDownloaded, timeout);
	}

	@Override
	public int waitForChunksRender(boolean waitForDownload, int timeout) {
		Lockstep.checkTestThread("waitForChunksRender");
		try {
			return context.waitFor(mc -> (!waitForDownload || Mcx.chunksDownloaded(mc)) && Mcx.chunksRendered(mc), timeout);
		} catch (AssertionError e) {
			String state = context.computeOnClient(mc -> "downloaded " + Mcx.chunksDownloaded(mc) + ", rendered " + Mcx.chunksRendered(mc)
					+ ", centre " + Mcx.viewCenterX + " " + Mcx.viewCenterZ + ", " + Mcx.missingChunks(mc));
			throw new AssertionError("chunks not ready: " + state, e);
		}
	}
}
