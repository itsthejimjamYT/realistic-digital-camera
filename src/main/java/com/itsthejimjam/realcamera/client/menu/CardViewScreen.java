package com.itsthejimjam.realcamera.client.menu;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import com.itsthejimjam.realcamera.card.MemoryCard;
import com.itsthejimjam.realcamera.client.Input;
import com.itsthejimjam.realcamera.client.PhotoModeSession;
import com.itsthejimjam.realcamera.client.print.CardFiles;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import org.lwjgl.glfw.GLFW;

/**
 * The camera's View Photos: the photos on the card in the camera that is up, to look at, delete one by one, or format the
 * card. No editing here: that is the editing station's.
 */
public class CardViewScreen extends Screen {

	private static final int W = 340, H = 226;
	private static final int COLS = 3, ROWS = 5, CELL_W = 40, CELL_H = 27, GAP = 3, GRID_X = 8, GRID_Y = 22;
	private static final int VIEW_X = GRID_X + COLS * (CELL_W + GAP) + 5, VIEW_Y = GRID_Y, VIEW_W = W - VIEW_X - 8, VIEW_H = 147;
	private static final int BUTTON_H = 16, BUTTON_Y = H - BUTTON_H - 8;
	private static final int PANEL = 0xF01C1C1C, BORDER = 0xFF000000, TEXT = 0xFFE0E0E0, LABEL = 0xFF9A9A9A, PICKED = 0xFFFFC94D;
	private static final String[] BUTTONS = {"gui.realcamera.remove", "gui.realcamera.format_card", "gui.realcamera.open_folder", "gui.realcamera.view_close"};

	private final Screen parent;
	private final PhotoThumbs thumbs = new PhotoThumbs();
	private final List<File> photos = new ArrayList<>();
	private List<String> listed;
	private File picked;
	private int topRow;
	/** Which button waits for its second press: 0 Delete, 1 Format Card, -1 none. */
	private int sure = -1;
	private final FolderSize size = new FolderSize();

	public CardViewScreen(Screen parent) {
		super(Component.translatable("gui.realcamera.view_title"));
		this.parent = parent;
	}

	//? if <1.20 {
	/*private boolean shown;

	@Override
	protected void init() {
		if (!shown) {   // before 1.20 a screen is not told it was put up: once per showing, as added() from 1.20
			shown = true;
			added();
		}
		super.init();
	}
	*///?}

	//? if >=1.20
	@Override
	public void added() {
		//? if >=1.20
		super.added();
		thumbs.open();
		refresh();
	}

	@Override
	public void removed() {
		super.removed();
		//? if <1.20
		/*shown = false;*/
		thumbs.close();
	}

	@Override
	public void tick() {
		super.tick();
		if (!PhotoModeSession.isActive()) {
			com.itsthejimjam.realcamera.client.McWorld.setScreen(null);   // the camera went down behind this
			return;
		}
		refresh();
	}

	/** List the photos again when the card has other photos on it. */
	private void refresh() {
		ItemStack card = PhotoModeSession.card();
		List<String> now = MemoryCard.is(card) ? MemoryCard.photos(card) : List.of();
		if (now.equals(listed)) {
			return;
		}
		listed = now;
		size.look();
		photos.clear();
		sure = -1;
		for (String name : com.google.common.collect.Lists.reverse(now)) {   // (List.reversed is Java 21; old versions run 17)
			photos.add(CardFiles.find(name));
		}
		if (picked == null || !photos.contains(picked)) {
			picked = photos.isEmpty() ? null : photos.get(0);
		}
		topRow = com.itsthejimjam.realcamera.client.Mc.clamp(topRow, 0, Math.max(0, rows() - ROWS));
	}

	private void erase(boolean all) {
		var message = PhotoModeSession.cardEraser();
		if (message == null || photos.isEmpty() || !all && picked == null) {
			return;
		}
		ClientPlayNetworking.send(message.apply(all ? "" : picked.getName()));
		CardFiles.deleteAll(all ? List.copyOf(photos) : List.of(picked));
	}

