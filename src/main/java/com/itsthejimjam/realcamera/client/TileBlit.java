package com.itsthejimjam.realcamera.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Copies a rectangle of one texture to a place in another. The game's own copyTextureToTexture hands the width and
 * height to the driver as the far corner (read from its code, 26.2), so it is only right for copies from 0,0 to 0,0.
 * On Vulkan the game's own copy is right and is used.
 */
public final class TileBlit {

	private static int readFbo, drawFbo;

	private TileBlit() {
	}

	public static boolean usable(GpuTexture t) {
		return t != null && (VulkanInfo.active() || id(t) >= 0);
	}

	/** OpenGL's number of a texture, -1 on another backend. */
	static int id(GpuTexture t) {
		//? if neoforge && >=1.21.8 && <26.1 {
		/*// NeoForge 21.8 .. 21.11 have a Blaze3D validation layer (on in dev runs, a client config switch for players) hands out
		// wrappers: the GL texture is the wrapped one
		if (t instanceof net.neoforged.neoforge.client.blaze3d.validation.ValidationGpuTexture v) {
			t = v.getRealTexture();
		}
		*///?}
		//? if >=26.4 {
		/*return t instanceof com.itsthejimjam.realcamera.client.mixin.GlTextureAccessor gl ? gl.realcamera$id() : -1;
		*///?} else
		return t instanceof com.mojang.blaze3d.opengl.GlTexture gl ? gl.glId() : -1;
	}

	public static void copy(GpuTexture src, GpuTexture dst, int srcX, int srcY, int dstX, int dstY, int w, int h) {
		if (VulkanInfo.active()) {
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(src, dst, 0, dstX, dstY, srcX, srcY, w, h);
			return;
		}
		boolean depth = src.getFormat().hasDepthAspect();
		int s = id(src), d = id(dst);
		if (readFbo == 0) {
			readFbo = GL30.glGenFramebuffers();
			drawFbo = GL30.glGenFramebuffers();
		}
		for (int i = 0; i < 16 && GL11.glGetError() != 0; i++) {
			// an error left by the game or another mod is not this copy's
		}
		int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);   // put back after: the game keeps its own count of it
		GL11.glDisable(GL11.GL_SCISSOR_TEST);
		int point = depth ? GL30.GL_DEPTH_ATTACHMENT : GL30.GL_COLOR_ATTACHMENT0;
		int other = depth ? GL30.GL_COLOR_ATTACHMENT0 : GL30.GL_DEPTH_ATTACHMENT;
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, other, GL11.GL_TEXTURE_2D, 0, 0);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, s, 0);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, other, GL11.GL_TEXTURE_2D, 0, 0);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, d, 0);
		GL30.glBlitFramebuffer(srcX, srcY, srcX + w, srcY + h, dstX, dstY, dstX + w, dstY + h,
				depth ? GL11.GL_DEPTH_BUFFER_BIT : GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
		if (scissor) {
			GL11.glEnable(GL11.GL_SCISSOR_TEST);
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
		int err = GL11.glGetError();
		if (err != 0) {
			throw new IllegalStateException("tile copy: OpenGL error " + err);
		}
	}
}
