package com.itsthejimjam.realcamera.test.harness.mixin;

import com.itsthejimjam.realcamera.test.harness.impl.WindowHooks;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.WindowEventHandler;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game's window while tests run (the real one is hidden): the game sees the size the test asked for and a window
 * that has the focus; focus, enter, iconify and resize events from the OS are ignored. A resize asked for by a test
 * goes through the game's own resize handlers, as if the OS had sent it. (The idea is Fabric's client game test API's.)
 */
@Mixin(Window.class)
public abstract class WindowMixin implements WindowHooks {
	@Shadow private int width;
	@Shadow private int height;
	@Shadow @Final private WindowEventHandler eventHandler;

	//? if >=26.1 {
	@Shadow private boolean focused;
	//?}

	//? if >=26.3 {
	/*@Shadow
	private void onResize(int w, int h) {
		throw new AssertionError();
	}

	@Shadow
	private void onFramebufferResize(int w, int h) {
		throw new AssertionError();
	}
	*///?} else {
	@Shadow
	private void onResize(long window, int w, int h) {
		throw new AssertionError();
	}

	@Shadow
	private void onFramebufferResize(long window, int w, int h) {
		throw new AssertionError();
	}
	//?}

	@Unique private boolean pm$ours;
	@Unique private int pm$startWidth;
	@Unique private int pm$startHeight;

	//? if >=26.3 {
	/*@Inject(method = "onFocus", at = @At("HEAD"), cancellable = true)
	*///?} else if >=1.21.9 {
	@Inject(method = {"onFocus", "onEnter", "onIconify"}, at = @At("HEAD"), cancellable = true)
	//?} else {
	/*@Inject(method = {"onFocus", "onEnter"}, at = @At("HEAD"), cancellable = true)
	*///?}
	private void pm$noOsEvents(CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = {"onResize", "onFramebufferResize"}, at = @At("HEAD"), cancellable = true)
	private void pm$noOsResize(CallbackInfo ci) {
		if (!pm$ours) {
			ci.cancel();
		}
	}

	@Override
	public void pm$focus() {
		pm$startWidth = width;
		pm$startHeight = height;
		//? if >=26.1 {
		focused = true;
		//?} else
		/*eventHandler.setWindowActive(true);*/
	}

	@Override
	public void pm$resetSize() {
		pm$resize(pm$startWidth, pm$startHeight);
	}

	@Override
	public void pm$resize(int w, int h) {
		long handle = com.itsthejimjam.realcamera.test.harness.impl.Mcx.handle((Window) (Object) this);
		// the hidden real window gets the size too (a Vulkan surface takes the real window's size)
		//? if >=26.3 {
		/*org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize(handle, w, h);
		*///?} else
		org.lwjgl.glfw.GLFW.glfwSetWindowSize(handle, w, h);
		pm$ours = true;
		try {
			//? if >=26.3 {
			/*onResize(w, h);
			onFramebufferResize(w, h);
			*///?} else {
			onResize(handle, w, h);
			onFramebufferResize(handle, w, h);
			//?}
		} finally {
			pm$ours = false;
		}
	}
}
