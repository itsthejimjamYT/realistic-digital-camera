package com.itsthejimjam.realcamera.test.harness.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.MouseHandler;

@Mixin(MouseHandler.class)
public interface MouseAccess {
	//? if >=1.21.9 {
	@Invoker("onButton")
	void pm$onButton(long window, net.minecraft.client.input.MouseButtonInfo button, int action);
	//?} else {
	/*@Invoker("onPress")
	void pm$onPress(long window, int button, int action, int modifiers);
	*///?}

	@org.spongepowered.asm.mixin.gen.Accessor("xpos")
	double pm$xpos();

	@org.spongepowered.asm.mixin.gen.Accessor("ypos")
	double pm$ypos();

	@Invoker("onScroll")
	void pm$onScroll(long window, double x, double y);

	//? if >=26.3 {
	/*@Invoker("onMove")
	void pm$onMove(long window, double x, double y, double dx, double dy);
	*///?} else {
	@Invoker("onMove")
	void pm$onMove(long window, double x, double y);
	//?}
}
