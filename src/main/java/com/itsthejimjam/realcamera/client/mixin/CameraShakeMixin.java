package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.PhotoModeSession;

import net.minecraft.client.Camera;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Handheld camera shake — survival {@code camera_body} only. After vanilla has aligned
 * the camera to the player, nudge the yaw/pitch by a slow multi-sine wobble whose
 * amplitude tracks shutter speed × focal length (the "1/focal" reciprocal rule). A
 * tripod nearby kills it; holding sneak (brace) roughly halves it.
 */
@Mixin(Camera.class)
public abstract class CameraShakeMixin {

	@Shadow
	protected abstract void setRotation(float yaw, float pitch);

	//? if >=1.21.11 {
	@Shadow
	public abstract float yRot();

	@Shadow
	public abstract float xRot();
	//?} else {
	/*@Shadow
	public abstract float getYRot();

	@Shadow
	public abstract float getXRot();
	*///?}

	//? if >=26.1 {
	@Inject(method = "alignWithEntity(F)V", at = @At("TAIL"))
	private void realcamera$shake(float partialTick, CallbackInfo ci) {
	//?} else if >=1.21.11 {
	/*@Inject(method = "setup", at = @At("TAIL"))
	private void realcamera$shake(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, boolean detached, boolean mirrored,
			float partialTick, CallbackInfo ci) {
	*///?} else {
	/*@Inject(method = "setup", at = @At("TAIL"))
	private void realcamera$shake(net.minecraft.world.level.BlockGetter level, net.minecraft.world.entity.Entity entity, boolean detached,
			boolean mirrored, float partialTick, CallbackInfo ci) {
	*///?}
		if (!PhotoModeSession.shakeActive()) {
			return;
		}
		PhotoModeSession.tickShake();
		float dy = PhotoModeSession.shakeYawDeg();
		float dp = PhotoModeSession.shakePitchDeg();
		if (dy != 0.0f || dp != 0.0f) {
			//? if >=1.21.11 {
			this.setRotation(this.yRot() + dy, this.xRot() + dp);
			//?} else
			/*this.setRotation(this.getYRot() + dy, this.getXRot() + dp);*/
		}
	}
}
