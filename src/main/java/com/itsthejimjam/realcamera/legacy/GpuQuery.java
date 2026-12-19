package com.itsthejimjam.realcamera.legacy;

import java.util.OptionalLong;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

/** Minecraft before 1.21.2: stand-in for a GPU timer query (GL_TIME_ELAPSED, nanoseconds). */
public final class GpuQuery implements AutoCloseable {
	final int id;
	private boolean closed;

	GpuQuery(int id) {
		this.id = id;
	}

	public OptionalLong getValue() {
		if (closed || GL15.glGetQueryObjecti(id, GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
			return OptionalLong.empty();
		}
		return OptionalLong.of(GL33.glGetQueryObjecti64(id, GL15.GL_QUERY_RESULT));
	}

	@Override
	public void close() {
		if (!closed) {
			closed = true;
			GL15.glDeleteQueries(id);
		}
	}
}
