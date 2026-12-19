package com.itsthejimjam.realcamera.test.mixin;

import com.mojang.blaze3d.platform.Window;

//? if <26.3
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Test runs must never take the foreground: the game window is created without focus
 * and hidden (it still renders: the game draws into its own targets). Off-screen alone is not enough: the game
 * puts its window back in the middle of the monitor (setMode), seen in the multiplayer test.
 */
//? if >=26.3 {
/*@Mixin(targets = {"com.mojang.renderpearl.backend.opengl.GlBackend", "com.mojang.renderpearl.backend.vulkan.VulkanBackend"})
*///?} else
@Mixin(Window.class)
public class BackgroundWindowMixin {

	//? if >=26.3 {
	/*// 26.3 makes its window with SDL, visible at once: here it is made hidden (SDL_WINDOW_HIDDEN) and never shown
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "createWindow", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/sdl/SDLVideo;SDL_CreateWindow(Ljava/lang/CharSequence;IIJ)J"))
	private long realcameraTest$background(CharSequence title, int w, int h, long flags,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
		return original.call(title, w, h, flags | org.lwjgl.sdl.SDLVideo.SDL_WINDOW_HIDDEN);
	}
	*///?} else if >=26.1 {
	@Inject(
			method = "createGlfwWindow",
			at = @At(
					value = "INVOKE",
					target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
	private static void realcameraTest$background(CallbackInfoReturnable<Long> cir) {
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_POSITION_X, -20000);
		GLFW.glfwWindowHint(GLFW.GLFW_POSITION_Y, -20000);
	}
	//?} else if neoforge && <1.21.8 {
	/*// NeoForge 20.4 .. 21.4 (21.1 first): Window's constructor hands the creation to FML (ImmediateWindowHandler.setupMinecraftWindow); with
	// the early window off that is NeoForge's NoVizFallback, whose glfwCreateWindow takes the hints set here
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/neoforged/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
	private long realcameraTest$background(java.util.function.IntSupplier w, java.util.function.IntSupplier h,
			java.util.function.Supplier<String> title, java.util.function.LongSupplier monitor,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		//? if >=1.21 {
		GLFW.glfwWindowHint(GLFW.GLFW_POSITION_X, -20000);
		GLFW.glfwWindowHint(GLFW.GLFW_POSITION_Y, -20000);
		return original.call(w, h, title, monitor);
		//?} else {
		/^long window = original.call(w, h, title, monitor);
		GLFW.glfwSetWindowPos(window, -20000, -20000);   // NeoForge 20.4 / 20.6: placed after, as Fabric before 1.21
		return window;
		^///?}
	}
	*///?} else if forge && <1.20 {
	/*// Forge 40 / 43 (1.18.2, 1.19.2): Window's constructor hands the creation to FML's EarlyProgressVisualization, which
	// has no early window in these builds (NoVisualization: Forge's NoVizFallback calls glfwCreateWindow with these hints)
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/minecraftforge/fml/loading/progress/EarlyProgressVisualization;handOffWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
	private long realcameraTest$background(net.minecraftforge.fml.loading.progress.EarlyProgressVisualization fml,
			java.util.function.IntSupplier w, java.util.function.IntSupplier h, java.util.function.Supplier<String> title,
			java.util.function.LongSupplier monitor, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		long window = original.call(fml, w, h, title, monitor);
		GLFW.glfwSetWindowPos(window, -20000, -20000);
		return window;
	}
	*///?} else if forge && <26.1 {
	/*// Forge before 26.1 (47 .. 61): the same hand-off; GLFW 3.3 of 1.20.1 has no position hints
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/minecraftforge/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
	private long realcameraTest$background(java.util.function.IntSupplier w, java.util.function.IntSupplier h,
			java.util.function.Supplier<String> title, java.util.function.LongSupplier monitor,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		long window = original.call(w, h, title, monitor);
		GLFW.glfwSetWindowPos(window, -20000, -20000);
		return window;
	}
	*///?} else {
	/*@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "<init>", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
	private long realcameraTest$background(int w, int h, CharSequence title, long monitor, long share,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		//? if >=1.21 {
		GLFW.glfwWindowHint(GLFW.GLFW_POSITION_X, -20000);
		GLFW.glfwWindowHint(GLFW.GLFW_POSITION_Y, -20000);
		return original.call(w, h, title, monitor, share);
		//?} else {
		/^long window = original.call(w, h, title, monitor, share);
		GLFW.glfwSetWindowPos(window, -20000, -20000);   // (GLFW 3.3 of 1.20.1 has no position hints)
		return window;
		^///?}
	}
	*///?}

	//? if <1.20 {
	/*/^* The message box the game shows itself when GLFW fails at start: printed instead. ^/
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "bootCrash", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/util/tinyfd/TinyFileDialogs;tinyfd_messageBox(Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Z)Z"))
	private static boolean realcameraTest$noBox(CharSequence title, CharSequence text, CharSequence type, CharSequence icon, boolean ok,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
		System.out.println("[pmtest] the game wanted a message box: " + title + ": " + text);
		return true;
	}
	*///?}

	//? if <26.3 {
	/** The game (re)places its window here, on a monitor for full screen: never in a test. */
	@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "setMode", at = @At(value = "INVOKE",
			target = "Lorg/lwjgl/glfw/GLFW;glfwSetWindowMonitor(JJIIIII)V"))
	private void realcameraTest$stayHidden(long window, long monitor, int x, int y, int w, int h, int rate,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
		original.call(window, 0L, -20000, -20000, w, h, -1);
	}
	//?}
}
