package com.itsthejimjam.realcamera.test.harness;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;

/**
 * The harness's own copy of Fabric's client game test entry (same names, so the test code runs on either).
 * Fabric's API is Apache-2.0; nothing here is copied from it, the shape of the API is what is kept.
 */
public interface FabricClientGameTest {
	void runTest(ClientGameTestContext context);
}
