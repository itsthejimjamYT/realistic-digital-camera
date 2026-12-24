package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.mojang.blaze3d.platform.Window;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * During a capture frame, report the chosen output resolution as the window size. The
 * game then resizes its main framebuffer and sets up the projection to match, so the
 * scene renders at full resolution regardless of the real window. {@code getScreenWidth}
 * / {@code getScreenHeight} stay truthful. The real window is never resized (up to 1.1.1 it was with a shader pack: GitHub issue 1).
 */
@Mixin(Window.class)
public class WindowSizeMixin {

	//? if >=26.1 && <26.2 {
	/*/^* Before 26.2 the game resizes its picture only when the window says it was resized. ^/
	@Inject(method = "isResized", at = @At("HEAD"), cancellable = true)
	private void realcamera$captureResize(CallbackInfoReturnable<Boolean> cir) {
		Window w = (Window) (Object) this;
		var main = com.itsthejimjam.realcamera.client.Mc.main();
		if (main != null && !w.isMinimized() && (main.width != w.getWidth() || main.height != w.getHeight())) {
			cir.setReturnValue(true);
		}
	}
	*///?}

	@Inject(method = "getWidth", at = @At("HEAD"), cancellable = true)
	private void realcamera$captureWidth(CallbackInfoReturnable<Integer> cir) {
		if (PhotoCapture.wantsBigFrame()) {
			cir.setReturnValue(PhotoCapture.overrideWidth());
		}
	}

	@Inject(method = "getHeight", at = @At("HEAD"), cancellable = true)
	private void realcamera$captureHeight(CallbackInfoReturnable<Integer> cir) {
		if (PhotoCapture.wantsBigFrame()) {
			cir.setReturnValue(PhotoCapture.overrideHeight());
		}
	}
}
