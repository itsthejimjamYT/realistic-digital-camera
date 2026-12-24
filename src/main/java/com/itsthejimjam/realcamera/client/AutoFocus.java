package com.itsthejimjam.realcamera.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.itsthejimjam.realcamera.client.mixin.PostChainAccessor;
import com.itsthejimjam.realcamera.client.mixin.PostPassAccessor;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Autofocus as the Zelda build does it (spec 7b.6, PhotoControls.cpp UpdateFocusLock): the distance at the + mark is
 * measured once and HELD. Zooming keeps it; moving or turning the camera, or moving the + mark, lets go (the blur then
 * focuses at the mark every frame, as before); it is measured again once the camera has been still for 0.25 s, and not
 * while it stands still. A Studio character appearing, going or moving lets go too (measured again 0.5 s later). While
 * the Replay timeline plays it focuses every frame. A new focus point (F, a click) is measured at once and says
 * "Focus <distance>".
 *
 * The measuring is a depth probe: a one-pixel pass (post_effect/afprobe.json) writes the raw depth under the + mark
 * into a 1x1 picture of ours, which is read back (the game's GPU layer cannot read a depth picture back directly).
 */
public final class AutoFocus {
	private AutoFocus() {
	}

	public static final Identifier AF_ID = PhotoControls.id("af");
	public static final Set<Identifier> TARGETS = Set.of(PostChain.MAIN_TARGET_ID, AF_ID);

	private static float lockM;                  // held distance in blocks (= metres); 0 = none
	private static double[] lockPose, lastPose;  // x, y, z, yaw, pitch, roll
	private static float lockU, lockV;
	private static double stillSince, nextMeasure;
	private static boolean notifyPending;
	private static boolean probeWanted;
	private static boolean probeInFlight;
	private static double probeSince;

	/** A reading that never came back (an error, a resource reload in between) must not end autofocus for good. */
	private static boolean waiting() {
		if (probeInFlight && now() - probeSince > 2.0) {   // 2 s: this mod's choice
			probeInFlight = false;
		}
		return probeInFlight;
	}

	private static RenderTarget target;
	private static GpuBuffer uniform;
	private static final ByteBuffer SCRATCH = MemoryUtil.memAlloc(16);
	/** Test: the last distance measured. */
	public static volatile float lastMeasured = -1.0f;

	private static double now() {
		return System.nanoTime() / 1.0e9;
	}

	/** The held distance in blocks, or 0 (then the blur focuses at the + mark each frame). */
	public static float held() {
		return lockM;
	}

	/** A new focus point (F, a click, the menu's focus key): measured at once, and the distance is said. */
	public static void newPoint() {
		lockM = 0.0f;
		notifyPending = true;
		probeWanted = true;
	}

	/** Each frame the camera is up (FilterSession.pushParams). */
	public static void update() {
		Minecraft mc = Minecraft.getInstance();
		Camera cam = Mc.camera();
		if (!FilterSession.isActive() || cam == null || !cam.isInitialized() || FilterSession.focusManual()) {
			lockM = 0.0f;
			notifyPending = false;
			return;
		}
		if (notifyPending) {
			return;   // a new point is being measured: that sets the lock
		}
		if (PhotoCapture.wantsBigFrame()) {
			return;   // a photo is being taken: keep what is held
		}
		double t = now();
		double[] p = {McWorld.camPos(cam).x, McWorld.camPos(cam).y, McWorld.camPos(cam).z, McWorld.camYaw(cam), McWorld.camPitch(cam)};
		if (lastPose == null || moved(p, lastPose)) {
			stillSince = t;
		}
		lastPose = p;
		if (lockM > 0.0f && (moved(p, lockPose) || FilterSession.getFocusU() != lockU || FilterSession.getFocusV() != lockV)) {
			lockM = 0.0f;
		}
		if (lockM > 0.0f || t - stillSince < 0.25 || t < nextMeasure || waiting()) {
			return;
		}
		probeWanted = true;
	}

	private static boolean moved(double[] a, double[] b) {
		double d = Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]);
		return d > 1e-3 || Math.abs(a[3] - b[3]) > 0.02 || Math.abs(a[4] - b[4]) > 0.02;
	}

	public static boolean wantsProbe() {
		return probeWanted && !waiting() && FilterSession.isActive();
	}

	private static PostChain chain() {
		try {
			return Mc.postChain(PhotoControls.id("afprobe"), TARGETS);
		} catch (Throwable t) {
			PhotoControls.LOGGER.error("[Photo Mode] autofocus probe chain failed to load", t);
			return null;
		}
	}

	private static RenderTarget ensureTarget() {
		if (target == null) {
			target = Mc.target("realcamera autofocus probe", 1, 1, false);
		}
		return target;
	}

	private static void pushProbe(PostChain chain) {
		for (PostPass pass : ((PostChainAccessor) chain).realcamera$passes()) {
			Map<String, GpuBuffer> uniforms = ((PostPassAccessor) pass).realcamera$customUniforms();
			GpuBuffer current = uniforms.get("AfProbe");
			if (current == null) {
				continue;
			}
			if (uniform == null || uniform.isClosed()) {   // closed with its chain: resource packs were reloaded
				uniform = Mc.buffer(() -> "realcamera AfProbe",
						GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 16L);
			}
			if (current != uniform) {
				uniforms.put("AfProbe", uniform);
				current.close();
			}
		}
		SCRATCH.clear();
		Std140Builder.intoBuffer(SCRATCH).putVec4(FilterSession.getFocusU(), FilterSession.getFocusV(), 0.0f, 0.0f);
		SCRATCH.rewind();
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniform.slice(), SCRATCH);
	}

	private static PostChain.TargetBundle bundle(FrameGraphBuilder frame, PostChain.TargetBundle main) {
		ResourceHandle<RenderTarget> af = frame.importExternal("realcamera_af", ensureTarget());
		return new PostChain.TargetBundle() {
			private ResourceHandle<RenderTarget> probe = af;

			@Override
			public void replace(Identifier id, ResourceHandle<RenderTarget> handle) {
				if (AF_ID.equals(id)) {
					probe = handle;
				} else {
					main.replace(id, handle);
				}
			}

			@Override
			public ResourceHandle<RenderTarget> get(Identifier id) {
				return AF_ID.equals(id) ? probe : main.get(id);
			}
		};
	}

	/** In the level's frame graph (no shader pack): the probe pass, then the read-back once it has run. */
	public static void addToFrame(FrameGraphBuilder frame, int w, int h, PostChain.TargetBundle main) {
		PostChain c = chain();
		if (c == null) {
			return;
		}
		pushProbe(c);
		float[] map = depthMapping(!Mc.reversedDepth());
		probeWanted = false;
		probeInFlight = true;
		probeSince = now();
		// 1.21.5 .. 1.21.9: the probe draws with its own vertex shader (shaders/post/probequad.vsh), so the size
		// given here stays the window's: it goes into the projection buffer every chain of the frame shares.
		c.addToFrame(frame, w, h, bundle(frame, main));
		com.mojang.blaze3d.framegraph.FramePass read = frame.addPass("realcamera_af_read");
		read.disableCulling();
		read.executes(() -> readBack(map));
	}

	/** Shader pack path: run on its own, with the pack's scene depth as the depth input (set by the caller). */
	public static void process(RenderTarget mainTarget, GraphicsResourceAllocator alloc) {
		PostChain c = chain();
		if (c == null) {
			return;
		}
		pushProbe(c);
		float[] map = depthMapping(!ShaderPackCompat.packDepthReversed());
		probeWanted = false;
		probeInFlight = true;
		probeSince = now();
		FrameGraphBuilder frame = new FrameGraphBuilder();
		PostChain.TargetBundle main = PostChain.TargetBundle.of(PostChain.MAIN_TARGET_ID, frame.importExternal("main", mainTarget));
		// 1.21.5 .. 1.21.9: the probe draws with its own vertex shader (shaders/post/probequad.vsh), so the size
		// given here stays the window's: it goes into the projection buffer every chain of the frame shares.
		c.addToFrame(frame, mainTarget.width, mainTarget.height, bundle(frame, main));
		frame.execute(alloc);
		readBack(map);
	}

	/** A, B and the kind of depth: distance = B / (t + A), t = depth (1 near) or 1 - depth (0 near: older games, most shader packs). */
	static float[] depthMapping(boolean pack) {
		Matrix4f proj = Mc.projection();
		boolean glKind = proj.m32() < 0.0f;
		float a = glKind ? (-proj.m22() - 1.0f) * 0.5f : proj.m22();
		float b = glKind ? -proj.m32() * 0.5f : proj.m32();
		return new float[] {a, b, pack ? 1.0f : 0.0f};
	}

	private static void readBack(float[] map) {
		RenderTarget t = target;
		GpuBuffer buffer = Mc.buffer(() -> "realcamera autofocus read",
				GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, 4L);
		Mc.copyToBuffer(Mc.colorTexture(t), buffer, () -> {
			float[] raw = new float[1];
			try {
				Mc.read(buffer, data -> raw[0] = Float.intBitsToFloat(data.duplicate().order(ByteOrder.LITTLE_ENDIAN).getInt(0)));
			} finally {
				buffer.close();
			}
			probeInFlight = false;
			measured(raw[0], map);
		});
	}

	private static void measured(float raw, float[] map) {
		boolean pack = map[2] > 0.5f;
		float m;
		if (!Float.isFinite(raw) || (pack ? raw > 0.999995f : raw < 1e-9f)) {
			m = 100000.0f;   // the sky: infinity, as a camera's autofocus would settle
		} else {
			float tt = pack ? 1.0f - raw : raw;
			m = map[1] / Math.max(tt + map[0], 1e-9f);
			m = Math.max(0.15f, Math.min(250.0f, m));
		}
		lastMeasured = m;
		Camera cam = Mc.camera();
		lockM = m;
		lockPose = cam == null ? new double[5]
				: new double[] {McWorld.camPos(cam).x, McWorld.camPos(cam).y, McWorld.camPos(cam).z, McWorld.camYaw(cam), McWorld.camPitch(cam)};
		lastPose = lockPose;
		lockU = FilterSession.getFocusU();
		lockV = FilterSession.getFocusV();
		nextMeasure = now() + 0.5;
		if (notifyPending) {
			notifyPending = false;
			Toast.show("Focus " + label(m));
		}
	}

	/** Zelda's FocusLabel: "0.4 m" under 1 m; above, rounded to 0.01 m (under 10), 0.1 m (under 100), else 1 m. */
	public static String label(double m) {
		if (m <= 0 || m >= 5e4) {
			return "infinity";
		}
		if (m < 1.0) {
			return String.format(Locale.ROOT, "%.1f m", m);
		}
		double r = m < 10 ? Math.round(m * 100) / 100.0 : m < 100 ? Math.round(m * 10) / 10.0 : Math.round(m);
		String s = r == Math.rint(r) ? String.format(Locale.ROOT, "%d", (long) r) : String.valueOf(r);
		return s + " m";
	}
}
