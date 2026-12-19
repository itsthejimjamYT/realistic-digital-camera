package com.itsthejimjam.realcamera.client.print;

import com.itsthejimjam.realcamera.print.Print;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.resources.Identifier;

/** The photo itself in a print's tooltip. */
public record PrintTooltip(Print print) implements ClientTooltipComponent {

	private static final int EDGE = 120;

	private int[] size() {
		return PhotoImages.fit(print.pixelW(), print.pixelH(), EDGE);
	}

	@Override
	public int getHeight(Font font) {
		return size()[1] + 4;
	}

	@Override
	public int getWidth(Font font) {
		return size()[0];
	}

	@Override
	public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
		int[] s = size();
		g.fill(x, y, x + s[0], y + s[1], 0xFF2A2A2A);
		Identifier photo = PrintPhotos.texture(print.photo());
		if (photo != null) {
			g.blit(photo, x, y, x + s[0], y + s[1], 0, 1, 0, 1);
		}
	}
}
