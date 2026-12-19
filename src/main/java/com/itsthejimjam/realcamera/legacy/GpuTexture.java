package com.itsthejimjam.realcamera.legacy;

/** Minecraft before 1.21.2: stand-in for the game's GPU texture (all of them are OpenGL textures: {@link GlTexture}). */
public abstract class GpuTexture implements AutoCloseable {
	public static final int USAGE_COPY_DST = 1;
	public static final int USAGE_COPY_SRC = 2;
	public static final int USAGE_TEXTURE_BINDING = 4;
	public static final int USAGE_RENDER_ATTACHMENT = 8;
	public static final int USAGE_CUBEMAP_COMPATIBLE = 16;

	protected final String label;
	protected final GpuFormat format;
	protected final int width, height;
	protected boolean closed;

	protected GpuTexture(String label, GpuFormat format, int width, int height) {
		this.label = label;
		this.format = format;
		this.width = width;
		this.height = height;
	}

	public String getLabel() {
		return label;
	}

	public GpuFormat getFormat() {
		return format;
	}

	public int getWidth(int mip) {
		return Math.max(1, width >> mip);
	}

	public int getHeight(int mip) {
		return Math.max(1, height >> mip);
	}

	public int getMipLevels() {
		return 1;
	}

	public boolean isClosed() {
		return closed;
	}

	/** OpenGL's number of the texture. */
	public abstract int glId();

	@Override
	public abstract void close();
}
