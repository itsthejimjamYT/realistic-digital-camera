package com.itsthejimjam.realcamera.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

import net.minecraft.client.Minecraft;

/**
 * While a photo is being taken the game draws at the photo's size, and the window showed the top-left part of that
 * bigger picture (James 2026-12-16: "the picture squeezed into the left part, the strip cut off, black on the right").
 * Now the last live frame is copied when the shutter is pressed and the window shows that copy until the photo is
 * done ({@code mixin.HeldFrameMixin}).
 */
public final class HeldFrame {
	private HeldFrame() {
	}

	private static GpuTexture tex;
	private static GpuTextureView view;

	/** Shutter pressed: keep what the window shows now. */
	public static void hold() {
		release();
		try {
			var main = Mc.main();
			GpuTexture src = main == null ? null : Mc.colorTexture(main);
			if (src == null) {
				return;
			}
			var dev = RenderSystem.getDevice();
			int w = src.getWidth(0), h = src.getHeight(0);
			tex = Mc.edges(dev.createTexture("realcamera held frame",
					GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT, src.getFormat(), w, h, 1, 1));
			dev.createCommandEncoder().copyTextureToTexture(src, tex, 0, 0, 0, 0, 0, w, h);
			view = dev.createTextureView(tex);
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] could not keep the live frame on screen during the photo: {}", t.toString());
			release();
		}
	}

	/** Test: frames the window showed the kept frame, and its size. */
	public static int testShownFrames;
	public static String testSize = "";

	/** The size to draw the kept frame at: the real window's. The game asks for the one it is told, which is the photo's
	 *  ({@code WindowSizeMixin}): drawn at that size the window held a magnified corner of the picture (up to 1.21.4). */
	public static int windowWidth(int asked) {
		int real = view == null ? 0 : PhotoCapture.savedWindowWidth();
		return testDrawnW = real > 0 ? real : asked;
	}

	public static int windowHeight(int asked) {
		int real = view == null ? 0 : PhotoCapture.savedWindowHeight();
		return testDrawnH = real > 0 ? real : asked;
	}

	/** Test: the size it was drawn at (up to 1.21.4). */
	public static int testDrawnW, testDrawnH;

	/** What the window shows instead of the game's picture, or null. */
	public static GpuTextureView shown() {
		if (view == null) {
			return null;
		}
		if (!PhotoCapture.wantsBigFrame()) {
			release();
			return null;
		}
		testShownFrames++;
		testSize = tex.getWidth(0) + "x" + tex.getHeight(0);
		return view;
	}

	//? if >=1.21.2 && <1.21.5 {
	/*private static int fbo;

	/^* 1.21.2 .. 1.21.4: the kept frame copied to the window (w x h), as the game copies its own picture; false: none. ^/
	public static boolean blitShown(int askedW, int askedH) {
		GpuTextureView v = shown();
		if (v == null) {
			return false;
		}
		int w = windowWidth(askedW), h = windowHeight(askedH);
		if (fbo == 0) {
			fbo = org.lwjgl.opengl.GL30.glGenFramebuffers();
		}
		int oldRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
		int oldDraw = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, fbo);
		org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0,
				org.lwjgl.opengl.GL11.GL_TEXTURE_2D, v.texture().glId(), 0);
		org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, 0);
		int tw = tex.getWidth(0), th = tex.getHeight(0);
		org.lwjgl.opengl.GL30.glBlitFramebuffer(0, 0, tw, th, 0, 0, w, h, org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT,
				tw == w && th == h ? org.lwjgl.opengl.GL11.GL_NEAREST : org.lwjgl.opengl.GL11.GL_LINEAR);
		org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0,
				org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, 0);
		org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, oldRead);
		org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
		return true;
	}
	*///?}

	public static void release() {
		if (view != null) {
			view.close();
			view = null;
		}
		if (tex != null) {
			tex.close();
			tex = null;
		}
	}
}
