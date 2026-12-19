package com.itsthejimjam.realcamera.legacy;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Minecraft before 1.21.2: stand-in for the game's GpuFormat (texture formats the mod uses), with their OpenGL names. */
public enum GpuFormat {
	RGBA8_UNORM(4, false, GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE),
	RGBA16_UNORM(8, false, GL11.GL_RGBA16, GL11.GL_RGBA, GL11.GL_UNSIGNED_SHORT),
	D32_FLOAT(4, true, GL30.GL_DEPTH_COMPONENT32F, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT),
	/** The game's own depth textures (GL_DEPTH_COMPONENT, the driver picks the size; read as floats). */
	DEPTH(4, true, GL11.GL_DEPTH_COMPONENT, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT);

	private final int blockSize;
	private final boolean depth;
	public final int internal, format, type;

	GpuFormat(int blockSize, boolean depth, int internal, int format, int type) {
		this.blockSize = blockSize;
		this.depth = depth;
		this.internal = internal;
		this.format = format;
		this.type = type;
	}

	public int blockSize() {
		return blockSize;
	}

	public boolean hasDepthAspect() {
		return depth;
	}

	public boolean hasColorAspect() {
		return !depth;
	}

	/** The format of an OpenGL texture's internal format number. */
	public static GpuFormat ofGl(int internal) {
		return switch (internal) {
			case GL11.GL_RGBA16 -> RGBA16_UNORM;
			case GL30.GL_DEPTH_COMPONENT32F -> D32_FLOAT;
			case GL11.GL_DEPTH_COMPONENT, 0x81A5, 0x81A6, 0x81A7, GL30.GL_DEPTH24_STENCIL8, GL30.GL_DEPTH32F_STENCIL8 -> DEPTH;
			default -> RGBA8_UNORM;
		};
	}
}
