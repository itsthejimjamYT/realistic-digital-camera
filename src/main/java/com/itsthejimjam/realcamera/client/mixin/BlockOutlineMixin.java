package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;

import net.minecraft.client.renderer.LevelRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Photo mode: no outline round the block the player looks at. */
@Mixin(LevelRenderer.class)
public class BlockOutlineMixin {
	//? if >=26.2 {
	@Inject(method = "submitBlockOutline", at = @At("HEAD"), cancellable = true)
	//?} else if >=1.21.2 {
	/*@Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
	*///?} else
	/*@Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)*/
	private void realcamera$noOutline(CallbackInfo ci) {
		if (FilterSession.isActive()) {
			ci.cancel();
		}
	}

	//? if forge && <1.19 {
	/*// The print in the hand before it is hung (PrintPreview), drawn after the entities as Fabric's event does. Not Forge's
	// render stage: Rubidium 0.5.6 (its Sodium) never sends the stages of the block layers.
	@Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities", ordinal = 0))
	private void realcamera$printPreview(com.mojang.blaze3d.vertex.PoseStack pose, float partial, long nanos, boolean outline,
			net.minecraft.client.Camera camera, net.minecraft.client.renderer.GameRenderer renderer, net.minecraft.client.renderer.LightTexture light,
			com.mojang.math.Matrix4f projection, CallbackInfo ci) {
		com.itsthejimjam.realcamera.client.print.PrintPreview.draw(pose, net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource(),
				camera.getPosition());
	}
	*///?}
}
