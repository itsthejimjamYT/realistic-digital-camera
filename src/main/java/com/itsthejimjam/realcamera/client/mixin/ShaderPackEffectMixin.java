package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.ExposureParams;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.HdrCapture;
import com.itsthejimjam.realcamera.client.PhotoControls;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.ShaderPackCompat;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.textures.GpuTextureView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs the filter's effect chain for the shader-pack path, injected at the end of
 * {@code GameRenderer.render} just before the GUI is drawn (before 1.21.6: at the depth clear that starts the GUI) — so the DoF / grade / grain
 * land on the composited level but never on the HUD.
 */
@Mixin(GameRenderer.class)
public class ShaderPackEffectMixin {

	//? if >=1.21.5 {
	@Shadow
	@Final
	private CrossFrameResourcePool resourcePool;
	//?} else
	/*private final CrossFrameResourcePool resourcePool = CrossFrameResourcePool.SHARED;*/

	/** Before the frame renders, grow the real OS window to the capture size (once per shot). */
	//? if >=26.3 {
	/*@Inject(method = "render", at = @At("HEAD"))
	*///?} else
	@Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At("HEAD"))
	private void realcamera$sizeWindow(CallbackInfo ci) {
		if (PhotoCapture.wantsBigFrame()) {
			PhotoCapture.ensureWindowSized();
		}
	}

	@Inject(
			//? if >=26.3 {
			/*method = "render",
			*///?} else
			method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
			at = @At(
					value = "INVOKE",
					//? if >=26.2 {
					target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
					//?} else if >=1.21.6 {
					/*target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
					*///?} else if >=1.21.2 {
					/*target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(I)V", ordinal = 0))
					*///?} else
					/*target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V", ordinal = 0))*/
	private void realcamera$afterLevel(CallbackInfo ci) {
		if (FilterSession.isActive() && PhotoCapture.tiling()) {
			Minecraft client = Minecraft.getInstance();
			boolean withPack = ShaderPackCompat.shaderPackActive();
			if (withPack) {
				PhotoCapture.copyTile(Mc.colorTexture(Mc.main()),
						ShaderPackCompat.sceneDepthTexture());
			}
			if (PhotoCapture.wantsFinal()) {
				PostChain all = null;
				try {
					all = com.itsthejimjam.realcamera.client.Photo16.wantedNow()
							? com.itsthejimjam.realcamera.client.Photo16.chain(withPack ? ShaderPackCompat.chainName() : "dof")
							: Mc.postChain(PhotoControls.id(withPack ? ShaderPackCompat.chainName() : "dof"),
									LevelTargetBundle.MAIN_TARGETS);
				} catch (Throwable t) {
					PhotoControls.LOGGER.error("[Photo Mode] effect chain failed to load for the tiled photo", t);
				}
				PhotoCapture.runFinal(all);
			}
			return;
		}
		if (!FilterSession.isActive() || PhotoCapture.holdsChain()) {
			return;
		}
		if (!FilterSession.afterLevelLogged) {
			FilterSession.afterLevelLogged = true;
			PhotoControls.LOGGER.info("[Photo Mode] ShaderPackEffectMixin.afterLevel is running");
		}
		if (!ShaderPackCompat.shaderPackActive()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		PostChain chain;
		boolean sixteen = com.itsthejimjam.realcamera.client.Photo16.wantedNow();
		try {
			chain = sixteen ? com.itsthejimjam.realcamera.client.Photo16.chain(ShaderPackCompat.chainName()) : Mc.postChain(PhotoControls.id(ShaderPackCompat.chainName()), LevelTargetBundle.MAIN_TARGETS);
		} catch (Throwable t) {
			if (!FilterSession.shaderPathLogged) {
				FilterSession.shaderPathLogged = true;
				PhotoControls.LOGGER.error("[Photo Mode] dof_shaderpack post chain failed to load", t);
			}
			return;
		}
		GpuTextureView sceneDepth = ShaderPackCompat.sceneDepthView();
		if (!FilterSession.shaderPathLogged) {
			FilterSession.shaderPathLogged = true;
			PhotoControls.LOGGER.info("[Photo Mode] shader-pack path: chain={} sceneDepth={}",
					chain != null, sceneDepth != null);
		}

		if (chain != null && sceneDepth != null) {
			FilterSession.pushParams(chain);
			FilterSession.setDepthViewOverride(sceneDepth);
			com.itsthejimjam.realcamera.client.GpuTimer.begin();
			try {
				if (com.itsthejimjam.realcamera.client.AutoFocus.wantsProbe()) {
					com.itsthejimjam.realcamera.client.AutoFocus.process(Mc.main(), this.resourcePool);
				}
				if ((PhotoCapture.wantsRawFile() || PhotoCapture.wantsHdrMerge())
						&& Mc.main().width == PhotoCapture.overrideWidth() && Mc.main().height == PhotoCapture.overrideHeight()) {
					// The RAW file / HDR merge take the scene here, the last point of the frame where it is still
					// ungraded; only at the photo's final size, or their big buffers would be made anew at every size
					// the window passes through. A long exposure's develop phase reads the stacked picture, as the
					// chain does.
					//? if >=26.2 {
					GpuTextureView stackedView = FilterSession.colorViewOverride();
					HdrCapture.capture(stackedView != null ? stackedView : Mc.main().getColorTextureView(),
							Mc.main().width, Mc.main().height, sceneDepth,
							ExposureParams.exposureMultiplier(FilterSession.getAperture(), FilterSession.getShutterSeconds(),
									FilterSession.getIso(), FilterSession.getExposureComp(), FilterSession.ndStops()),
							ExposureParams.whiteBalanceShift(FilterSession.getWhiteBalance()));
					//?}
				}
				if (sixteen) {
					com.itsthejimjam.realcamera.client.Photo16.process(chain, Mc.main(), this.resourcePool);
				} else {
					chain.process(Mc.main(), this.resourcePool);
				}
			} finally {
				com.itsthejimjam.realcamera.client.GpuTimer.end();
				FilterSession.setDepthViewOverride(null);
			}
			// Only let a capture grab once the framebuffer AND the real OS window have both
			// reached the target size — otherwise a pack composites its sky at the wrong
			// scale, or DoF samples a stale-sized depth, and it drops out of the shot.
			int mw = Mc.main().width;
			int mh = Mc.main().height;
			var depthTex = ShaderPackCompat.sceneDepthTexture();
			Window win = mc.getWindow();
			boolean realWindowBig = Math.abs(win.getScreenWidth() - mw) <= 8
					&& Math.abs(win.getScreenHeight() - mh) <= 8;
			if (mw == PhotoCapture.overrideWidth() && mh == PhotoCapture.overrideHeight() && realWindowBig
					&& depthTex != null && depthTex.getWidth(0) == mw && depthTex.getHeight(0) == mh) {
				PhotoCapture.markChainReady();
			}
		}
	}

	/** After realcamera$afterLevel (declared later, so it runs later): the finished picture, with no menu or text on it yet.
	 *  At the end of the frame the open menu's dark windows were metered too and raised the auto exposure. */
	@Inject(
			//? if >=26.3 {
			/*method = "render",
			*///?} else
			method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
			at = @At(
					value = "INVOKE",
					//? if >=26.2 {
					target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
					//?} else if >=1.21.6 {
					/*target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
					*///?} else if >=1.21.2 {
					/*target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(I)V", ordinal = 0))
					*///?} else
					/*target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V", ordinal = 0))*/
	private void realcamera$meter(CallbackInfo ci) {
		if (FilterSession.isActive() && !PhotoCapture.wantsBigFrame()) {
			com.itsthejimjam.realcamera.client.Histogram.maybeSample(Mc.main());
		}
	}
}
