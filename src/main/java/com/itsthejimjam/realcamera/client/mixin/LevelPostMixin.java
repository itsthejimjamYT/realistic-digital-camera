package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.PhotoControls;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.ShaderPackCompat;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the filter's effect chain into the level render graph, right after the
 * transparency pass and before the "always on top" pass clears the depth buffer — the
 * only point where a post pass can still sample real scene depth. This is the same seam
 * the vanilla transparency and entity-outline chains use, so it also composes correctly
 * when a shader pack is driving the pipeline.
 */
@Mixin(LevelRenderer.class)
public class LevelPostMixin {

	//? if >=1.21.5 {
	@Shadow
	@Final
	private LevelTargetBundle targets;

	@Inject(
			method =
			//? if >=26.3 {
			/*"render",
			*///?} else if >=26.2 {
			"render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
			//?} else
			/*"renderLevel",*/
			at = @At(
					value = "INVOKE",
					//? if >=26.3 {
					/*target = "Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;execute(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder$Inspector;)V"))
					*///?} else if >=26.2 {
					target = "Lnet/minecraft/client/renderer/LevelRenderer;addAlwaysOnTopPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
					//?} else if >=26.1 {
					/*target = "Lnet/minecraft/client/renderer/LevelRenderer;addLateDebugPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Matrix4fc;)V"))
					*///?} else if >=1.21.11 {
					/*target = "Lnet/minecraft/client/renderer/LevelRenderer;addLateDebugPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Matrix4f;)V"))
					*///?} else if >=1.21.9 {
					/*target = "Lnet/minecraft/client/renderer/LevelRenderer;addLateDebugPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/world/phys/Vec3;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/culling/Frustum;)V"))
					*///?} else
					/*target = "Lnet/minecraft/client/renderer/LevelRenderer;addLateDebugPass(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/world/phys/Vec3;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))*/
	private void realcamera$addEffectChain(CallbackInfo ci, @Local FrameGraphBuilder frame) {
		realcamera$chain(frame, this.targets);
	}
	//?} else {
	/*/^ 1.21.1: the level is drawn straight away; the chain runs at the end of it, where the depth is still the scene's
	   (the hand comes later, after its own depth clear), on a frame of the mod's own stand-ins. ^/
	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void realcamera$addEffectChain(CallbackInfo ci) {
		FrameGraphBuilder frame = new FrameGraphBuilder();
		realcamera$chain(frame, new LevelTargetBundle(frame.importExternal("main", Mc.main())));
		frame.execute(com.mojang.blaze3d.resource.GraphicsResourceAllocator.UNPOOLED);
	}
	*///?}

	private static void realcamera$chain(FrameGraphBuilder frame, LevelTargetBundle targets) {
		// With a shader pack active, the pack re-composites after this point and
		// discards writes here — that case is handled by ShaderPackEffectMixin instead.
		// While a long exposure is stacking raw sub-frames, the chain is held off too —
		// each sub-frame must be the raw scene; DoF/grade/grain run once, later, on the
		// developed (averaged) result (see PhotoCapture.developStack).
		if (!FilterSession.isActive()) {
			return;
		}
		if (ShaderPackCompat.shaderPackActive()) {
			// a shader pack: our effects run later, on its finished picture; the depth is copied here, where it
			// still holds everything drawn in the world (players too)
			com.mojang.blaze3d.framegraph.FramePass pass = frame.addPass("realcamera_depth");
			targets.main = pass.readsAndWrites(targets.main);
			com.mojang.blaze3d.resource.ResourceHandle<com.mojang.blaze3d.pipeline.RenderTarget> main = targets.main;
			pass.executes(() -> ShaderPackCompat.captureDepth(Mc.depthTexture(main.get())));
			return;
		}
		if (PhotoCapture.tiling()) {
			// a tiled photo: no effects on the tile; its picture and depth are copied out here, where the depth is
			// still the scene's
			com.mojang.blaze3d.framegraph.FramePass pass = frame.addPass("realcamera_tile");
			targets.main = pass.readsAndWrites(targets.main);
			com.mojang.blaze3d.resource.ResourceHandle<com.mojang.blaze3d.pipeline.RenderTarget> main = targets.main;
			pass.executes(() -> {
				com.mojang.blaze3d.pipeline.RenderTarget t = main.get();
				PhotoCapture.copyTile(Mc.colorTexture(t), Mc.depthTexture(t));
			});
			return;
		}
		if (PhotoCapture.holdsChain()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		PostChain chain;
		boolean sixteen = com.itsthejimjam.realcamera.client.Photo16.wantedNow();
		try {
			chain = sixteen ? com.itsthejimjam.realcamera.client.Photo16.chain("dof") : Mc.postChain(PhotoControls.id("dof"), LevelTargetBundle.MAIN_TARGETS);
		} catch (Throwable t) {
			PhotoControls.LOGGER.error("[Photo Mode] dof post chain failed to load", t);
			return;
		}
		if (chain != null) {
			FilterSession.pushParams(chain);
			int w = Mc.main().width;
			int h = Mc.main().height;
			com.mojang.blaze3d.framegraph.FramePass t0 = frame.addPass("realcamera_time0");
			targets.main = t0.readsAndWrites(targets.main);
			t0.executes(com.itsthejimjam.realcamera.client.GpuTimer::begin);
			if (sixteen) {
				com.itsthejimjam.realcamera.client.Photo16.addToFrame(chain, frame, w, h, targets);
			} else {
				chain.addToFrame(frame, w, h, targets);
			}
			if (com.itsthejimjam.realcamera.client.AutoFocus.wantsProbe()) {
				com.itsthejimjam.realcamera.client.AutoFocus.addToFrame(frame, w, h, targets);
			}
			com.mojang.blaze3d.framegraph.FramePass t1 = frame.addPass("realcamera_time1");
			targets.main = t1.readsAndWrites(targets.main);
			t1.executes(com.itsthejimjam.realcamera.client.GpuTimer::end);
			if (w == PhotoCapture.overrideWidth() && h == PhotoCapture.overrideHeight()) {
				PhotoCapture.markChainReady();
			}
		}
	}
}
