package com.itsthejimjam.realcamera.client.menu;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.client.Input;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

/**
 * Picking a folder inside the game. It takes the place of the system's folder picker, which runs other programs' shell
 * add-ons inside the game and took the whole game down on James's PC (2026-12-17, fault in SHELL32.dll).
 */
public class FolderPickScreen extends Screen {

	private static final int W = 300, H = 222, ROW = 12, ROWS = 13, LIST_Y = 34, BUTTON_H = 16;
	private static final int PANEL = 0xF01C1C1C, BORDER = 0xFF000000, TEXT = 0xFFE0E0E0, LABEL = 0xFF9A9A9A, PICKED = 0xFFFFC94D;
	private static final String[] BUTTONS = {"gui.realcamera.folder_use", "gui.realcamera.folder_default", "gui.realcamera.folder_cancel"};

	private final Screen parent;
	/** Gets the folder; null = back to the usual one. */
	private final Consumer<File> got;
	/** The folder shown; null = the list of drives. */
	private File here;
	private final List<File> inside = new ArrayList<>();
	private int top;

	public FolderPickScreen(Screen parent, File start, Consumer<File> got) {
		super(Component.translatable("gui.realcamera.folder_title"));
		this.parent = parent;
		this.got = got;
		File at = start == null ? null : start.getAbsoluteFile();
		while (at != null && !at.isDirectory()) {
			at = at.getParentFile();
		}
		go(at);
	}

	private void go(File folder) {
		File[] found = folder == null ? File.listRoots() : folder.listFiles(f -> f.isDirectory() && !f.isHidden() && !f.getName().startsWith("."));
		if (found == null) {
			return;   // not readable: stay
		}
		here = folder;
		inside.clear();
		inside.addAll(Arrays.asList(found));
		inside.sort((a, b) -> a.getPath().compareToIgnoreCase(b.getPath()));
		top = 0;
	}

	private void up() {
		if (here != null) {
			go(here.getParentFile());
		}
	}

	private void leave() {
		com.itsthejimjam.realcamera.client.McWorld.setScreen(parent);
	}

	@Override
	public void onClose() {
		leave();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int left() {
		return (this.width - W) / 2;
	}

	private int topY() {
		return (this.height - H) / 2;
	}

	/** Rows of the list: the first is "up" unless the drives are shown. */
	private int rows() {
		return inside.size() + (here == null ? 0 : 1);
	}

	private int rowAt(double mx, double my) {
		int r = (int) Math.floor((my - topY() - LIST_Y) / ROW);
		return mx >= left() + 8 && mx < left() + W - 8 && r >= 0 && r < ROWS && top + r < rows() ? top + r : -1;
	}

	private int buttonX(int i) {
		return left() + 8 + i * ((W - 16 + 4) / BUTTONS.length);
	}

	private int buttonW() {
		return (W - 16 + 4) / BUTTONS.length - 4;
	}

	private int buttonAt(double mx, double my) {
		int y = topY() + H - BUTTON_H - 8;
		for (int i = 0; i < BUTTONS.length && my >= y && my < y + BUTTON_H; i++) {
			if (mx >= buttonX(i) && mx < buttonX(i) + buttonW()) {
				return i;
			}
		}
		return -1;
	}

	private String name(int row) {
		if (here != null && row == 0) {
			return "..";
		}
		File f = inside.get(row - (here == null ? 0 : 1));
		return here == null ? f.getPath() : f.getName();
	}

	/** The end of a text that fits, with "..." in front of what was cut. */
	static String tail(net.minecraft.client.gui.Font font, String text, int width) {
		if (font.width(text) <= width) {
			return text;
		}
		String s = text;
		while (s.length() > 1 && font.width("..." + s) > width) {
			s = s.substring(1);
		}
		return "..." + s;
	}

	@Override
	//? if >=26.4 {
	/*public void extractBackground(GuiGraphicsExtractor g) {
		int mx = com.itsthejimjam.realcamera.client.Mc.guiMouseX(), my = com.itsthejimjam.realcamera.client.Mc.guiMouseY();
		float partialTick = 0.0f;
	*///?} else if >=26.1 {
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
	//?} else if >=1.20.2 {
	/*public void renderBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
	*///?} else if >=1.20 {
	/*public void renderBackground(GuiGraphicsExtractor g) {
	*///?} else {
	/*public void renderBackground(com.mojang.blaze3d.vertex.PoseStack pose) {
		GuiGraphicsExtractor g = new GuiGraphicsExtractor(pose);
	*///?}
		g.fill(0, 0, this.width, this.height, 0xA0000000);
	}

