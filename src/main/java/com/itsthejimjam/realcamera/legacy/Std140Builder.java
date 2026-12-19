package com.itsthejimjam.realcamera.legacy;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Minecraft before 1.21.2: stand-in for the game's std140 writer (the alignment rules of GLSL's std140 layout). */
public final class Std140Builder {
	private final ByteBuffer buffer;
	private final int start;

	private Std140Builder(ByteBuffer buffer) {
		this.buffer = buffer;
		this.start = buffer.position();
	}

	public static Std140Builder intoBuffer(ByteBuffer buffer) {
		return new Std140Builder(buffer);
	}

	private Std140Builder align(int n) {
		int at = buffer.position() - start;
		int pad = (n - at % n) % n;
		buffer.position(buffer.position() + pad);
		return this;
	}

	private void put(float f) {
		buffer.order(ByteOrder.nativeOrder()).putFloat(f);
	}

	public Std140Builder putFloat(float f) {
		align(4);
		put(f);
		return this;
	}

	public Std140Builder putInt(int i) {
		align(4);
		buffer.order(ByteOrder.nativeOrder()).putInt(i);
		return this;
	}

	public Std140Builder putVec2(float x, float y) {
		align(8);
		put(x);
		put(y);
		return this;
	}

	public Std140Builder putVec3(float x, float y, float z) {
		align(16);
		put(x);
		put(y);
		put(z);
		return this;
	}

	public Std140Builder putVec4(float x, float y, float z, float w) {
		align(16);
		put(x);
		put(y);
		put(z);
		put(w);
		return this;
	}

	public Std140Builder putVec4(org.joml.Vector4fc v) {
		return putVec4(v.x(), v.y(), v.z(), v.w());
	}

	public Std140Builder putVec3(org.joml.Vector3fc v) {
		return putVec3(v.x(), v.y(), v.z());
	}

	public Std140Builder putMat4f(org.joml.Matrix4fc m) {
		align(16);
		for (int c = 0; c < 4; c++) {
			for (int r = 0; r < 4; r++) {
				put(m.get(c, r));
			}
		}
		return this;
	}

	public ByteBuffer get() {
		return buffer.flip();
	}
}
