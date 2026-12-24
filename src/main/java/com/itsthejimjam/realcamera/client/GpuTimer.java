package com.itsthejimjam.realcamera.client;

import java.util.OptionalLong;

//? if >=26.2 {
import com.mojang.blaze3d.systems.GpuQueryPool;
//?}
import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The FPS box's "PM n ms" (spec 4, Zelda's LastGpuMs): how long the GPU spends on the camera's effects a frame, from
 * two GPU timestamps around them. Results are read a few frames later (never waits for the GPU); smoothed.
 */
public final class GpuTimer {
	private GpuTimer() {
	}

	private static final int SLOTS = 4;
	//? if >=26.2 {
	private static GpuQueryPool pool;
	//?} else
	/*private static final GlQuery[] query = new GlQuery[SLOTS];*/
	private static final boolean[] pending = new boolean[SLOTS];
	private static int slot;
	private static boolean open;
	private static double smoothMs = -1.0;
	private static long lastUse;

	/** Before our passes (render thread). */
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
			//?} else
			/*query[slot] = GlQuery.begin();*/
			open = true;
		} catch (Throwable t) {
			open = false;
		}
	}

	/** After our passes. */
	public static void end() {
		if (!open) {
			return;
		}
		open = false;
		try {
			//? if >=26.2 {
			RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, slot * 2 + 1);
			//?} else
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

	//? if <26.2 {
	/*// Two points in time, not a GL_TIME_ELAPSED stretch: only one of those can run at once, and the game's own (F3 screen)
	// and Iris's got in each other's way with ours (Photomode 1.0.2: errors in every frame, focus and lights off on characters).
	static final class GlQuery {
		private final int from = org.lwjgl.opengl.GL15.glGenQueries(), to = org.lwjgl.opengl.GL15.glGenQueries();

		static GlQuery begin() {
			GlQuery q = new GlQuery();
			org.lwjgl.opengl.GL33.glQueryCounter(q.from, org.lwjgl.opengl.GL33.GL_TIMESTAMP);
			return q;
		}

		void end() {
			org.lwjgl.opengl.GL33.glQueryCounter(to, org.lwjgl.opengl.GL33.GL_TIMESTAMP);
		}

		OptionalLong getValue() {
			if (org.lwjgl.opengl.GL15.glGetQueryObjecti(to, org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
				return OptionalLong.empty();
			}
			return OptionalLong.of(org.lwjgl.opengl.GL33.glGetQueryObjecti64(to, org.lwjgl.opengl.GL15.GL_QUERY_RESULT)
					- org.lwjgl.opengl.GL33.glGetQueryObjecti64(from, org.lwjgl.opengl.GL15.GL_QUERY_RESULT));
		}

		void close() {
			org.lwjgl.opengl.GL15.glDeleteQueries(from);
			org.lwjgl.opengl.GL15.glDeleteQueries(to);
		}
	}
	*///?}

	/** Smoothed milliseconds, or -1 when nothing was timed in the last second. */
	public static double ms() {
		return System.currentTimeMillis() - lastUse > 1000L ? -1.0 : smoothMs;
	}
}
