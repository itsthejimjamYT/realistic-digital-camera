package com.itsthejimjam.realcamera.test.mixin;

//? if >=26.4 {
/*import com.mojang.blaze3d.platform.Window;
*///?} else
import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;

/** The game shows its window some time after making it (26.2, 26.4): never in a test run (see BackgroundWindowMixin). */
//? if >=26.4 {
/*@Mixin(Window.class)
*///?} else
@Mixin(Minecraft.class)
public class HiddenWindowMixin {
	//? if >=26.4 {
	/*@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "*", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lorg/lwjgl/sdl/SDLVideo;SDL_ShowWindow(J)Z"))
	private boolean realcameraTest$stayHidden(long window, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
		return true;
	}
	*///?}

	//? if <1.20 {
	/*// the message box the game shows itself when full screen fails at start: printed instead
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "<init>", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lorg/lwjgl/util/tinyfd/TinyFileDialogs;tinyfd_messageBox(Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Z)Z"))
	private boolean realcameraTest$noBox(CharSequence title, CharSequence text, CharSequence type, CharSequence icon, boolean ok,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
		System.out.println("[rdctest] the game wanted a message box: " + title + ": " + text);
		return true;
	}
	*///?}

	//? if >=26.2 <26.3 {
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "*", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lorg/lwjgl/glfw/GLFW;glfwShowWindow(J)V"))
	private void realcameraTest$stayHidden(long window, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
	}
	//?}
}
