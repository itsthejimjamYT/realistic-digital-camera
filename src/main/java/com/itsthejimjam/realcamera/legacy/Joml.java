package com.itsthejimjam.realcamera.legacy;

import java.nio.FloatBuffer;

import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/**
 * Minecraft before 1.19.3 has its own maths classes (com.mojang.math) where newer versions use JOML; the mod keeps
 * JOML (bundled, see build.fabric.gradle.kts) and changes over where it meets the game. Both store matrices column
 * by column (Mojang's bufferIndex(row, col) = col * 4 + row), so the buffer forms are the same.
 * JOML's buffer methods read a buffer's memory address (Unsafe), which a heap buffer does not have: it gets arrays.
 */
public final class Joml {
	private static final FloatBuffer BUF = FloatBuffer.allocate(16);
	private static final float[] ARR = new float[16];

	private Joml() {
	}

	public static org.joml.Matrix4f of(com.mojang.math.Matrix4f m) {
		return set(new org.joml.Matrix4f(), m);
	}

	public static org.joml.Matrix4f set(org.joml.Matrix4f dst, com.mojang.math.Matrix4f m) {
		synchronized (BUF) {
			m.store(BUF);
			BUF.get(0, ARR);
			return dst.set(ARR);
		}
	}

	public static com.mojang.math.Matrix4f mc(Matrix4fc m) {
		com.mojang.math.Matrix4f r = new com.mojang.math.Matrix4f();
		set(r, m);
		return r;
	}

	/** Writes m into the game's matrix in place. */
	public static void set(com.mojang.math.Matrix4f dst, Matrix4fc m) {
		synchronized (BUF) {
			m.get(ARR);
			BUF.put(0, ARR);
			dst.load(BUF);
		}
	}

	public static org.joml.Vector3f of(com.mojang.math.Vector3f v) {
		return new org.joml.Vector3f(v.x(), v.y(), v.z());
	}

	public static com.mojang.math.Vector3f mc(Vector3fc v) {
		return new com.mojang.math.Vector3f(v.x(), v.y(), v.z());
	}

	public static org.joml.Quaternionf of(com.mojang.math.Quaternion q) {
		return new org.joml.Quaternionf(q.i(), q.j(), q.k(), q.r());
	}

	public static com.mojang.math.Quaternion mc(Quaternionfc q) {
		return new com.mojang.math.Quaternion(q.x(), q.y(), q.z(), q.w());
	}
}
