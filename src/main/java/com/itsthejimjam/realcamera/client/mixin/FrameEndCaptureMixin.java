package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.mojang.blaze3d.pipeline.RenderTarget;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ends of {@code Minecraft.renderFrame}. At HEAD, before anything (including the HUD)
 * renders this frame, decide whether a long exposure will sample it — see
 * {@code PhotoCapture.beginFrame()}. At TAIL, {@code minecraft:main} now holds the final
 * composited image (after any shader pack's late sky/cloud pass), before it's blitted to
 * the window: a pending high-res capture is grabbed here; the live histogram and meter
 * read the picture earlier, before the interface is drawn (ShaderPackEffectMixin).
 */
@Mixin(Minecraft.class)
public class FrameEndCaptureMixin {

	//? if >=26.1 {
	@Inject(method = "renderFrame(Z)V", at = @At("HEAD"))
	//?} else
	/*@Inject(method = "runTick(Z)V", at = @At("HEAD"))*/
	private void realcamera$frameStart(boolean advanceGameTime, CallbackInfo ci) {
		//? if <1.21.5
		/*com.mojang.blaze3d.textures.CommandEncoder.poll();*/
		Mc.matchSize();
		PhotoCapture.beginFrame();
	}

	//? if >=26.1 {
	@Inject(method = "renderFrame(Z)V", at = @At("TAIL"))
	//?} else
	/*@Inject(method = "runTick(Z)V", at = @At("TAIL"))*/
	private void realcamera$frameEnd(boolean advanceGameTime, CallbackInfo ci) {
		RenderTarget main = Mc.main();
		if (PhotoCapture.wantsBigFrame()) {
			PhotoCapture.tick(main);
		com.itsthejimjam.realcamera.client.ShaderPackCompat.nextFrame();
		}
	}
}
