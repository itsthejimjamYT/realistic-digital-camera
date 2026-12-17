package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.print.PrintPreview;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The print in the hand, shown on the wall before it is hung. */
@Mixin(LevelRenderer.class)
public class PrintPreviewMixin {
	@Inject(method = "submitEntities", at = @At("TAIL"))
	private void realcamera$printPreview(PoseStack pose, LevelRenderState state, SubmitNodeCollector out, CallbackInfo ci) {
		PrintPreview.draw(pose, out, state.cameraRenderState.pos);
	}
}
