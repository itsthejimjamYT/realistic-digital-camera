package com.itsthejimjam.realcamera.client.menu;

import com.itsthejimjam.realcamera.menu.WorkbenchMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The Camera Workbench: a wide 7×5 grid + result over the player inventory, in the look of the game's own menus. */
public class CameraWorkbenchScreen extends AbstractContainerScreen<WorkbenchMenu> {

	private static final int ARROW = 0xFF8B8B8B;

	private static final int W = 184;
	private static final int H = WorkbenchMenu.INV_Y + 3 * 18 + 4 + 18 + 8;

	public CameraWorkbenchScreen(WorkbenchMenu menu, Inventory inv, Component title) {
		//? if >=26.1 {
		super(menu, inv, title, W, H);
		//?} else {
		/*super(menu, inv, title);
		this.imageWidth = W;
		this.imageHeight = H;
		*///?}
		this.inventoryLabelY = WorkbenchMenu.INV_Y - 12;
		this.titleLabelX = WorkbenchMenu.GRID_X;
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

		for (int r = 0; r < WorkbenchMenu.GRID_H; r++) {
			for (int c = 0; c < WorkbenchMenu.GRID_W; c++) {
				slotBox(g, x + WorkbenchMenu.GRID_X + c * 18, y + WorkbenchMenu.GRID_Y + r * 18);
			}
		}

		int rx = x + WorkbenchMenu.RESULT_X;
		int ry = y + WorkbenchMenu.RESULT_Y;
		slotBox(g, rx, ry);
		g.fill(rx - 20, ry + 7, rx - 4, ry + 11, ARROW);
		g.fill(rx - 10, ry + 2, rx - 4, ry + 16, ARROW);

		for (int r = 0; r < 3; r++) {
			for (int c = 0; c < 9; c++) {
				slotBox(g, x + WorkbenchMenu.INV_X + c * 18, y + WorkbenchMenu.INV_Y + r * 18);
			}
		}
		for (int c = 0; c < 9; c++) {
			slotBox(g, x + WorkbenchMenu.INV_X + c * 18, y + WorkbenchMenu.INV_Y + 58);
		}
	}

	private static void slotBox(GuiGraphicsExtractor g, int sx, int sy) {
		MenuLook.slot(g, sx, sy);
	}
}
