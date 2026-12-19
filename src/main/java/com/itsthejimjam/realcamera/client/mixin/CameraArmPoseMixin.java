package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.client.model.HumanoidModel;
//? if >=1.21.9 {
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
//?} else {
/*import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
//? if >=1.21.2
/^import net.minecraft.client.renderer.entity.state.PlayerRenderState;^/
*///?}
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Any player holding a camera raises it to their face (the spyglass arm pose). Injected
 * at the tail of the player render-state extraction — after AvatarRenderer has computed
 * its own arm pose — so it wins, and because it is render-state driven it shows for
 * other players and in third-party replay recordings, not only for the photographer.
 */
//? if >=1.21.9 {
@Mixin(AvatarRenderer.class)
//?} else
/*@Mixin(PlayerRenderer.class)*/
public class CameraArmPoseMixin {

	//? if >=1.21.9 {
	@Inject(
			method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
			at = @At("TAIL"))
	private void realcamera$cameraToFace(Avatar entity, AvatarRenderState state, float partialTick,
			CallbackInfo ci) {
	//?} else if >=1.21.2 {
	/*@Inject(
			method = "extractRenderState(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;F)V",
			at = @At("TAIL"))
	private void realcamera$cameraToFace(AbstractClientPlayer entity, PlayerRenderState state, float partialTick,
			CallbackInfo ci) {
	*///?} else {
	/*// before 1.21.2 the poses are set on the model itself (the 1.21.1 port of this mod)
	@Inject(method = "setModelProperties", at = @At("TAIL"))
	private void realcamera$cameraToFace(AbstractClientPlayer entity, CallbackInfo ci) {
		var state = ((PlayerRenderer) (Object) this).getModel();
	*///?}
		// (through Object: before 1.21.9 the entity is always a player, and Java 17 refuses a pattern that cannot fail)
		if ((Object) entity instanceof Player player && PhotoMode.isCamera(player.getMainHandItem())) {
			// Both arms up to the face — two hands on the camera. The item only renders
			// in the main hand; the other hand cradles it.
			state.rightArmPose = HumanoidModel.ArmPose.SPYGLASS;
			state.leftArmPose = HumanoidModel.ArmPose.SPYGLASS;
		}
	}
}
