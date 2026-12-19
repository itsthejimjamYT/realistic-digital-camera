package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.FilterSession;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While photo mode is active and no screen is open, the scroll wheel controls zoom
 * instead of the hotbar. With the settings panel open, scroll is left alone — vanilla's
 * own {@code onScroll} already forwards it to the open {@code Screen}, which
 * {@code SettingsPanelScreen} handles itself (stepping the hovered control).
 */
@Mixin(MouseHandler.class)
public class MouseScrollMixin {

	@Inject(method = "onScroll(JDD)V", at = @At("HEAD"), cancellable = true)
	private void realcamera$scrollToZoom(long handle, double xOffset, double yOffset, CallbackInfo ci) {
		if (!FilterSession.isActive() || Mc.screen() != null) {
			return;
		}
		FilterSession.adjustZoom(yOffset);
		ci.cancel();
	}
}
