package com.itsthejimjam.realcamera.legacy;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;

/**
 * Minecraft before 1.20 has no GuiGraphics: drawing goes through GuiComponent's static methods with a PoseStack. This
 * stands in for the part of 1.20's GuiGraphics photo mode uses (same names and arguments), drawn at once as 1.20.1 does
 * outside its batched text.
 */
public final class GuiGraphics {
	private final PoseStack pose;

	public GuiGraphics(PoseStack pose) {
		this.pose = pose;
	}

	public PoseStack pose() {
		return pose;
	}

	public void fill(int x0, int y0, int x1, int y1, int color) {
		GuiComponent.fill(pose, x0, y0, x1, y1, color);
	}

	public void vLine(int x, int y0, int y1, int color) {
		if (y1 < y0) {
			int t = y0;
			y0 = y1;
			y1 = t;
		}
		fill(x, y0 + 1, x + 1, y1, color);   // as 1.20.1's GuiGraphics.vLine
	}

	/** Nothing is batched here: everything is drawn when it is asked for. */
	public void flush() {
	}

	public int drawString(Font font, String s, int x, int y, int color, boolean shadow) {
		return shadow ? font.drawShadow(pose, s, x, y, color) : font.draw(pose, s, x, y, color);
	}

	// realcamera's screens
	public int drawString(Font font, net.minecraft.network.chat.Component s, int x, int y, int color, boolean shadow) {
		return shadow ? font.drawShadow(pose, s, x, y, color) : font.draw(pose, s, x, y, color);
	}

	/** As 1.20's GuiGraphics.drawWordWrap: the lines the font splits the text into, a line height apart, no shadow. */
	public void drawWordWrap(Font font, net.minecraft.network.chat.FormattedText text, int x, int y, int width, int color) {
		for (net.minecraft.util.FormattedCharSequence line : font.split(text, width)) {
			font.draw(pose, line, x, y, color);
			y += font.lineHeight;
		}
	}

	public void enableScissor(int x0, int y0, int x1, int y1) {
		//? if >=1.19 {
		GuiComponent.enableScissor(x0, y0, x1, y1);
		//?} else {
		/*// as 1.19.2's GuiComponent.enableScissor: GUI units to window pixels, from the bottom
		var w = net.minecraft.client.Minecraft.getInstance().getWindow();
		double s = w.getGuiScale();
		com.mojang.blaze3d.systems.RenderSystem.enableScissor((int) (x0 * s), (int) (w.getHeight() - y1 * s),
				Math.max(0, (int) ((x1 - x0) * s)), Math.max(0, (int) ((y1 - y0) * s)));
		*///?}
	}

	public void disableScissor() {
		//? if >=1.19 {
		GuiComponent.disableScissor();
		//?} else
		/*com.mojang.blaze3d.systems.RenderSystem.disableScissor();*/
	}
}
