package com.itsthejimjam.realcamera.test.mixin;

import net.minecraft.client.sounds.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test runs are silent: the sound device is never opened. */
@Mixin(SoundEngine.class)
public class NoSoundMixin {

	@Inject(method = "loadLibrary", at = @At("HEAD"), cancellable = true)
	private void realcameraTest$noSound(CallbackInfo ci) {
		ci.cancel();
	}
}
