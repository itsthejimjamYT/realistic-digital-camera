package com.itsthejimjam.realcamera.legacy;

import java.nio.ByteBuffer;

/** Minecraft before 1.21.2: stand-in for a part of a {@link GpuBuffer}. */
public record GpuBufferSlice(GpuBuffer buffer, long offset, long length) {
	/** What {@link CommandEncoder#mapBuffer} hands out: the buffer's bytes, for reading. */
	public static final class MappedView implements AutoCloseable {
		private final ByteBuffer data;

		MappedView(ByteBuffer data) {
			this.data = data;
		}

		public ByteBuffer data() {
			return data;
		}

		@Override
		public void close() {
		}
	}
}
