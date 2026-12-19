package com.itsthejimjam.realcamera.legacy;

/** Minecraft before 1.21.2: stand-in for a frame-graph pass: its work runs when the frame is executed, in order. */
public final class FramePass {
	Runnable work;

	FramePass() {
	}

	public <T> ResourceHandle<T> readsAndWrites(ResourceHandle<T> h) {
		return h;
	}

	public <T> void reads(ResourceHandle<T> h) {
	}

	public void disableCulling() {
	}

	public void executes(Runnable r) {
		work = r;
	}
}
