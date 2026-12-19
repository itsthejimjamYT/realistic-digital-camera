package com.itsthejimjam.realcamera.legacy.foreign;

import java.util.ArrayList;
import java.util.List;

import com.sun.jna.Native;

/** Native memory that lives until the arena closes (see {@link MemoryLayout}); the global one is never freed. */
public final class Arena implements AutoCloseable {
	private static final Arena GLOBAL = new Arena(true);
	private final boolean global;
	private final List<Long> blocks = new ArrayList<>();

	private Arena(boolean global) {
		this.global = global;
	}

	public static Arena ofConfined() {
		return new Arena(false);
	}

	public static Arena global() {
		return GLOBAL;
	}

	/** Zeroed, as java.lang.foreign's (the C library's malloc gives 16-byte alignment on 64-bit Windows). */
	public synchronized MemorySegment allocate(long size, long align) {
		long n = Math.max(size, 1);
		long p = Native.malloc(n);
		if (p == 0) {
			throw new OutOfMemoryError("native " + n + " bytes");
		}
		MemorySegment s = MemorySegment.at(p, size);
		s.fill((byte) 0);
		blocks.add(p);
		return s;
	}

	public MemorySegment allocate(MemoryLayout layout) {
		return allocate(layout.size, layout.size);
	}

	@Override
	public synchronized void close() {
		if (global) {
			throw new UnsupportedOperationException("the global arena is never closed");
		}
		blocks.forEach(Native::free);
		blocks.clear();
	}
}
