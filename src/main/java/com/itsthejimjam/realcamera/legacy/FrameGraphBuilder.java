package com.itsthejimjam.realcamera.legacy;

import java.util.ArrayList;
import java.util.List;

/** Minecraft before 1.21.2: stand-in for the frame graph: a list of passes run one after another. */
public final class FrameGraphBuilder {
	private final List<FramePass> passes = new ArrayList<>();

	public FramePass addPass(String name) {
		FramePass p = new FramePass();
		passes.add(p);
		return p;
	}

	public <T> ResourceHandle<T> importExternal(String name, T thing) {
		return new ResourceHandle<>(thing);
	}

	public void execute(GraphicsResourceAllocator alloc) {
		for (FramePass p : passes) {
			if (p.work != null) {
				p.work.run();
			}
		}
		passes.clear();
	}
}
