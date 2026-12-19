package com.itsthejimjam.realcamera.test.harness.impl;

/**
 * What the window mixin adds: while tests run the game sees a window of exactly the size the test asked for, and a
 * window that has the focus (the real one is hidden and never has it).
 */
public interface WindowHooks {
	/** Back to the size the game started with. */
	void pm$resetSize();

	void pm$resize(int width, int height);

	/** Makes the game believe the window is focused, and notes the starting size. */
	void pm$focus();
}
