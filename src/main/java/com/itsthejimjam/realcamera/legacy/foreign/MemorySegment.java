package com.itsthejimjam.realcamera.legacy.foreign;

import com.sun.jna.Pointer;

/**
 * Native memory at an address, or a Java byte array ({@link #ofArray}) (see {@link MemoryLayout}). Offsets are not
 * checked against the size, as JNA's own pointers.
 */
public final class MemorySegment {
	public static final MemorySegment NULL = new MemorySegment(0, 0, null);

	private final long address;
	private final long size;
	private final byte[] array;

	private MemorySegment(long address, long size, byte[] array) {
		this.address = address;
		this.size = size;
		this.array = array;
	}

	static MemorySegment at(long address, long size) {
		return address == 0 ? NULL : new MemorySegment(address, size, null);
	}

	/** The pointer a native call receives (null for NULL). */
	Pointer pointer() {
		if (array != null) {
			throw new IllegalArgumentException("a Java array has no native address");
		}
		return address == 0 ? null : new Pointer(address);
	}

	static MemorySegment of(Pointer p) {
		return p == null ? NULL : at(Pointer.nativeValue(p), 0);
	}

	public static MemorySegment ofArray(byte[] a) {
		return new MemorySegment(0, a.length, a);
	}

	public long address() {
		return address;
	}

	public long byteSize() {
		return size;
	}

	public MemorySegment reinterpret(long newSize) {
		return array != null ? this : at(address, newSize);
	}

	private Pointer p() {
		if (address == 0) {
			throw new NullPointerException("NULL segment");
		}
		return new Pointer(address);
	}

	public int get(ValueLayout.OfInt l, long off) {
		return array != null ? (array[(int) off] & 255) | (array[(int) off + 1] & 255) << 8 | (array[(int) off + 2] & 255) << 16
				| array[(int) off + 3] << 24 : p().getInt(off);
	}

	public long get(ValueLayout.OfLong l, long off) {
		return p().getLong(off);
	}

	public short get(ValueLayout.OfShort l, long off) {
		return p().getShort(off);
	}

	public byte get(ValueLayout.OfByte l, long off) {
		return array != null ? array[(int) off] : p().getByte(off);
	}

	public MemorySegment get(AddressLayout l, long off) {
		return at(Pointer.nativeValue(p().getPointer(off)), 0);
	}

	public void set(ValueLayout.OfInt l, long off, int v) {
		p().setInt(off, v);
	}

	public void set(ValueLayout.OfLong l, long off, long v) {
		p().setLong(off, v);
	}

	public void set(ValueLayout.OfShort l, long off, short v) {
		p().setShort(off, v);
	}

	public void set(ValueLayout.OfByte l, long off, byte v) {
		if (array != null) {
			array[(int) off] = v;
		} else {
			p().setByte(off, v);
		}
	}

	public void set(AddressLayout l, long off, MemorySegment v) {
		p().setPointer(off, v.pointer());
	}

	public MemorySegment getAtIndex(AddressLayout l, long i) {
		return get(l, i * 8);
	}

	public void setAtIndex(AddressLayout l, long i, MemorySegment v) {
		set(l, i * 8, v);
	}

	void fill(byte b) {
		if (size > 0) {
			p().setMemory(0, size, b);
		}
	}

	public MemorySegment copyFrom(MemorySegment src) {
		copy(src, 0, this, 0, src.size);
		return this;
	}

	public static void copy(MemorySegment src, long srcOff, MemorySegment dst, long dstOff, long bytes) {
		int n = Math.toIntExact(bytes);
		if (src.array != null && dst.array != null) {
			System.arraycopy(src.array, (int) srcOff, dst.array, (int) dstOff, n);
		} else if (src.array != null) {
			dst.p().write(dstOff, src.array, (int) srcOff, n);
		} else if (dst.array != null) {
			src.p().read(srcOff, dst.array, (int) dstOff, n);
		} else {
			byte[] t = new byte[n];
			src.p().read(srcOff, t, 0, n);
			dst.p().write(dstOff, t, 0, n);
		}
	}

	/** -1 when the two ranges hold the same bytes, else the first offset where they differ. */
	public static long mismatch(MemorySegment a, long aFrom, long aTo, MemorySegment b, long bFrom, long bTo) {
		long n = Math.min(aTo - aFrom, bTo - bFrom);
		for (long i = 0; i < n; i++) {
			if (a.get(ValueLayout.JAVA_BYTE, aFrom + i) != b.get(ValueLayout.JAVA_BYTE, bFrom + i)) {
				return i;
			}
		}
		return aTo - aFrom == bTo - bFrom ? -1 : n;
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof MemorySegment m && m.array == array && m.address == address;
	}

	@Override
	public int hashCode() {
		return Long.hashCode(address);
	}
}
