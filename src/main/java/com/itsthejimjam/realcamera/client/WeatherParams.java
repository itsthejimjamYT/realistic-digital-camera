package com.itsthejimjam.realcamera.client;

import java.nio.ByteBuffer;
import java.util.Map;

import com.itsthejimjam.realcamera.client.mixin.PostChainAccessor;
import com.itsthejimjam.realcamera.client.mixin.PostPassAccessor;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

import org.joml.Matrix4f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

/**
 * Feeds the weather pass's {@code WeatherConfig} block every frame: the camera's view angles and depth mapping (read
 * from the projection matrix the game rendered with) and the Time / Weather window's effects.
 */
public final class WeatherParams {
	private static final String BLOCK = "WeatherConfig";
	/** std140: 8 vec4 = 128 bytes. */
	private static final int SIZE = 128;
	private static final ByteBuffer SCRATCH = MemoryUtil.memAlloc(SIZE);

	private static GpuBuffer buffer;

	private WeatherParams() {
	}

	public static void apply(PostChain chain) {
		if (!ensureBuffer(chain)) {
			return;
		}
		Camera cam = Mc.camera();
		Matrix4f proj = Mc.projection();

		// Perspective matrix: x_clip = m00 x, y_clip = m11 y, w_clip = -z, and
		// z_clip = m22 z + m32. With the distance ahead d = -z the depth the game stores is
		// z_clip / w_clip = m32 / d - m22, so d = m32 / (depth + m22). A conventional
		// (shader-pack) depth buffer over the same near / far planes is 1 minus that.
		float tanX = 1.0f / Math.abs(proj.m00());
		float tanY = 1.0f / Math.abs(proj.m11());
		// With Iris the matrix is the OpenGL kind instead (seen in the log: m22 = -1.0000978,
		// m32 = -0.10000488 = near 0.05, far 1024): depth = 0.5 * (-m22 - m32 / d) + 0.5, so
		// d = (-m32 / 2) / ((1 - depth) + (-m22 - 1) / 2). The shader uses 1 - depth there.
		boolean glKind = proj.m32() < 0.0f;
		float depthA = glKind ? (-proj.m22() - 1.0f) * 0.5f : proj.m22();
		float depthB = glKind ? -proj.m32() * 0.5f : proj.m32();
		boolean usable = Float.isFinite(tanX) && Float.isFinite(tanY) && depthB > 0.0f
				&& Math.abs(proj.m23() + 1.0f) < 1e-4f && cam != null && cam.isInitialized();

		View.update();

		SCRATCH.clear();
		Std140Builder b = Std140Builder.intoBuffer(SCRATCH);
		b.putVec4(tanX, tanY, depthA, depthB);
		// x, w: the picture's centre off the axis (shift lens), in NDC: NDC x = m00 * (x / -z) - m20
		b.putVec4(usable ? proj.m20() : 0.0f, 0.0f, 0.0f, usable ? proj.m21() : 0.0f);
		boolean wx = TimeWeather.anyEffect() && usable;
		float[] hue = TimeWeather.hueRgb();
		b.putVec4(TimeWeather.fog, TimeWeather.fogBright, TimeWeather.fogSat, TimeWeather.fogDist);
		b.putVec4(hue[0], hue[1], hue[2], TimeWeather.seed);
		b.putVec4(TimeWeather.rain, TimeWeather.snow, TimeWeather.wind, TimeWeather.lightning);
		b.putVec4(TimeWeather.clouds, TimeWeather.clock(), TimeWeather.boltAngle, wx ? 1.0f : 0.0f);
		if (usable) {
			Vector3fc fwd = McWorld.camForward(cam);
			Vector3fc up = McWorld.camUp(cam);
			Vector3fc left = McWorld.camLeft(cam);
			b.putVec4(-left.y(), up.y(), fwd.y(), 0.0f);
			b.putVec4(-left.x(), up.x(), fwd.x(), 0.0f);
		} else {
			b.putVec4(0.0f, 0.0f, 0.0f, 0.0f);
			b.putVec4(0.0f, 0.0f, 0.0f, 0.0f);
		}
		SCRATCH.rewind();

		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(), SCRATCH);
	}

	private static boolean ensureBuffer(PostChain chain) {
		try {
			for (PostPass pass : ((PostChainAccessor) chain).realcamera$passes()) {
				Map<String, GpuBuffer> uniforms = ((PostPassAccessor) pass).realcamera$customUniforms();
				GpuBuffer current = uniforms.get(BLOCK);
				if (current == null) {
					continue;
				}
				if (current == buffer) {
					return true;
				}
				if (buffer == null || buffer.isClosed()) {   // closed with its chain: resource packs were reloaded
					buffer = Mc.buffer(
							() -> "realcamera WeatherConfig",
							GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
							(long) SIZE);
				}
				uniforms.put(BLOCK, buffer);
				current.close();
				return true;
			}
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] weather uniform setup failed: {}", t.toString());
		}
		return false;
	}
}