	private void press(int button) {
		if (button == 3) {
			leave();
		} else if (button == 2) {
			CardFiles.openFolder();
		} else if (!photos.isEmpty()) {
			if (sure == button) {
				erase(button == 1);
				sure = -1;
			} else {
				sure = button;
			}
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

	private int top() {
		return (this.height - H) / 2;
	}

	private int rows() {
		return (photos.size() + COLS - 1) / COLS;
	}

	private int photoAt(double mx, double my) {
		double x = mx - left() - GRID_X;
		double y = my - top() - GRID_Y;
		int c = (int) Math.floor(x / (CELL_W + GAP));
		int r = (int) Math.floor(y / (CELL_H + GAP));
		if (c < 0 || c >= COLS || r < 0 || r >= ROWS || x - c * (CELL_W + GAP) >= CELL_W || y - r * (CELL_H + GAP) >= CELL_H) {
			return -1;
		}
		int i = (topRow + r) * COLS + c;
		return i < photos.size() ? i : -1;
	}

	private int buttonW() {
		return (W - 16 + 4) / BUTTONS.length - 4;
	}

	private int buttonX(int i) {
		return left() + 8 + i * (buttonW() + 4);
	}

	private int buttonAt(double mx, double my) {
		for (int i = 0; i < BUTTONS.length && my >= top() + BUTTON_Y && my < top() + BUTTON_Y + BUTTON_H; i++) {
			if (mx >= buttonX(i) && mx < buttonX(i) + buttonW()) {
				return i;
			}
		}
		return -1;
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
		int y = top();
		g.fill(x - 1, y - 1, x + W + 1, y + H + 1, BORDER);
		g.fill(x, y, x + W, y + H, PANEL);
		g.text(this.font, this.title, x + 8, y + 7, TEXT, false);
		ItemStack card = PhotoModeSession.card();
		String count = MemoryCard.is(card) ? photos.size() + " / " + MemoryCard.capacity(card)
				: Component.translatable("gui.realcamera.no_card").getString();
		g.text(this.font, count, x + W - 8 - this.font.width(count), y + 7, LABEL, false);

		int hover = photoAt(mx, my);
		for (int n = 0; n < ROWS * COLS; n++) {
			int i = topRow * COLS + n;
			int cx = x + GRID_X + n % COLS * (CELL_W + GAP);
			int cy = y + GRID_Y + n / COLS * (CELL_H + GAP);
			if (i >= photos.size()) {
				g.fill(cx, cy, cx + CELL_W, cy + CELL_H, 0xFF242424);
				continue;
			}
			File file = photos.get(i);
			if (file.equals(picked) || i == hover) {
				g.fill(cx - 1, cy - 1, cx + CELL_W + 1, cy + CELL_H + 1, file.equals(picked) ? PICKED : 0xFF8A8A8A);
			}
			PhotoThumbs.picture(g, this.font, thumbs.get(file), cx, cy, CELL_W, CELL_H, 0xFF0E0E0E, LABEL);
		}
		if (rows() > ROWS) {
			String page = (topRow + 1) + "-" + Math.min(rows(), topRow + ROWS) + " / " + rows();
			g.text(this.font, page, x + GRID_X, y + GRID_Y + ROWS * (CELL_H + GAP), LABEL, false);
		}
		if (picked != null) {
			PhotoThumbs.picture(g, this.font, thumbs.get(picked), x + VIEW_X, y + VIEW_Y, VIEW_W, VIEW_H, 0xFF0E0E0E, LABEL);
			g.text(this.font, FolderPickScreen.tail(this.font, picked.getName(), VIEW_W), x + VIEW_X, y + VIEW_Y + VIEW_H + 4, LABEL, false);
		} else {
			g.fill(x + VIEW_X, y + VIEW_Y, x + VIEW_X + VIEW_W, y + VIEW_Y + VIEW_H, 0xFF242424);
			String none = Component.translatable(MemoryCard.is(card) ? "gui.realcamera.card_empty" : "gui.realcamera.no_card").getString();
			g.text(this.font, none, x + VIEW_X + (VIEW_W - this.font.width(none)) / 2, y + VIEW_Y + VIEW_H / 2 - 4, LABEL, false);
		}
		g.text(this.font, size.text(), x + GRID_X, y + BUTTON_Y - 13, LABEL, false);
		for (int i = 0; i < BUTTONS.length; i++) {
			boolean on = i >= 2 || !photos.isEmpty();
			boolean hot = on && buttonAt(mx, my) == i;
			g.fill(buttonX(i), y + BUTTON_Y, buttonX(i) + buttonW(), y + BUTTON_Y + BUTTON_H, sure == i ? PICKED : hot ? 0xFF4A4A4A : 0xFF343434);
			String label = Component.translatable(sure == i ? "gui.realcamera.remove_sure" : BUTTONS[i]).getString();
			g.text(this.font, label, buttonX(i) + (buttonW() - this.font.width(label)) / 2, y + BUTTON_Y + 4,
					sure == i ? 0xFF1C1C1C : on ? TEXT : 0xFF6A6A6A, false);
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
		int i = photoAt(event.x(), event.y());
		if (i >= 0) {
			picked = photos.get(i);
			sure = -1;
			return true;
		}
		int hit = buttonAt(event.x(), event.y());
		if (hit >= 0) {
			press(hit);
		} else {
			sure = -1;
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
		topRow = com.itsthejimjam.realcamera.client.Mc.clamp(topRow - (int) Math.signum(scrollY), 0, Math.max(0, rows() - ROWS));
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
		int at = picked == null ? -1 : photos.indexOf(picked);
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			leave();
		} else if (at >= 0 && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
			int to = at + (key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_UP ? -COLS : COLS);
			if (to >= 0 && to < photos.size()) {
				picked = photos.get(to);
				sure = -1;
				topRow = com.itsthejimjam.realcamera.client.Mc.clamp(topRow, Math.max(0, to / COLS - ROWS + 1), to / COLS);
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ for the game test

	/** Photos listed, or -1 while the picked one is still being read. */
	public int testReady() {
		return picked != null && thumbs.get(picked).w == 0 && !thumbs.get(picked).failed ? -1 : photos.size();
	}

	public String testPicked() {
		return picked == null ? "" : picked.getName();
	}

	/** Press a button twice: 0 Delete, 1 Format Card. */
	public void testPress(int button) {
		press(button);
		press(button);
	}
}
