package com.itsthejimjam.realcamera.legacy;

/** Minecraft before 1.21.2: stand-in (the passes' own pictures are kept by each {@link PostChain}). */
public interface GraphicsResourceAllocator {
	GraphicsResourceAllocator UNPOOLED = new GraphicsResourceAllocator() {
	};
}
