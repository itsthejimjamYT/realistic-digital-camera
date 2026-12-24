package com.itsthejimjam.realcamera.test.mixin;

import net.minecraft.client.MouseHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game's own "mouse is held" flag and the movement collected for the next frame (a real install has other field names, so no reflection). */
@Mixin(MouseHandler.class)
public interface MouseGrabAccess {
	@Accessor("mouseGrabbed")
	void rdctest$setGrabbed(boolean held);

	@Accessor("accumulatedDX")
	void rdctest$setMovedX(double dx);
}
