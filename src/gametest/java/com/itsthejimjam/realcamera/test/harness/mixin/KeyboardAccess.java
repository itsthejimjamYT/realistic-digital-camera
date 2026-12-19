package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.KeyboardHandler;

@Mixin(KeyboardHandler.class)
public interface KeyboardAccess {
	//? if >=1.21.9 {
	@Invoker("keyPress")
	void pm$keyPress(long window, int action, net.minecraft.client.input.KeyEvent event);

	@Invoker("charTyped")
	void pm$charTyped(long window, net.minecraft.client.input.CharacterEvent event);
	//?} else {
	/*@Invoker("keyPress")
	void pm$keyPress(long window, int key, int scancode, int action, int modifiers);

	@Invoker("charTyped")
	void pm$charTyped(long window, int codePoint, int modifiers);
	*///?}
}
