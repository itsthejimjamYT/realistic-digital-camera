package com.itsthejimjam.realcamera.test.harness.context;

/**
 * The client's connection to the server it is in. Closing does nothing here (a world's own context closes it); a
 * dedicated server's connection is the {@link TestDedicatedServerConnection} that really disconnects.
 */
public interface TestServerConnection extends TestClientWorldContext, AutoCloseable {
	/** The world the client is in (Fabric's API before 26.2 gave this the world's waiting methods). */
	default TestClientWorldContext getClientLevel() {
		return this;
	}

	/** The same, by its name before 26.1. */
	default TestClientWorldContext getClientWorld() {
		return this;
	}

	@Override
	default void close() {
	}
}
