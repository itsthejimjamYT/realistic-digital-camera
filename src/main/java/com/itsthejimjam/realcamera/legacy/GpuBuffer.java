package com.itsthejimjam.realcamera.legacy;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

/**
 * Minecraft before 1.21.2: stand-in for the game's GPU buffer. A uniform buffer is an OpenGL buffer; a buffer the CPU
 * reads (USAGE_MAP_READ) is kept in memory, filled when a texture is copied into it.
 */
public final class GpuBuffer implements AutoCloseable {
	public static final int USAGE_MAP_READ = 1;
	public static final int USAGE_MAP_WRITE = 2;
	public static final int USAGE_HINT_CLIENT_STORAGE = 4;
	public static final int USAGE_COPY_DST = 8;
	public static final int USAGE_COPY_SRC = 16;
	public static final int USAGE_VERTEX = 32;
	public static final int USAGE_INDEX = 64;
	public static final int USAGE_UNIFORM = 128;
	public static final int USAGE_UNIFORM_TEXEL_BUFFER = 256;

	final String label;
	final int usage;
	final long size;
	int glId;
	ByteBuffer memory;
	private boolean closed;

	GpuBuffer(String label, int usage, long size) {
		this.label = label;
		this.usage = usage;
		this.size = size;
		if ((usage & USAGE_MAP_READ) != 0) {
			memory = MemoryUtil.memCalloc((int) size);
		} else {
			int was = org.lwjgl.opengl.GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
			glId = GL15.glGenBuffers();
			GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, glId);
			GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, size, GL15.GL_DYNAMIC_DRAW);
			GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, was);
		}
	}

	public long size() {
		return size;
	}

	public int usage() {
		return usage;
	}

	public GpuBufferSlice slice() {
		return new GpuBufferSlice(this, 0L, size);
	}

	public GpuBufferSlice slice(long offset, long length) {
		return new GpuBufferSlice(this, offset, length);
	}

	public boolean isClosed() {
		return closed;
	}

	@Override
	public void close() {
		if (closed) {
			return;
		}
		closed = true;
		if (glId != 0) {
			GL15.glDeleteBuffers(glId);
			glId = 0;
		}
		if (memory != null) {
			MemoryUtil.memFree(memory);
			memory = null;
		}
	}
}