	@Override
	//? if >=26.4 {
	/*public void extractRenderState(GuiGraphicsExtractor g) {
		int mx = com.itsthejimjam.realcamera.client.Mc.guiMouseX(), my = com.itsthejimjam.realcamera.client.Mc.guiMouseY();
		float partialTick = 0.0f;
	*///?} else if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
	//?} else if >=1.21.6 {
	/*public void render(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
	*///?} else if >=1.20 {
	/*public void render(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		//? if >=1.20.2 {
		/^this.renderBackground(g, mx, my, partialTick);^/
		//?} else
		/^this.renderBackground(g);^/
	*///?} else {
	/*public void render(com.mojang.blaze3d.vertex.PoseStack pose, int mx, int my, float partialTick) {
		GuiGraphicsExtractor g = new GuiGraphicsExtractor(pose);
		this.renderBackground(pose);
	*///?}
		int x = left();
		int y = topY();
		g.fill(x - 1, y - 1, x + W + 1, y + H + 1, BORDER);
		g.fill(x, y, x + W, y + H, PANEL);
		g.text(this.font, this.title, x + 8, y + 7, TEXT, false);
		g.text(this.font, tail(this.font, here == null ? Component.translatable("gui.realcamera.folder_drives").getString()
				: here.getPath(), W - 16), x + 8, y + 20, PICKED, false);
		g.fill(x + 8, y + LIST_Y - 2, x + W - 8, y + LIST_Y + ROWS * ROW + 1, 0xFF242424);
		int hover = rowAt(mx, my);
		for (int r = 0; r < ROWS && top + r < rows(); r++) {
			int ry = y + LIST_Y + r * ROW;
			if (top + r == hover) {
				g.fill(x + 8, ry - 1, x + W - 8, ry + ROW - 1, 0xFF3C3C3C);
			}
			g.text(this.font, tail(this.font, name(top + r), W - 28), x + 12, ry + 1, TEXT, false);
		}
		if (rows() > ROWS) {
			String page = (top + 1) + "-" + Math.min(rows(), top + ROWS) + " / " + rows();
			g.text(this.font, page, x + W - 8 - this.font.width(page), y + 7, LABEL, false);
		}
		int by = y + H - BUTTON_H - 8;
		for (int i = 0; i < BUTTONS.length; i++) {
			boolean on = i != 0 || here != null;
			boolean hot = on && buttonAt(mx, my) == i;
			g.fill(buttonX(i), by, buttonX(i) + buttonW(), by + BUTTON_H, i == 0 && on ? PICKED : hot ? 0xFF4A4A4A : 0xFF343434);
			String label = Component.translatable(BUTTONS[i]).getString();
			g.text(this.font, label, buttonX(i) + (buttonW() - this.font.width(label)) / 2, by + 4,
					i == 0 && on ? 0xFF1C1C1C : on ? TEXT : 0xFF6A6A6A, false);
		}
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
	//?} else {
	/*@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		boolean[] dc = new boolean[1];
		MouseButtonEvent event = Input.press(this, mouseX, mouseY, button, dc);
		boolean doubleClick = dc[0];
	*///?}
		if (Input.button(event) != 0) {
			return true;
		}
		int row = rowAt(event.x(), event.y());
		if (row >= 0) {
			if (here != null && row == 0) {
				up();
			} else {
				go(inside.get(row - (here == null ? 0 : 1)));
			}
			return true;
		}
		switch (buttonAt(event.x(), event.y())) {
			case 0 -> {
				if (here != null) {
					got.accept(here);
					leave();
				}
			}
			case 1 -> {
				got.accept(null);
				leave();
			}
			case 2 -> leave();
			default -> {
			}
		}
		return true;
	}

	@Override
	//? if >=1.20.2 {
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
	//?} else {
	/*public boolean mouseScrolled(double x, double y, double scrollY) {
		double scrollX = 0;
	*///?}
		top = com.itsthejimjam.realcamera.client.Mc.clamp(top - (int) Math.signum(scrollY) * 3, 0, Math.max(0, rows() - ROWS));
		return true;
	}

	//? if >=1.21.9 {
	@Override
	public boolean keyPressed(KeyEvent event) {
	//?} else {
	/*@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
	*///?}
		int key = Input.key(event);
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			leave();
		} else if (key == GLFW.GLFW_KEY_BACKSPACE) {
			up();
		}
		return true;
	}

	// ------------------------------------------------------------------ for the game test

	public void testGo(File folder) {
		go(folder);
	}

	public String testHere() {
		return here == null ? "" : here.getPath();
	}

	/** Click the row with this name; false when it is not listed. */
	public boolean testClick(String name) {
		for (int r = 0; r < rows(); r++) {
			if (name(r).equals(name)) {
				top = com.itsthejimjam.realcamera.client.Mc.clamp(r, 0, Math.max(0, rows() - ROWS));
				double gx = left() + 20;
				double gy = topY() + LIST_Y + (r - top) * ROW + 4;
				if (rowAt(gx, gy) != r) {
					return false;
				}
				if (here != null && r == 0) {
					up();
				} else {
					go(inside.get(r - (here == null ? 0 : 1)));
				}
				return true;
			}
		}
		return false;
	}

	public void testUse() {
		got.accept(here);
		leave();
	}
}
