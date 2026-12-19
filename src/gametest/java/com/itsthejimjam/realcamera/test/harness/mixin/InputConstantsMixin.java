package com.itsthejimjam.realcamera.test.harness.mixin;

import com.itsthejimjam.realcamera.test.harness.impl.InputImpl;
import com.mojang.blaze3d.platform.InputConstants;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keys held are the test's, never the real keyboard's; the real mouse is never grabbed. */
@Mixin(InputConstants.class)
public class InputConstantsMixin {
	//? if >=26.3 {
	/*@Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
	private static void pm$keyDown(int keyCode, CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(InputImpl.isKeyDown(keyCode));
	}

	@Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true)
	private static void pm$noGrab(CallbackInfo ci) {
		ci.cancel();
	}
	*///?} else {
	@Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
	//? if >=1.21.9 {
	private static void pm$keyDown(com.mojang.blaze3d.platform.Window window, int keyCode, CallbackInfoReturnable<Boolean> cir) {
	//?} else
	/*private static void pm$keyDown(long window, int keyCode, CallbackInfoReturnable<Boolean> cir) {*/
		cir.setReturnValue(InputImpl.isKeyDown(keyCode));
	}

	@Inject(method = {"setupKeyboardCallbacks", "setupMouseCallbacks", "grabOrReleaseMouse"}, at = @At("HEAD"), cancellable = true)
	private static void pm$noOsInput(CallbackInfo ci) {
		ci.cancel();
	}
	//?}
}
