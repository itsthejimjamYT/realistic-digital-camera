package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.client.MouseHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The menu places its pointer when it opens (spec: 50 % across, 55 % down); the game keeps its own copy. */
@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
	@Accessor("xpos")
	void realcamera$setXpos(double x);

	@Accessor("ypos")
	void realcamera$setYpos(double y);

	@Accessor("xpos")
	double realcamera$xpos();

	@Accessor("ypos")
	double realcamera$ypos();
}
