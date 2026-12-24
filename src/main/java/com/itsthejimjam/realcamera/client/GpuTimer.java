package com.itsthejimjam.realcamera.client;

import java.util.OptionalLong;

//? if >=26.2 {
import com.mojang.blaze3d.systems.GpuQueryPool;
//?} else if >=1.21.11 || <1.21.5 {
/*import com.mojang.blaze3d.systems.GpuQuery;
*///?}
import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The FPS box's "PM n ms" (spec 4, Zelda's LastGpuMs): how long the GPU spends on photomode's effects a frame, from
 * two GPU timestamps around them. Results are read a few frames later (never waits for the GPU); smoothed.
 */
public final class GpuTimer {
	private GpuTimer() {
	}

	private static final int SLOTS = 4;
	//? if >=26.2 {
	private static GpuQueryPool pool;
	//?} else if >=1.21.11 || <1.21.5 {
	/*private static final GpuQuery[] query = new GpuQuery[SLOTS];
	*///?} else
	/*private static final GlQuery[] query = new GlQuery[SLOTS];*/
	private static final boolean[] pending = new boolean[SLOTS];
	private static int slot;
	private static boolean open;
	private static double smoothMs = -1.0;
	private static long lastUse;

	/** Before photomode's passes (render thread). */
	public static void begin() {
		try {
			//? if >=26.2 {
			if (pool == null) {
				pool = RenderSystem.getDevice().createTimestampQueryPool(SLOTS * 2);
			}
			//?}
			collect();
			slot = (slot + 1) % SLOTS;
			if (pending[slot]) {
				return;   // the GPU is more than SLOTS frames behind: skip this frame
			}
			//? if >=26.2 {
			RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, slot * 2);
			//?} else if >=1.21.11 || <1.21.5 {
			/*if (org.lwjgl.opengl.GL15.glGetQueryi(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED, org.lwjgl.opengl.GL15.GL_CURRENT_QUERY) != 0) {
				return;   // the game measures this frame itself (F3): only one such query at a time
			}
			query[slot] = RenderSystem.getDevice().createCommandEncoder().timerQueryBegin();
			*///?} else
			/*query[slot] = GlQuery.begin();*/
			open = true;
		} catch (Throwable t) {
			open = false;
		}
	}

	/** After photomode's passes. */
	public static void end() {
		if (!open) {
			return;
		}
		open = false;
		try {
			//? if >=26.2 {
			RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, slot * 2 + 1);
			//?} else if >=1.21.11 || <1.21.5 {
			/*RenderSystem.getDevice().createCommandEncoder().timerQueryEnd(query[slot]);
			*///?} else
			/*query[slot].end();*/
			pending[slot] = true;
			lastUse = System.currentTimeMillis();
		} catch (Throwable t) {
			// no timing this frame
		}
	}

	private static void collect() {
		for (int i = 0; i < SLOTS; i++) {
			if (!pending[i]) {
				continue;
			}
			//? if >=26.2 {
			OptionalLong a = pool.getValue(i * 2);
			OptionalLong b = pool.getValue(i * 2 + 1);
			if (a.isEmpty() || b.isEmpty()) {
				continue;
			}
			double ms = Math.max(0L, b.getAsLong() - a.getAsLong()) / 1.0e6;
			//?} else {
			/*OptionalLong a = query[i].getValue();
			if (a.isEmpty()) {
				continue;
			}
			query[i].close();
			double ms = a.getAsLong() / 1.0e6;
			*///?}
			pending[i] = false;
			smoothMs = smoothMs < 0 ? ms : smoothMs * 0.9 + ms * 0.1;
		}
	}

	//? if >=1.21.5 && <1.21.11 {
	/*// 1.21.5 .. 1.21.10 have no timer queries of their own (OpenGL only): a GL_TIME_ELAPSED query.
	static final class GlQuery {
		private final int id;
		private boolean closed;

		private GlQuery(int id) {
			this.id = id;
		}

		static GlQuery begin() {
			if (org.lwjgl.opengl.GL15.glGetQueryi(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED, org.lwjgl.opengl.GL15.GL_CURRENT_QUERY) != 0) {
				throw new IllegalStateException("the game measures this frame itself (F3)");   // begin() skips the frame
			}
			GlQuery q = new GlQuery(org.lwjgl.opengl.GL15.glGenQueries());
			org.lwjgl.opengl.GL15.glBeginQuery(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED, q.id);
			return q;
		}

		void end() {
			org.lwjgl.opengl.GL15.glEndQuery(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED);
		}

		OptionalLong getValue() {
			if (closed || org.lwjgl.opengl.GL15.glGetQueryObjecti(id, org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
				return OptionalLong.empty();
			}
			return OptionalLong.of(org.lwjgl.opengl.GL33.glGetQueryObjecti64(id, org.lwjgl.opengl.GL15.GL_QUERY_RESULT));
		}

		void close() {
			if (!closed) {
				closed = true;
				org.lwjgl.opengl.GL15.glDeleteQueries(id);
			}
		}
	}
	*///?}

	/** Smoothed milliseconds, or -1 when nothing was timed in the last second. */
	public static double ms() {
		return System.currentTimeMillis() - lastUse > 1000L ? -1.0 : smoothMs;
	}
}
