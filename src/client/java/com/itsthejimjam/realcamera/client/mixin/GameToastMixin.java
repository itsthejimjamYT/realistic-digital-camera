//? if >=1.21.2 {
package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;

import net.minecraft.client.gui.components.toasts.ToastManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game's own pop-ups (recipes, advancements, server notes) were saved into photos: they wait until photo mode closes. */
@Mixin(ToastManager.class)
public abstract class GameToastMixin {
	//? if >=26.1 {
	@Inject(method = {"update", "extractRenderState"}, at = @At("HEAD"), cancellable = true)
	//?} else
	/*@Inject(method = {"update", "render"}, at = @At("HEAD"), cancellable = true)*/
	private void realcamera$wait(CallbackInfo ci) {
		if (FilterSession.isActive()) {
			ci.cancel();
		}
	}
}
//?} else {
/*package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;

import net.minecraft.client.gui.components.toasts.ToastComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* The game's own pop-ups (recipes, advancements, server notes) were saved into photos: they wait until photo mode
 *  closes. (Before 1.21.2 one method moves and draws them; their time starts when they are first drawn.) ^/
@Mixin(ToastComponent.class)
public abstract class GameToastMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void realcamera$wait(CallbackInfo ci) {
		if (FilterSession.isActive()) {
			ci.cancel();
		}
	}
}
*///?}
