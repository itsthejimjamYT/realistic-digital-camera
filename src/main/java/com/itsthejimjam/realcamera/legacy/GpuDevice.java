package com.itsthejimjam.realcamera.legacy;

import java.util.function.Supplier;

/** Minecraft before 1.21.2: stand-in for the game's GPU device (RenderSystem.getDevice() in the newer code). */
public final class GpuDevice {
	private static final GpuDevice INSTANCE = new GpuDevice();
	private static final CommandEncoder ENCODER = new CommandEncoder();

	private GpuDevice() {
	}

	public static GpuDevice get() {
		return INSTANCE;
	}

	public CommandEncoder createCommandEncoder() {
		return ENCODER;
	}

	public GpuTexture createTexture(String label, int usage, GpuFormat format, int w, int h, int layers, int mips) {
		return GlTexture.create(label, format, w, h);
	}

	public GpuTexture createTexture(Supplier<String> label, int usage, GpuFormat format, int w, int h, int layers, int mips) {
		return GlTexture.create(label.get(), format, w, h);
	}

	public GpuTextureView createTextureView(GpuTexture texture) {
		return new GpuTextureView(texture);
	}

	public GpuBuffer createBuffer(Supplier<String> label, int usage, long size) {
		return new GpuBuffer(label.get(), usage, size);
	}

	public GpuBuffer createBuffer(Supplier<String> label, int usage, java.nio.ByteBuffer data) {
		GpuBuffer b = new GpuBuffer(label.get(), usage, data.remaining());
		ENCODER.writeToBuffer(b.slice(), data);
		return b;
	}
}
