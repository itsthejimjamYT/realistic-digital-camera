package com.itsthejimjam.realcamera.client.menu;

import com.itsthejimjam.realcamera.client.PhotoModeSession;
import com.itsthejimjam.realcamera.menu.CameraBodyMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The camera-body loadout screen: lens / filter / memory card slots over the player inventory (a drone: the card slot),
 * in the look of the game's own menus.
 */
public class CameraBodyScreen extends AbstractContainerScreen<CameraBodyMenu> {

	private static final int LABEL = MenuLook.TEXT;

	public CameraBodyScreen(CameraBodyMenu menu, Inventory inv, Component title) {
		//? if >=26.1 {
		super(menu, inv, title, 176, 166);
		//?} else {
		/*super(menu, inv, title);
		this.imageWidth = 176;
		this.imageHeight = 166;
		*///?}
		this.inventoryLabelY = this.imageHeight - 94;
	}

	@Override
	public void removed() {
		super.removed();
		// If this was opened from the in-finder "ATTACH A LENS" prompt, re-read the
		// loadout so a lens slotted just now takes effect without leaving photo mode.
		PhotoModeSession.queueReloadLoadout();
	}

	//? if >=1.20 && <26.1 {
	/*// before 26.1 the game leaves the item's tooltip to each screen (as its own ContainerScreen does), before 1.20.2 the dark background too
	@Override
	public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		//? if <1.20.2
		/^this.renderBackground(g);^/
		super.render(g, mouseX, mouseY, partialTick);
		this.renderTooltip(g, mouseX, mouseY);
	}
	*///?} else if <1.20 {
	/*@Override
	public void render(com.mojang.blaze3d.vertex.PoseStack pose, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(pose);
		super.render(pose, mouseX, mouseY, partialTick);
		this.renderTooltip(pose, mouseX, mouseY);
	}
	*///?}

	@Override
	//? if >=26.4 {
	/*public void extractBackground(GuiGraphicsExtractor g) {
		int mouseX = com.itsthejimjam.realcamera.client.Mc.guiMouseX(), mouseY = com.itsthejimjam.realcamera.client.Mc.guiMouseY();
		float partialTick = 0.0f;
		super.extractBackground(g);
	*///?} else if >=26.1 {
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
	//?} else if >=1.20 {
	/*protected void renderBg(GuiGraphicsExtractor g, float partialTick, int mouseX, int mouseY) {
	*///?} else {
	/*protected void renderBg(com.mojang.blaze3d.vertex.PoseStack pose, float partialTick, int mouseX, int mouseY) {
		GuiGraphicsExtractor g = new GuiGraphicsExtractor(pose);
	*///?}
		int x = this.leftPos;
		int y = this.topPos;
		MenuLook.panel(g, x, y, this.imageWidth, this.imageHeight);

		int sy = CameraBodyMenu.SLOT_Y;
		String[] labels = {"Lens", "Filter", "Card"};
		for (int i = 0; i < labels.length; i++) {
			if (!menu.getSlot(i).isActive()) {
				continue;   // a drone: the card slot alone
			}
			int at = x + menu.getSlot(i).x;
			slotBox(g, at, y + sy);
			String l = labels[i];
			g.text(this.font, Component.literal(l),
					at + 8 - this.font.width(l) / 2, y + sy - 11, LABEL, false);
		}

		for (int r = 0; r < 3; r++) {
			for (int c = 0; c < 9; c++) {
				slotBox(g, x + 8 + c * 18, y + 84 + r * 18);
			}
		}
		for (int c = 0; c < 9; c++) {
			slotBox(g, x + 8 + c * 18, y + 142);
		}
	}

	private static void slotBox(GuiGraphicsExtractor g, int sx, int sy) {
		MenuLook.slot(g, sx, sy);
	}
}
