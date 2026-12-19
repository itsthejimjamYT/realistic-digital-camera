package com.itsthejimjam.realcamera.test.harness.context;

import com.itsthejimjam.realcamera.test.harness.world.TestWorldSave;

public interface TestSingleplayerContext extends AutoCloseable {
	TestWorldSave getWorldSave();
	TestServerConnection getConnection();
	TestServerContext getServer();

	/** Fabric's API before 26.2 (names as there: getClientLevel from 26.1, getClientWorld before). */
	default TestClientWorldContext getClientLevel() {
		return getConnection();
	}

	default TestClientWorldContext getClientWorld() {
		return getConnection();
	}

	@Override
	void close();
}
