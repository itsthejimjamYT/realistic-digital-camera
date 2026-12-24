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
//?} else
/*@Mixin(com.mojang.blaze3d.pipeline.RenderTarget.class)*/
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
	/*/^ 1.21.2 .. 1.21.4: the main picture is copied to the window with glBlitFramebuffer: the kept frame is copied instead ^/
	@org.spongepowered.asm.mixin.injection.Inject(method = "blitToScreen", at = @At("HEAD"), cancellable = true)
	private void realcamera$heldFrame(int w, int h, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if ((Object) this == Minecraft.getInstance().getMainRenderTarget() && HeldFrame.blitShown(w, h)) {
			ci.cancel();
		}
	}
	*///?} else {
	/*/^ 1.21.1: the main picture reaches the window through the blit shader's DiffuseSampler (other pictures, such as the
	   entity outlines, use the same function and are left alone) ^/
	@ModifyArg(method = "_blitToScreen", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ShaderInstance;setSampler(Ljava/lang/String;Ljava/lang/Object;)V"),
			index = 1)
	private Object realcamera$heldFrame(Object shown) {
		if ((Object) this != Minecraft.getInstance().getMainRenderTarget()) {
			return shown;
		}
		GpuTextureView held = HeldFrame.shown();
		return held != null ? (Object) held.texture().glId() : shown;
	}

	@org.spongepowered.asm.mixin.injection.ModifyVariable(method = "_blitToScreen", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int realcamera$windowWidth(int w) {
		return (Object) this == Minecraft.getInstance().getMainRenderTarget() ? HeldFrame.windowWidth(w) : w;
	}

	@org.spongepowered.asm.mixin.injection.ModifyVariable(method = "_blitToScreen", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int realcamera$windowHeight(int h) {
		return (Object) this == Minecraft.getInstance().getMainRenderTarget() ? HeldFrame.windowHeight(h) : h;
	}
	*///?}
}
