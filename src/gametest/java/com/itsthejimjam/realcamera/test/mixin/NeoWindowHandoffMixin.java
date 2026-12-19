package com.itsthejimjam.realcamera.test.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * Test runs must never show a window. NeoForge 26.3 and later creates the game's SDL window hidden itself and shows it
 * when its early loading screen hands over (EarlyWindowHandoff.completeWindowHandoff, two SDL_ShowWindow calls; read
 * in NeoForge 26.3.0.119 and 26.4.0.34-beta): here those calls are skipped, so the window stays hidden.
 */
@Pseudo
@Mixin(targets = "net.neoforged.neoforge.client.loading.earlydisplay.EarlyWindowHandoff")
public class NeoWindowHandoffMixin {

	//? if neoforge && >=26.3 {
	/*@com.llamalad7.mixinextras.injector.v2.WrapWithCondition(method = "completeWindowHandoff", require = 2, allow = 2,
			at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_ShowWindow(J)Z"))
	private static boolean realcameraTest$staysHidden(long window) {
		return false;
	}
	*///?}
}
