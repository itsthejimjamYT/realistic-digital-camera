package com.itsthejimjam.realcamera.legacy;

/** Minecraft before 1.21.2: the older name of a texture format, as the code for 1.21.x writes it. */
public final class TextureFormat {
	private TextureFormat() {
	}

	public static final GpuFormat RGBA8 = GpuFormat.RGBA8_UNORM;
	public static final GpuFormat DEPTH32 = GpuFormat.D32_FLOAT;
}
