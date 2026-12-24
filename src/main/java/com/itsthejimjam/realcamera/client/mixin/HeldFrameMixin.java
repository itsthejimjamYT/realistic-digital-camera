package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.HeldFrame;
import com.mojang.blaze3d.textures.GpuTextureView;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** While a photo is taken at another size, the window shows the frame kept when the shutter was pressed. */
//? if >=26.2 {
@Mixin(Minecraft.class)
//?} else if >=1.21.5 {
/*@Mixin(com.mojang.blaze3d.pipeline.RenderTarget.class)
*///?} else
/*@Mixin(value = com.mojang.blaze3d.pipeline.RenderTarget.class, priority = 500)*/
public class HeldFrameMixin {
	//? if >=26.2 {
	@ModifyArg(method = "renderFrame(Z)V", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/systems/GpuSurface;blitFromTexture(Lcom/mojang/blaze3d/systems/CommandEncoder;Lcom/mojang/blaze3d/textures/GpuTextureView;)V"),
			index = 1)
	//?} else if >=1.21.5 {
	/*@ModifyArg(method = "blitToScreen", at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/systems/CommandEncoder;presentTexture(Lcom/mojang/blaze3d/textures/GpuTextureView;)V"))
	*///?}
	//? if >=1.21.5 {
	private GpuTextureView realcamera$heldFrame(GpuTextureView shown) {
		GpuTextureView held = HeldFrame.shown();
		return held != null ? held : shown;
	}
	//?} else if >=1.21.2 {
	/*/^ Before 1.21.5: the kept frame is copied to the window instead of the main picture (other pictures, such as the
	   entity outlines, use the same function and are left alone). At the head of the whole step, and before Sodium
	   (0.6.13 for 1.21.4, 0.8 for 1.21.1), which does the copy itself there and cancels the rest: hence the priority. ^/
	@org.spongepowered.asm.mixin.injection.Inject(method = "blitToScreen", at = @At("HEAD"), cancellable = true)
	private void realcamera$heldFrame(int w, int h, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if ((Object) this == Minecraft.getInstance().getMainRenderTarget() && HeldFrame.blitShown(w, h)) {
			ci.cancel();
		}
	}
	*///?} else {
	/*/^ the same; the function has one more argument here ^/
	@org.spongepowered.asm.mixin.injection.Inject(method = "blitToScreen(IIZ)V", at = @At("HEAD"), cancellable = true)
	private void realcamera$heldFrame(int w, int h, boolean noBlend, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if ((Object) this == Minecraft.getInstance().getMainRenderTarget() && HeldFrame.blitShown(w, h)) {
			ci.cancel();
		}
	}
	*///?}
}
