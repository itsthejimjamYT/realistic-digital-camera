package com.itsthejimjam.realcamera.client.menu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The look of the game's own menus for the mod's inventory screens (James 2026-12-18): the game's slot picture on a panel in
 * its inventory screens' colours. Those screens are one picture each in the game, so the panel is drawn here.
 */
final class MenuLook {

	private static final Identifier SLOT = Identifier.withDefaultNamespace("container/slot");
	/** The game's own label colour on its grey panels. */
	static final int TEXT = 0xFF404040;

	private MenuLook() {
	}

	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x + 1, y, x + w - 1, y + h, 0xFF000000);
		g.fill(x, y + 1, x + w, y + h - 1, 0xFF000000);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
		g.fill(x + 1, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
		g.fill(x + 1, y + 1, x + 3, y + h - 3, 0xFFFFFFFF);
		g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
		g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, 0xFF555555);
	}

	/** The box around a slot whose item is drawn at (sx, sy). */
	static void slot(GuiGraphicsExtractor g, int sx, int sy) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT, sx - 1, sy - 1, 18, 18);
	}
}
