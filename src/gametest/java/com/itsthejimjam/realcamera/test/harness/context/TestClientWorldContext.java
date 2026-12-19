package com.itsthejimjam.realcamera.test.harness.context;

/** Waiting for the client's world (what Fabric's API before 26.2 had as getClientLevel / getClientWorld). */
public interface TestClientWorldContext {
	int DEFAULT_CHUNK_LOAD_TIMEOUT = 1200;

	default int waitForChunksDownload() {
		return waitForChunksDownload(DEFAULT_CHUNK_LOAD_TIMEOUT);
	}

	int waitForChunksDownload(int timeout);

	default int waitForChunksRender() {
		return waitForChunksRender(true, DEFAULT_CHUNK_LOAD_TIMEOUT);
	}

	default int waitForChunksRender(int timeout) {
		return waitForChunksRender(true, timeout);
	}

	default int waitForChunksRender(boolean waitForDownload) {
		return waitForChunksRender(waitForDownload, DEFAULT_CHUNK_LOAD_TIMEOUT);
	}

	int waitForChunksRender(boolean waitForDownload, int timeout);
}
