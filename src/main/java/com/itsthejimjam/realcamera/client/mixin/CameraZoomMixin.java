package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;

import net.minecraft.client.Camera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies photo mode's zoom by shrinking the FOV the camera computes each frame.
 * {@code calculateFov} feeds both the projection matrix and {@code Camera.getFov()}, so
 * hooking its return keeps everything consistent.
 */
//? if >=26.1 {
@Mixin(Camera.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.GameRenderer.class)*/
public class CameraZoomMixin {

	//? if >=26.1 {
	@Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
	private void realcamera$zoomFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
		if (FilterSession.isActive()) {
	//?} else if >=1.21.2 {
	/*@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void realcamera$zoomFov(Camera camera, float partialTicks, boolean world, CallbackInfoReturnable<Float> cir) {
		if (world && FilterSession.isActive()) {
	*///?}
	//? if >=1.21.2 {
			cir.setReturnValue(FilterSession.applyZoomToFov(cir.getReturnValueF()));
		}
	}
	//?} else {
	/*@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void realcamera$zoomFov(Camera camera, float partialTicks, boolean world, CallbackInfoReturnable<Double> cir) {
		if (world && FilterSession.isActive()) {
			cir.setReturnValue((double) FilterSession.applyZoomToFov((float) cir.getReturnValueD()));
		}
	}
	*///?}
}
