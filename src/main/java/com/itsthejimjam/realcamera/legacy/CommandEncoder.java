package com.itsthejimjam.realcamera.legacy;

import java.nio.ByteBuffer;

import com.mojang.blaze3d.platform.NativeImage;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GL44;

/**
 * Minecraft before 1.21.5: stand-in for the game's command encoder. OpenGL runs the commands at once. A copy into a
 * buffer for reading goes into a pixel-pack buffer with a fence after it, and is finished (its "done" run) at the start
 * of a later frame once the GPU is through ({@link #poll}), as the newer game's own copy does. (Until 2026-12-18 it read
 * the texture at once, which waits for the GPU to finish everything queued: with a shader pack that wait came with
 * every histogram reading, 4 times a second, and the camera stuttered: James's test of 1.18.2 .. 1.21.4.)
 */
public final class CommandEncoder {
	CommandEncoder() {
	}

	public void writeToBuffer(GpuBufferSlice slice, ByteBuffer data) {
		GpuBuffer b = slice.buffer();
		if (b.memory != null) {
			ByteBuffer dst = b.memory.duplicate();
			dst.position((int) slice.offset());
			dst.put(data.duplicate());
			return;
		}
		int was = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
		GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, b.glId);
		GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, slice.offset(), data);
		GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, was);
	}

	public void writeToTexture(GpuTexture t, NativeImage img) {
		int[] st = GlState.saveTexture();
		int unpack = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, t.glId());
		int min = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
		int mag = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
		img.upload(0, 0, 0, false);
		GL11.glBindTexture(GL11.GL_TEXTURE_2D, t.glId());
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, min);
		GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, mag);
		GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpack);
		GlState.restoreTexture(st);
	}

	private static int readFbo, drawFbo;

	/** A rectangle of one texture to a place in another (colour or depth). */
	public void copyTextureToTexture(GpuTexture src, GpuTexture dst, int mip, int dstX, int dstY, int srcX, int srcY, int w, int h) {
		boolean depth = src.getFormat().hasDepthAspect();
		if (readFbo == 0) {
			readFbo = GL30.glGenFramebuffers();
			drawFbo = GL30.glGenFramebuffers();
		}
		int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		GL11.glDisable(GL11.GL_SCISSOR_TEST);
		int point = depth ? GL30.GL_DEPTH_ATTACHMENT : GL30.GL_COLOR_ATTACHMENT0;
		int other = depth ? GL30.GL_COLOR_ATTACHMENT0 : GL30.GL_DEPTH_ATTACHMENT;
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, other, GL11.GL_TEXTURE_2D, 0, 0);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, src.glId(), mip);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, other, GL11.GL_TEXTURE_2D, 0, 0);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, dst.glId(), mip);
		boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		if (depth) {
			GL11.glDepthMask(true);   // a blit of depth is masked by the depth write mask
		}
		GL30.glBlitFramebuffer(srcX, srcY, srcX + w, srcY + h, dstX, dstY, dstX + w, dstY + h,
				depth ? GL11.GL_DEPTH_BUFFER_BIT : GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
		GL11.glDepthMask(depthMask);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, 0, 0);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
		GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, point, GL11.GL_TEXTURE_2D, 0, 0);
		if (scissor) {
			GL11.glEnable(GL11.GL_SCISSOR_TEST);
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
	}

	/** A copy on its way to the CPU. */
	private static final class Pending {
		int pbo;
		long fence;
		GpuBuffer buffer;
		long offset, size;
		Runnable done;
		int frame;
	}

	private static final java.util.ArrayDeque<Pending> PENDING = new java.util.ArrayDeque<>();

	/** Test (PM_STUTTER): copies finished, and how many frames they waited in all. */
	public static volatile int testDone, testWaited;
	/** Test (PM_STUTTER): wait for the copy as before 2026-12-18, to compare. */
	public static volatile boolean testAtOnce;
	private static int frameNo;

	/**
	 * The whole texture (bottom row first, as OpenGL keeps it) into a buffer the CPU reads; done runs on the render
	 * thread at the start of a later frame, once the GPU has made the copy (never waits for it).
	 */
	public void copyTextureToBuffer(GpuTexture t, GpuBuffer buffer, long offset, Runnable done, int mip) {
		copy(t.glId(), mip, t.getWidth(mip), t.getHeight(mip), t.getFormat(), buffer, offset, done);
	}

	private static int smallTex, smallFbo, smallW, smallH;

	/**
	 * A colour texture at 1 / by of its width and height (one pixel out of each square, rounded down) into a buffer the
	 * CPU reads, for the light meter: the whole picture at 3840x1606 is 25 MB, of which
	 * the meter looks at one pixel in 16.
	 */
	public static void copySmall(GpuTexture t, int by, GpuBuffer buffer, Runnable done) {
		int w = t.getWidth(0) / by, h = t.getHeight(0) / by;
		if (smallTex == 0) {
			smallTex = GL11.glGenTextures();
			smallFbo = GL30.glGenFramebuffers();
		}
		int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int oldDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		if (smallW != w || smallH != h) {
			int[] st = GlState.saveTexture();
			int unpack = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
			GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, smallTex);
			GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
			GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
			GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, unpack);
			GlState.restoreTexture(st);
			GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, smallFbo);
			GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, smallTex, 0);
			smallW = w;
			smallH = h;
		}
		if (readFbo == 0) {
			readFbo = GL30.glGenFramebuffers();
			drawFbo = GL30.glGenFramebuffers();
		}
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		GL11.glDisable(GL11.GL_SCISSOR_TEST);
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, t.glId(), 0);
		GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, smallFbo);
		GL30.glBlitFramebuffer(0, 0, w * by, h * by, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
		GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, 0, 0);
		if (scissor) {
			GL11.glEnable(GL11.GL_SCISSOR_TEST);
		}
		GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
		GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, oldDraw);
		copy(smallTex, 0, w, h, t.getFormat(), buffer, 0L, done);
	}

	private static void copy(int tex, int mip, int w, int h, GpuFormat f, GpuBuffer buffer, long offset, Runnable done) {
		if (buffer.memory == null) {
			done.run();
			return;
		}
		long need = (long) w * h * f.blockSize();
		if (buffer.memory.capacity() - offset < need) {
			done.run();
			return;
		}
		int[] st = GlState.saveTexture();
		int pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		int align = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
		int row = GL11.glGetInteger(GL12.GL_PACK_ROW_LENGTH);
		int skipR = GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS);
		int skipP = GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS);
		Pending p = new Pending();
		p.pbo = takePbo(need);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, p.pbo);
		GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
		GL11.glPixelStorei(GL12.GL_PACK_ROW_LENGTH, 0);
		GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, 0);
		GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, 0);
		if (f.hasDepthAspect()) {
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
			GL11.glGetTexImage(GL11.GL_TEXTURE_2D, mip, f.format, f.type, 0L);
		} else {
			// a colour picture through a framebuffer: glReadPixels into a pixel-pack buffer is the copy drivers do
			// without stopping (glGetTexImage took 4.5 ms a reading at 3840x1606 with no shader pack, 2026-12-18)
			if (readFbo == 0) {
				readFbo = GL30.glGenFramebuffers();
				drawFbo = GL30.glGenFramebuffers();
			}
			int oldRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
			GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, 0, 0);
			GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, mip);
			GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
			GL11.glReadPixels(0, 0, w, h, f.format, f.type, 0L);
			GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, 0, 0);
			GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, oldRead);
		}
		p.fence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
		GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, align);
		GL11.glPixelStorei(GL12.GL_PACK_ROW_LENGTH, row);
		GL11.glPixelStorei(GL11.GL_PACK_SKIP_ROWS, skipR);
		GL11.glPixelStorei(GL11.GL_PACK_SKIP_PIXELS, skipP);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pack);
		GlState.restoreTexture(st);
		p.buffer = buffer;
		p.offset = offset;
		p.size = need;
		p.done = done;
		p.frame = frameNo;
		PENDING.add(p);
		if (testAtOnce) {
			finish(true);
		}
	}

	/** Start of every frame (FrameEndCaptureMixin): hands over the copies the GPU has finished, oldest first. */
	public static void poll() {
		frameNo++;
		finish(false);
	}

	/** Pixel-pack buffers kept for the next copy of the same size (making a 25 MB one costs milliseconds); at most 2, none over 64 MB. */
	private static final java.util.ArrayDeque<long[]> FREE = new java.util.ArrayDeque<>();
	private static final int KEEP = 2;
	/**
	 * Where a pixel-pack buffer's bytes are for the CPU, by its id (a buffer that stays mapped: OpenGL 4.4 or
	 * ARB_buffer_storage). Once the fence has passed they are read with no OpenGL call at all: any call that asks the
	 * driver something there (glGetInteger, glGetBufferSubData) waited 4.3 ms at 3840x1606 for the driver's own thread
	 * to work off its queue: the light meter's hitch in one frame out of 13 on 1.21.4 (profiled 2026-12-24).
	 */
	private static final java.util.Map<Integer, ByteBuffer> MAPPED = new java.util.HashMap<>();

	private static int takePbo(long size) {
		for (java.util.Iterator<long[]> it = FREE.iterator(); it.hasNext();) {
			long[] b = it.next();
			if (b[1] == size) {
				it.remove();
				return (int) b[0];
			}
		}
		int id = GL15.glGenBuffers();
		int was = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, id);
		var caps = org.lwjgl.opengl.GL.getCapabilities();
		if ((caps.OpenGL44 || caps.GL_ARB_buffer_storage) && size <= 64L << 20) {
			int flags = GL30.GL_MAP_READ_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_COHERENT_BIT;
			if (caps.OpenGL44) {
				GL44.glBufferStorage(GL21.GL_PIXEL_PACK_BUFFER, size, flags | GL44.GL_CLIENT_STORAGE_BIT);
			} else {
				org.lwjgl.opengl.ARBBufferStorage.glBufferStorage(GL21.GL_PIXEL_PACK_BUFFER, size, flags | GL44.GL_CLIENT_STORAGE_BIT);
			}
			ByteBuffer m = GL30.glMapBufferRange(GL21.GL_PIXEL_PACK_BUFFER, 0L, size, flags);
			if (m != null) {
				MAPPED.put(id, m);
			}
		} else {
			GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, size, GL15.GL_STREAM_READ);
		}
		GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, was);
		return id;
	}

	private static void givePbo(int id, long size) {
		if (size > 64L << 20) {   // a big photo's: not kept
			MAPPED.remove(id);
			GL15.glDeleteBuffers(id);   // (unmaps it too)
			return;
		}
		FREE.addFirst(new long[] {id, size});
		while (FREE.size() > KEEP) {
			int old = (int) FREE.removeLast()[0];
			MAPPED.remove(old);
			GL15.glDeleteBuffers(old);
		}
	}

	private static void finish(boolean wait) {
		while (!PENDING.isEmpty()) {
			Pending p = PENDING.peek();
			int s = GL32.glClientWaitSync(p.fence, GL32.GL_SYNC_FLUSH_COMMANDS_BIT, wait ? Long.MAX_VALUE : 0L);
			if (s != GL32.GL_ALREADY_SIGNALED && s != GL32.GL_CONDITION_SATISFIED && s != GL32.GL_WAIT_FAILED) {
				return;
			}
			PENDING.poll();
			GL32.glDeleteSync(p.fence);
			try {
				if (s != GL32.GL_WAIT_FAILED && !p.buffer.isClosed() && p.buffer.memory != null) {
					ByteBuffer dst = p.buffer.memory.duplicate();
					dst.position((int) p.offset).limit((int) (p.offset + p.size));
					ByteBuffer m = MAPPED.get(p.pbo);
					if (m != null) {
						ByteBuffer src = m.duplicate();
						src.position(0).limit((int) p.size);
						dst.put(src);
					} else {
						int pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
						GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, p.pbo);
						GL15.glGetBufferSubData(GL21.GL_PIXEL_PACK_BUFFER, 0L, dst);
						GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pack);
					}
				}
			} finally {
				givePbo(p.pbo, p.size);
			}
			testDone++;
			testWaited += frameNo - p.frame;
			p.done.run();
		}
	}

	public GpuBufferSlice.MappedView mapBuffer(GpuBuffer buffer, boolean read, boolean write) {
		return new GpuBufferSlice.MappedView(buffer.memory.duplicate().clear().order(java.nio.ByteOrder.nativeOrder()));
	}

	public GpuBufferSlice.MappedView mapBuffer(GpuBufferSlice slice, boolean read, boolean write) {
		ByteBuffer d = slice.buffer().memory.duplicate();
		d.position((int) slice.offset()).limit((int) (slice.offset() + slice.length()));
		return new GpuBufferSlice.MappedView(d.slice().order(java.nio.ByteOrder.nativeOrder()));
	}

	public GpuQuery timerQueryBegin() {
		int q = GL15.glGenQueries();
		GL15.glBeginQuery(GL33.GL_TIME_ELAPSED, q);
		return new GpuQuery(q);
	}

	public void timerQueryEnd(GpuQuery q) {
		GL15.glEndQuery(GL33.GL_TIME_ELAPSED);
	}
}
