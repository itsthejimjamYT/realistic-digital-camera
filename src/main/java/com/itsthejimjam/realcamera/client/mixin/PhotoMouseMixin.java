package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FreeCameraEntity;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.PhotoModeSession;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Photo mode's mouse-look, taken over at the source.
 *
 * <p>Vanilla routes mouse motion through {@code MouseHandler.turnPlayer} then
 * {@code player.turn(..)}. Some third-party camera / animation mods override or swallow
 * {@code Entity#turn}, so hooking that is unreliable in a modpack. Instead the
 * accumulated delta is read here, before
 * {@code player.turn} runs, and used to steer the drone or the focus reticle directly.
 * The caller zeroes the accumulators right after this returns, so a plain read suffices.
 *
 * <p>Only engaged while a shot is locked, a focus point is being picked, or the drone is
 * flying — ordinary handheld-camera head-look is left entirely to vanilla.
 */
@Mixin(MouseHandler.class)
public abstract class PhotoMouseMixin {

	@Shadow
	private double accumulatedDX;

	@Shadow
	private double accumulatedDY;

	//? if >=1.20.5 {
	@Inject(method = "turnPlayer(D)V", at = @At("HEAD"), cancellable = true)
	private void realcamera$steer(double partialTick, CallbackInfo ci) {
	//?} else {
	/*@Inject(method = "turnPlayer()V", at = @At("HEAD"), cancellable = true)   // no argument before 1.20.5
	private void realcamera$steer(CallbackInfo ci) {
	*///?}
		if (!PhotoModeSession.isActive()) {
			return;
		}
		boolean capture = PhotoCapture.wantsBigFrame();
		boolean focus = FilterSession.isFocusPicking();
		boolean drone = PhotoModeSession.isDrone();
		if (!capture && !focus && !drone) {
			return; // handheld idle look — let vanilla turn the head
		}
		ci.cancel();
		//? if <1.20.5 {
		/*double dx = this.accumulatedDX, dy = this.accumulatedDY;
		this.accumulatedDX = 0;   // before 1.20.5 turnPlayer clears them itself: cancelled, they would pile up and spin the drone
		this.accumulatedDY = 0;
		*///?} else {
		double dx = this.accumulatedDX, dy = this.accumulatedDY;
		//?}
		if (capture) {
			return; // aim is frozen for the duration of a multi-frame capture
		}

		Minecraft mc = Minecraft.getInstance();
		double sens = com.itsthejimjam.realcamera.client.Mc.sensitivity() * 0.6 + 0.2;
		double scale = sens * sens * sens * 8.0;
		double yaw = dx * scale;
		double pitch = dy * scale;
		//? if >=1.21.9 {
		if (mc.options.invertMouseX().get()) {
			yaw = -yaw;
		}
		if (mc.options.invertMouseY().get()) {
			pitch = -pitch;
		}
		//?} else {
		/*//? if >=1.19 {
		/^boolean invert = mc.options.invertYMouse().get();   // no sideways invert before 1.21.9
		^///?} else
		boolean invert = mc.options.invertYMouse;
		if (invert) {
			pitch = -pitch;
		}
		*///?}

		if (focus) {
			FilterSession.moveCursor(yaw, pitch);
			return;
		}
		FreeCameraEntity cam = PhotoModeSession.getCamera();
		if (cam != null) {
			cam.turn(yaw, pitch);
		}
	}
}
