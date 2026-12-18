package com.itsthejimjam.realcamera.client.print;

import com.itsthejimjam.realcamera.print.Print;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

public class PrintRenderState extends EntityRenderState {
	Direction direction = Direction.NORTH;
	Print print;
	Identifier photo;
	PrintFrame.Look frame = PrintFrame.PAPER;
	/** Colour over all of it; see-through for the preview in the hand. */
	int tint = -1;
	/** Light of every block of wall the print covers, row by row from the bottom. */
	int[] light = new int[0];
}
