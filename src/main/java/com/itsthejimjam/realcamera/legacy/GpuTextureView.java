package com.itsthejimjam.realcamera.legacy;

/** Minecraft before 1.21.2: stand-in for the game's texture view (the whole texture). */
public final class GpuTextureView implements AutoCloseable {
	private final GpuTexture texture;
	private boolean closed;

	GpuTextureView(GpuTexture texture) {
		this.texture = texture;
	}

	public GpuTexture texture() {
		return texture;
	}

	public boolean isClosed() {
		return closed || texture.isClosed();
	}

	@Override
	public void close() {
		closed = true;
	}
}
