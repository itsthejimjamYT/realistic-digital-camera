package com.itsthejimjam.realcamera.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

/**
 * Reflective bridge to a shader-pack rendering pipeline. The pipeline is not a compile
 * or runtime dependency — pack detection and scene-depth access both go through
 * reflection against its public API, so the mod runs fine with or without one.
 *
 * <p>The fully-qualified class names below are that public API, resolved by string at
 * runtime; there is no build- or load-time link to it.
 */
public final class ShaderPackCompat {
	private static Boolean present;
	private static Object apiInstance;
	private static Method isShaderPackInUse;
	private static Method isReverseZ;                 // newer Iris only; null = the pack's depth is 0 near, 1 far

	private static Method getPipelineManager;
	private static Method getPipelineNullable;
	private static Class<?> pipelineClass;
	private static Field renderTargetsField;
	private static Method getDepthTexture;             // depthtex0: full, cleared each frame
	private static Method getDepthTextureNoTranslucents; // depthtex1: solid geometry, stable
	private static Method getDepthTextureNoHand;         // depthtex2: solid, no hand
	private static boolean reflectReady;

	private ShaderPackCompat() {
	}

	private static synchronized void init() {
		if (present != null) {
			return;
		}
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			apiInstance = api.getMethod("getInstance").invoke(null);
			isShaderPackInUse = api.getMethod("isShaderPackInUse");
			present = Boolean.TRUE;
			PhotoControls.LOGGER.info("[Photo Mode] shader-pack API found");
		} catch (Throwable t) {
			present = Boolean.FALSE;
			PhotoControls.LOGGER.warn("[Photo Mode] shader-pack API not found: {}", t.toString());
			return;
		}
		try {
			isReverseZ = apiInstance.getClass().getMethod("isReverseZDuringShaders");
		} catch (Throwable t) {
			isReverseZ = null;
		}
		try {
			// Iris / Oculus for 1.18.2 and 1.19.2 still have these under their old names
			boolean old = false;
			Class<?> loader;
			try {
				loader = Class.forName("net.irisshaders.iris.Iris");
			} catch (ClassNotFoundException e) {
				loader = Class.forName("net.coderbot.iris.Iris");
				old = true;
			}
			getPipelineManager = loader.getMethod("getPipelineManager");
			Class<?> pm = Class.forName(old ? "net.coderbot.iris.pipeline.PipelineManager" : "net.irisshaders.iris.pipeline.PipelineManager");
			getPipelineNullable = pm.getMethod("getPipelineNullable");
			pipelineClass = Class.forName(old ? "net.coderbot.iris.pipeline.newshader.NewWorldRenderingPipeline" : "net.irisshaders.iris.pipeline.IrisRenderingPipeline");
			renderTargetsField = pipelineClass.getDeclaredField("renderTargets");
			renderTargetsField.setAccessible(true);
			Class<?> rt = Class.forName(old ? "net.coderbot.iris.rendertarget.RenderTargets" : "net.irisshaders.iris.targets.RenderTargets");
			getDepthTexture = rt.getMethod("getDepthTexture");
			getDepthTextureNoTranslucents = rt.getMethod("getDepthTextureNoTranslucents");
			getDepthTextureNoHand = rt.getMethod("getDepthTextureNoHand");
			reflectReady = true;
			PhotoControls.LOGGER.info("[Photo Mode] shader-pack depth reflection ready");
		} catch (Throwable t) {
			reflectReady = false;
			PhotoControls.LOGGER.warn("[Photo Mode] shader-pack depth reflection failed: {}", t.toString());
		}
	}

	private static Boolean reversedLast;

	/**
	 * The scene's depth with a shader pack is the game's own kind (1 at the camera, 0 far). Iris turned it round to
	 * 0 near / 1 far up to 1.11.2; since 1.11.4 (game 26.2) and 1.12 it keeps the game's and says so in its API.
	 */
	public static boolean packDepthReversed() {
		init();
		boolean r = false;
		if (isReverseZ != null) {
			try {
				r = (Boolean) isReverseZ.invoke(apiInstance);
			} catch (Throwable t) {
				isReverseZ = null;
			}
		}
		if (reversedLast == null || reversedLast != r) {
			reversedLast = r;
			PhotoControls.LOGGER.info("[Photo Mode] shader-pack depth: {}", r ? "1 near, 0 far" : "0 near, 1 far");
		}
		return r;
	}

	/** The effect chain that reads the pack's kind of depth. */
	public static String chainName() {
		return packDepthReversed() ? "dof" : "dof_shaderpack";
	}

	private static boolean activeLogged;

	/** True only when a shader-pack renderer is installed AND a pack is currently loaded. */
	public static boolean shaderPackActive() {
		init();
		boolean result;
		if (!present) {
			result = false;
		} else {
			try {
				result = (Boolean) isShaderPackInUse.invoke(apiInstance);
			} catch (Throwable t) {
				result = false;
				if (!activeLogged) {
					PhotoControls.LOGGER.warn("[Photo Mode] isShaderPackInUse threw: {}", t.toString());
				}
			}
		}
		if (!activeLogged) {
			activeLogged = true;
			PhotoControls.LOGGER.info("[Photo Mode] shaderPackActive() = {} (apiPresent={})", result, present);
		}
		return result;
	}

	/** Which shader-pack depth buffer to sample. */
	public enum DepthKind { FULL, NO_TRANSLUCENTS, NO_HAND }

	/**
	 * FULL since 2026-12-12 = our own copy of the game's depth, taken right after the world is drawn
	 * ({@link #captureDepth}). Measured with Alpha Piscium: players are in neither of the pack's spare depth
	 * pictures (focus and lights went through them), and the pack's "full" depth is already cleared by the time our
	 * effects run. NO_TRANSLUCENTS / NO_HAND = the pack's own pictures, kept for comparing.
	 */
	public static DepthKind depthKind = DepthKind.FULL;

	private static GpuTexture ownDepth;
	private static long ownDepthFrame = -1, frameNow;

	/** From the frame's end hook: a new frame begins. */
	public static void nextFrame() {
		frameNow++;
	}

	/** From the world's frame graph, after everything in the world is drawn and before the game clears depth. */
	public static void captureDepth(GpuTexture depth) {
		if (depth == null || !TileBlit.usable(depth)) {
			return;
		}
		try {
			int w = depth.getWidth(0), h = depth.getHeight(0);
			if (ownDepth == null || ownDepth.isClosed() || ownDepth.getWidth(0) != w || ownDepth.getHeight(0) != h
					|| ownDepth.getFormat() != depth.getFormat()) {
				if (ownDepth != null && !ownDepth.isClosed()) {
					ownDepth.close();
				}
				ownDepth = Mc.edges(RenderSystem.getDevice().createTexture("realcamera scene depth",
						GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, depth.getFormat(), w, h, 1, 1));
			}
			TileBlit.copy(depth, ownDepth, 0, 0, 0, 0, w, h);
			ownDepthFrame = frameNow;
		} catch (Throwable t) {
			ownDepthFrame = -1;
			if (!copyWarned) {
				copyWarned = true;
				PhotoControls.LOGGER.warn("[Photo Mode] could not copy the scene depth: {}", t.toString());
			}
		}
	}

	private static boolean copyWarned;

	/** The shader pack's current scene depth texture, or null if unavailable. */
	public static GpuTexture sceneDepthTexture() {
		if (depthKind == DepthKind.FULL && ownDepth != null && !ownDepth.isClosed() && ownDepthFrame == frameNow) {
			return ownDepth;
		}
		init();
		if (!reflectReady) {
			return null;
		}
		try {
			Object manager = getPipelineManager.invoke(null);
			Object pipeline = getPipelineNullable.invoke(manager);
			if (pipeline == null || !pipelineClass.isInstance(pipeline)) {
				return null;
			}
			Object targets = renderTargetsField.get(pipeline);
			if (targets == null) {
				return null;
			}
			Method m = switch (depthKind) {
				case FULL -> getDepthTextureNoTranslucents;   // no copy of our own this frame
				case NO_TRANSLUCENTS -> getDepthTextureNoTranslucents;
				case NO_HAND -> getDepthTextureNoHand;
			};
			//? if >=1.21.2 {
			return (GpuTexture) m.invoke(targets);
			//?} else {
			/*// Iris for 1.21.1 hands out OpenGL ids: an int, or its DepthTexture holding one
			Object d = m.invoke(targets);
			int id = d instanceof Integer i ? i : d == null ? 0 : (Integer) d.getClass().getMethod("getTextureId").invoke(d);
			return id == 0 ? null : com.mojang.blaze3d.opengl.GlTexture.of(id, "iris depth");
			*///?}
		} catch (Throwable t) {
			return null;
		}
	}

	private static GpuTextureView cachedView;
	private static boolean debugLogged;

	/**
	 * A fresh texture view of the shader pack's current scene depth. Rebuilt every call
	 * rather than cached: the pack resizes its targets in place on a framebuffer change,
	 * and a cached view then points at a stale binding.
	 */
	public static GpuTextureView sceneDepthView() {
		GpuTexture tex = sceneDepthTexture();
		if (!debugLogged) {
			debugLogged = true;
			if (tex == null) {
				PhotoControls.LOGGER.warn("[Photo Mode] sceneDepthTexture() == null (reflectReady={})", reflectReady);
			} else {
				PhotoControls.LOGGER.info("[Photo Mode] shader-pack depth texture {} {}x{} fmt={}",
						tex.getLabel(), tex.getWidth(0), tex.getHeight(0), tex.getFormat());
			}
		}
		if (tex == null) {
			return null;
		}
		try {
			if (cachedView != null && !cachedView.isClosed()) {
				cachedView.close();
			}
			cachedView = RenderSystem.getDevice().createTextureView(tex);
			return cachedView;
		} catch (Throwable t) {
			PhotoControls.LOGGER.warn("[Photo Mode] createTextureView on shader-pack depth failed: {}", t.toString());
			return null;
		}
	}
}
