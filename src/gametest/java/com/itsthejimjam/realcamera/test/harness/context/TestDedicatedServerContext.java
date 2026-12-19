package com.itsthejimjam.realcamera.test.harness.context;

public interface TestDedicatedServerContext extends TestServerContext, AutoCloseable {
	TestDedicatedServerConnection connect();

	@Override
	void close();
}
