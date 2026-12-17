package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;

//? if <26.3
import net.minecraft.client.renderer.ItemInHandRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses first-person hand / held-item rendering in photo mode. This targets the
 * shared entry point, so it also stops a shader pack drawing the hand through its own
 * pipeline (which {@link HandRenderMixin} on {@code GameRenderer} can't reach).
 */
//? if <26.3 {
@Mixin(ItemInHandRenderer.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer.class)*/
public class ItemInHandMixin {

	//? if >=26.2 {
	@Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)*/
	private void realcamera$hideHand(CallbackInfo ci) {
		if (FilterSession.isActive()) {
			ci.cancel();
		}
	}
}
