package com.itsthejimjam.realcamera.legacy;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/** Minecraft before 1.21.2: an OpenGL texture, either made by the mod (closed with it) or one of the game's (only looked at). */
public final class GlTexture extends GpuTexture {
	private final int id;
	private final boolean owned;

	GlTexture(String label, GpuFormat format, int width, int height, int id, boolean owned) {
		super(label, format, width, height);
		this.id = id;
		this.owned = owned;
	}

	public int glId() {
		return id;
	}

	/** A new texture of the mod's own. */
	static GlTexture create(String label, GpuFormat format, int w, int h) {
		int[] st = GlState.saveTexture();
		int id = GL11.glGenTextures();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
		int unpack = GL11.glGetInteger(0x88EF);   // GL_PIXEL_UNPACK_BUFFER_BINDING
		org.lwjgl.opengl.GL15.glBindBuffer(0x88EC, 0);
		GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, format.internal, w, h, 0, format.format, format.type, (java.nio.ByteBuffer) null);
		org.lwjgl.opengl.GL15.glBindBuffer(0x88EC, unpack);
		GlState.restoreTexture(st);
		return new GlTexture(label, format, w, h, id, true);
	}

	private static final Map<Integer, GlTexture> SEEN = new HashMap<>();

	/** One of the game's textures (the same object while its number and size stay). */
	public static GlTexture of(int id, String label) {
		if (id <= 0) {
			return null;
		}
		int[] st = GlState.saveTexture();
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
		int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
		int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
		int f = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
		GlState.restoreTexture(st);
		GlTexture t = SEEN.get(id);
		GpuFormat fmt = GpuFormat.ofGl(f);
		if (t == null || t.width != w || t.height != h || t.format != fmt) {
			t = new GlTexture(label, fmt, w, h, id, false);
			SEEN.put(id, t);
		}
		return t;
	}

	@Override
	public void close() {
		if (!closed) {
			closed = true;
			if (owned) {
				GL11.glDeleteTextures(id);
			}
		}
	}
}
