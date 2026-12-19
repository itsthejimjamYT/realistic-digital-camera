package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.Freeze;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Freeze Time with a shader pack: the pack's own clock (frameTimeCounter: waving leaves, water, clouds) stands
 * still. Iris's timer still runs its frame (the time between frames, frameTime, stays real, so the pack's own
 * smoothing over frames and its exposure keep working); only the counter it adds that time to is put back.
 * (The first version skipped the whole frame: the next frame after unfreezing then added all the frozen time at once.)
 */
@Pseudo
// Iris / Oculus up to 1.6 (game 1.18.2, 1.19.2) keep the same class with the same fields under net.coderbot
@Mixin(targets = {"net.irisshaders.iris.uniforms.SystemTimeUniforms$Timer",
		"net.coderbot.iris.uniforms.SystemTimeUniforms$Timer"}, remap = false)
public class ShaderClockMixin {
	@Shadow(remap = false)
	private float frameTimeCounter;

	@Unique
	private float realcamera$held = Float.NaN;
	@Unique
	private float realcamera$before;

	@Inject(method = "beginFrame", at = @At("HEAD"), remap = false, require = 0)
	private void realcamera$noteClock(long frameStartTime, CallbackInfo ci) {
		realcamera$before = frameTimeCounter;
		realcamera$held = FilterSession.isActive() && Freeze.worldFrozen() ? frameTimeCounter : Float.NaN;
	}

	@Inject(method = "beginFrame", at = @At("RETURN"), remap = false, require = 0)
	private void realcamera$holdClock(long frameStartTime, CallbackInfo ci) {
		if (!Float.isNaN(realcamera$held)) {
			frameTimeCounter = realcamera$held;
		}
	}
}
