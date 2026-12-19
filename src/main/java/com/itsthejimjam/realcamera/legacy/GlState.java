package com.itsthejimjam.realcamera.legacy;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

/**
 * Minecraft before 1.21.2: the mod's raw OpenGL calls read every piece of state they change first and put it back
 * after, exactly as it was, so the game's (and Iris's) own record of the state stays true.
 */
public final class GlState {
	private GlState() {
	}

	/** The texture bound on the active unit. */
	static int[] saveTexture() {
		return new int[] {GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)};
	}

	static void restoreTexture(int[] s) {
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, s[0]);
	}

	/** Everything a full-screen pass touches. */
	static final class Saved {
		int program, drawFbo, readFbo, vao, activeTex, ubo, arrayBuffer, unpack, pack;
		int[] viewport = new int[4];
		boolean blend, depth, cull, scissor, stencil, depthMask;
		boolean[] colorMask = new boolean[4];
		int[] tex = new int[UNITS];
		int[] sampler = new int[UNITS];
		int[] uboBase = new int[UBOS];
		int units;
	}

	static final int UNITS = 8;
	static final int UBOS = 8;

	static Saved save(int units) {
		Saved s = new Saved();
		s.units = units;
		s.program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
		s.drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		s.readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		s.vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
		s.arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
		s.activeTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		s.ubo = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
		s.unpack = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		s.pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, s.viewport);
		s.blend = GL11.glIsEnabled(GL11.GL_BLEND);
		s.depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		s.cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		s.scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		s.stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
		s.depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
			var b = stack.malloc(4);
			GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, b);
			for (int i = 0; i < 4; i++) {
				s.colorMask[i] = b.get(i) != 0;
			}
		}
		boolean samplers = samplers();
		for (int i = 0; i < units; i++) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
			s.tex[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
			s.sampler[i] = samplers ? GL11.glGetInteger(GL33.GL_SAMPLER_BINDING) : 0;
		}
		for (int i = 0; i < UBOS; i++) {
			s.uboBase[i] = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, i);
		}
		GL13.glActiveTexture(s.activeTex);
		return s;
	}

	static void restore(Saved s) {
		boolean samplers = samplers();
		for (int i = 0; i < s.units; i++) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0 + i);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, s.tex[i]);
			if (samplers) {
				GL33.glBindSampler(i, s.sampler[i]);
			}
		}
		GL13.glActiveTexture(s.activeTex);
		for (int i = 0; i < UBOS; i++) {
			GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, i, s.uboBase[i]);
		}
		GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, s.ubo);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, s.unpack);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, s.pack);
		GL20.glUseProgram(s.program);
		GL30.glBindVertexArray(s.vao);
		GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, s.arrayBuffer);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, s.drawFbo);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, s.readFbo);
		GL11.glViewport(s.viewport[0], s.viewport[1], s.viewport[2], s.viewport[3]);
		set(GL11.GL_BLEND, s.blend);
		set(GL11.GL_DEPTH_TEST, s.depth);
		set(GL11.GL_CULL_FACE, s.cull);
		set(GL11.GL_SCISSOR_TEST, s.scissor);
		set(GL11.GL_STENCIL_TEST, s.stencil);
		GL11.glDepthMask(s.depthMask);
		GL11.glColorMask(s.colorMask[0], s.colorMask[1], s.colorMask[2], s.colorMask[3]);
	}

	private static void set(int cap, boolean on) {
		if (on) {
			GL11.glEnable(cap);
		} else {
			GL11.glDisable(cap);
		}
	}

	private static Boolean samplers;

	/** Sampler objects (OpenGL 3.3): filtering per draw without changing the game's textures. */
	static boolean samplers() {
		if (samplers == null) {
			var caps = org.lwjgl.opengl.GL.getCapabilities();
			samplers = caps.OpenGL33 || caps.GL_ARB_sampler_objects;
		}
		return samplers;
	}
}
