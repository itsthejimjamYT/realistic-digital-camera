package com.itsthejimjam.realcamera.client.menu;

import java.util.ArrayList;
import java.util.List;

import com.itsthejimjam.realcamera.Comp;
import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.Input;
import com.itsthejimjam.realcamera.client.McWorld;
import com.itsthejimjam.realcamera.client.Ui;
import com.itsthejimjam.realcamera.client.print.PrintPhotos;
import com.itsthejimjam.realcamera.print.Album;
import com.itsthejimjam.realcamera.print.Print;
import com.itsthejimjam.realcamera.print.PrintItem;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.lwjgl.glfw.GLFW;

/** The photo album open in the hands: two pages, a photo on each with a line of writing under it. */
public class AlbumScreen extends Screen {

	private static final int COVER = 0xFF5A3520, COVER_EDGE = 0xFF3B2114, PAPER = 0xFFF1E7D0, FOLD = 0xFFD9CBAE, INK = 0xFF3A2D20, FAINT = 0xFF8C7B62;
	private static final int BUTTON = 0xFFDDCFB2, HOT = 0xFFC9B893, WRITE = 0xFFFFFBEF;
	private static final int PREVIOUS = 0, NEXT = 1, ADD = 2, CLOSE = 3, TAKE = 4, EARLIER = 5, LATER = 6, PHOTO = 7, NOTE = 8, PICK = 9;

	/** Something to click: {@code at} = the page or inventory slot it is for. */
	private record Spot(int what, int at, int x, int y, int w, int h, String label) {
		boolean holds(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final boolean offhand;
	/** The left page shown, always even. */
	private int left;
	/** Page seen large, page being written under; -1 = none. */
	private int large = -1, writing = -1;
	private String text = "";
	/** The prints in the pockets are shown to pick from. */
	private boolean picking;
	private int pickTop;
	/** Pages at the last tick, to see one come in; -1 = just opened. */
	private int seen = -1;
	private int ticks;

	public AlbumScreen(boolean offhand) {
		super(Component.translatable("item.realcamera.photo_album"));
		this.offhand = offhand;
	}

	private ItemStack album() {
		var player = Minecraft.getInstance().player;
		return player == null ? ItemStack.EMPTY : player.getItemInHand(offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
	}

	/** The pages as they are once the world has done what was sent to it: so each change is told against the right ones. */
	private List<Album.Page> pages() {
		if (pages == null) {
			pages = inHand = Album.pages(album());
		}
		return pages;
	}

	private List<Album.Page> pages, inHand;
	private int waited;

	/** Follow the album in the hand: when it changes, and when the world did not do what was asked. */
	private void follow() {
		List<Album.Page> now = Album.pages(album());
		boolean same = now.equals(pages());
		if (!now.equals(inHand) || !same && ++waited > 40) {
			pages = now;
			same = true;
		}
		inHand = now;
		if (same) {
			waited = 0;
		}
	}

	private void send(int what, int index, int to, String note) {
		List<Album.Page> after;
		if (what == Album.ADD) {
			after = new ArrayList<>(pages());
			after.add(Album.page(Minecraft.getInstance().player.getInventory().getItem(to)));
		} else {
			after = Album.changed(pages(), what, index, to, note);
		}
		if (after == null) {
			return;
		}
		ClientPlayNetworking.send(new Album.Edit(offhand, Album.mark(pages()), what, index, to, note));
		pages = after;
		waited = 0;
	}

	@Override
	public void tick() {
		super.tick();
		ticks++;
		if (!Album.is(album())) {
			McWorld.setScreen(null);
			return;
		}
		follow();
		int n = pages().size();
		if (picking && n > seen && seen >= 0) {
			left = n;   // turn to the print that was just put in
		}
		seen = n;
		left = Math.max(0, Math.min(left, (n - 1) / 2 * 2));
		if (large >= n) {
			large = -1;
		}
		if (writing >= n) {
			writing = -1;
		}
		if (picking && prints().isEmpty()) {
			picking = false;
		}
	}

	@Override
	public void removed() {
		super.removed();
		written();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Keep what was written. */
	private void written() {
		if (writing >= 0 && writing < pages().size() && !text.strip().equals(pages().get(writing).note()) && Minecraft.getInstance().getConnection() != null) {
			send(Album.NOTE, writing, 0, text);
		}
		writing = -1;
	}

	/** Inventory slots with prints in them. */
	private List<Integer> prints() {
		List<Integer> out = new ArrayList<>();
		var player = Minecraft.getInstance().player;
		for (int i = 0; player != null && i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (s.getItem() instanceof PrintItem && Comp.has(s, PhotoMode.PRINT)) {
				out.add(i);
			}
		}
		return out;
	}

	private int w() {
		return Math.min(410, this.width - 12);
	}

	private int h() {
		return Math.min(236, this.height - 8);
	}

	private int x0() {
		return (this.width - w()) / 2;
	}

	private int y0() {
		return (this.height - h()) / 2;
	}

	private static String say(String key, Object... with) {
		return Component.translatable("gui.realcamera.album." + key, with).getString();
	}

	private static final int CELL = 58;

	private int pickCols() {
		return Math.max(1, (w() - 24) / CELL);
	}

	private int pickRows() {
		return Math.max(1, (h() - 60) / CELL);
	}

	/** All there is to click now, the topmost last. */
	private List<Spot> spots() {
		List<Spot> out = new ArrayList<>();
		int x = x0(), y = y0(), w = w(), h = h();
		if (large >= 0) {
			return out;
		}
		int by = y + h - 24;
		if (picking) {
			List<Integer> prints = prints();
			int cols = pickCols();
			for (int n = 0; n < pickRows() * cols && pickTop * cols + n < prints.size(); n++) {
				out.add(new Spot(PICK, prints.get(pickTop * cols + n), x + 12 + n % cols * CELL, y + 28 + n / cols * CELL, CELL - 4, CELL - 4, ""));
			}
			out.add(new Spot(ADD, 0, x + w / 2 - 40, by, 80, 14, say("done")));
			return out;
		}
		List<Album.Page> pages = pages();
		int half = w / 2;
		for (int side = 0; side < 2 && left + side < pages.size(); side++) {
			int px = x + 8 + side * (half - 4), pw = half - 12, at = left + side;
			out.add(new Spot(PHOTO, at, px + 8, y + 14, pw - 16, h - 88, ""));
			out.add(new Spot(NOTE, at, px + 6, y + h - 71, pw - 12, 13, ""));
			int bx = px + pw / 2;
			out.add(new Spot(EARLIER, at, bx - 50, y + h - 43, 14, 13, "<"));
			out.add(new Spot(TAKE, at, bx - 34, y + h - 43, 68, 13, say("take")));
			out.add(new Spot(LATER, at, bx + 36, y + h - 43, 14, 13, ">"));
		}
		if (left > 0) {
			out.add(new Spot(PREVIOUS, 0, x + 14, by, 22, 14, "<<"));
		}
		if (left + 2 < pages.size()) {
			out.add(new Spot(NEXT, 0, x + w - 36, by, 22, 14, ">>"));
		}
		out.add(new Spot(ADD, 0, x + half - 86, by, 80, 14, say("add")));
		out.add(new Spot(CLOSE, 0, x + half + 6, by, 80, 14, say("close")));
		return out;
	}

	private boolean on(Spot s) {
		return switch (s.what) {
			case ADD -> picking || !prints().isEmpty() && pages().size() < Album.MAX_PAGES;
			case EARLIER -> s.at > 0;
			case LATER -> s.at + 1 < pages().size();
			default -> true;
		};
	}

	private void press(Spot s) {
		if (s.what != NOTE || s.at != writing) {
			written();
		}
		if (!on(s)) {
			return;
		}
		switch (s.what) {
			case PREVIOUS -> left -= 2;
			case NEXT -> left += 2;
			case ADD -> {
				picking = !picking;
				pickTop = 0;
			}
			case CLOSE -> onClose();
			case TAKE -> send(Album.TAKE, s.at, 0, "");
			case EARLIER -> move(s.at, s.at - 1);
			case LATER -> move(s.at, s.at + 1);
			case PHOTO -> large = s.at;
			case NOTE -> {
				if (writing != s.at) {
					writing = s.at;
					text = pages().get(s.at).note();
				}
			}
			case PICK -> {
				if (pages().size() < Album.MAX_PAGES) {
					send(Album.ADD, 0, s.at, "");
				}
			}
			default -> {
			}
		}
	}

	private void move(int from, int to) {
		send(Album.MOVE, from, to, "");
		left = to / 2 * 2;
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
		g.fill(0, 0, this.width, this.height, 0xB0000000);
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
		int x = x0(), y = y0(), w = w(), h = h();
		List<Album.Page> pages = pages();
		if (large >= 0 && large < pages.size()) {
			Album.Page page = pages.get(large);
			int room = page.note().isEmpty() ? 0 : 16;
			photo(g, page.print(), 12, 10, this.width - 24, this.height - 20 - room);
			g.text(this.font, page.note(), (this.width - this.font.width(page.note())) / 2, this.height - 18, 0xFFFFFFFF, false);
			return;
		}
		g.fill(x, y, x + w, y + h, COVER_EDGE);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, COVER);
		g.fill(x + 6, y + 6, x + w - 6, y + h - 6, PAPER);
		List<Spot> spots = spots();
		if (picking) {
			String title = say("pick", pages.size(), Album.MAX_PAGES);
			g.text(this.font, title, x + (w - this.font.width(title)) / 2, y + 13, INK, false);
		} else {
			for (int i = 0; i < 6; i++) {   // the fold
				int shade = i < 2 ? FOLD : i < 4 ? 0xFFE3D6BB : 0xFFEADFC6;
				g.fill(x + w / 2 - i - 1, y + 6, x + w / 2 - i, y + h - 6, shade);
				g.fill(x + w / 2 + i, y + 6, x + w / 2 + i + 1, y + h - 6, shade);
			}
			if (pages.isEmpty()) {
				String none = say(prints().isEmpty() ? "empty" : "empty_add");
				int cx = x + 14, cw = w / 2 - 28;
				int line = y + h / 2 - 20;
				String now = "";
				for (String word : (none + " ").split("(?<= )")) {   // (the game's own wrapped text has a shadow: a blur on paper)
					if (!now.isEmpty() && this.font.width(now + word.strip()) > cw) {
						g.text(this.font, now, cx, line, FAINT, false);
						line += 10;
						now = "";
					}
					now += word;
				}
				g.text(this.font, now, cx, line, FAINT, false);
			}
		}
		for (Spot s : spots) {
			boolean hot = on(s) && s.holds(mx, my);
			switch (s.what) {
				case PHOTO -> photo(g, pages.get(s.at).print(), s.x, s.y, s.w, s.h);
				case PICK -> {
					ItemStack stack = Minecraft.getInstance().player.getInventory().getItem(s.at);
					g.fill(s.x, s.y, s.x + s.w, s.y + s.h, hot ? HOT : BUTTON);
					Print print = Comp.get(stack, PhotoMode.PRINT);
					if (print != null) {
						photo(g, print, s.x + 3, s.y + 3, s.w - 6, s.h - 6);
					}
					if (stack.getCount() > 1) {
						String n = "x" + stack.getCount();
						g.fill(s.x + s.w - this.font.width(n) - 4, s.y + s.h - 11, s.x + s.w, s.y + s.h, PAPER);
						g.text(this.font, n, s.x + s.w - this.font.width(n) - 2, s.y + s.h - 9, INK, false);
					}
				}
				case NOTE -> {
					Album.Page page = pages.get(s.at);
					boolean now = writing == s.at;
					String line = now ? text + (ticks / 6 % 2 == 0 ? "_" : " ") : page.note().isEmpty() ? hot ? say("write") : "" : page.note();
					if (now || hot) {
						g.fill(s.x, s.y, s.x + s.w, s.y + s.h, now ? WRITE : 0xFFE9DDC2);
					}
					line = now ? FolderPickScreen.tail(this.font, line, s.w - 4) : head(line, s.w - 4);
					g.text(this.font, line, s.x + (s.w - this.font.width(line)) / 2, s.y + 3, page.note().isEmpty() && !now ? FAINT : INK, false);
					Print p = page.print();
					String by = head((s.at + 1) + (p.by().isEmpty() ? "" : "  -  " + say("by", p.by(), p.day())), s.w - 4);
					g.text(this.font, by, s.x + (s.w - this.font.width(by)) / 2, s.y + 16, FAINT, false);
				}
				default -> {
					g.fill(s.x, s.y, s.x + s.w, s.y + s.h, hot ? HOT : BUTTON);
					String label = head(s.label, s.w - 2);
					g.text(this.font, label, s.x + (s.w - this.font.width(label)) / 2, s.y + (s.h - 7) / 2, on(s) ? INK : 0xFFB5A684, false);
				}
			}
		}
	}

	private String head(String s, int w) {
		if (this.font.width(s) <= w) {
			return s;
		}
		return this.font.plainSubstrByWidth(s, Math.max(0, w - this.font.width("..."))) + "...";
	}

	/** A photo with its white edge, as large as fits. */
	private void photo(GuiGraphicsExtractor g, Print print, int x, int y, int w, int h) {
		float fit = Math.min((w - 6) / (float) print.pixelW(), (h - 6) / (float) print.pixelH());
		int pw = Math.max(1, Math.round(print.pixelW() * fit)), ph = Math.max(1, Math.round(print.pixelH() * fit));
		int px = x + (w - pw) / 2, py = y + (h - ph) / 2;
		g.fill(px - 2, py - 1, px + pw + 4, py + ph + 4, 0x40000000);
		g.fill(px - 3, py - 3, px + pw + 3, py + ph + 3, 0xFFFFFFFF);
		Identifier picture = PrintPhotos.texture(print.photo());
		if (picture == null) {
			g.fill(px, py, px + pw, py + ph, 0xFFCFC6B4);
			g.text(this.font, "...", px + pw / 2 - 3, py + ph / 2 - 4, FAINT, false);
		} else {
			Ui.blit(g, picture, px, py, 0.0f, 0.0f, pw, ph, 1, 1, 1, 1, 0xFFFFFFFF);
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
		if (large >= 0) {
			large = -1;
			return true;
		}
		for (Spot s : spots()) {
			if (s.holds(event.x(), event.y())) {
				press(s);
				return true;
			}
		}
		written();
		return true;
	}

	@Override
	//? if >=1.20.2 {
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
	//?} else {
	/*public boolean mouseScrolled(double x, double y, double scrollY) {
		double scrollX = 0;
	*///?}
		int d = -(int) Math.signum(scrollY);
		int n = pages().size();
		if (picking) {
			int rows = (prints().size() + pickCols() - 1) / pickCols();
			pickTop = com.itsthejimjam.realcamera.client.Mc.clamp(pickTop + d, 0, Math.max(0, rows - pickRows()));
		} else if (large >= 0) {
			large = com.itsthejimjam.realcamera.client.Mc.clamp(large + d, 0, Math.max(0, n - 1));
		} else if (n > 0) {
			written();
			left = com.itsthejimjam.realcamera.client.Mc.clamp(left + 2 * d, 0, (n - 1) / 2 * 2);
		}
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
		if (writing >= 0) {
			if (key == GLFW.GLFW_KEY_BACKSPACE && !text.isEmpty()) {
				text = text.substring(0, text.offsetByCodePoints(text.length(), -1));
			} else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				written();
			} else if (key == GLFW.GLFW_KEY_ESCAPE) {
				writing = -1;
			}
			return true;
		}
		int step = key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			if (large >= 0) {
				large = -1;
			} else if (picking) {
				picking = false;
			} else {
				onClose();
			}
		} else if (step != 0 && !picking && !pages().isEmpty()) {
			if (large >= 0) {
				large = com.itsthejimjam.realcamera.client.Mc.clamp(large + step, 0, pages().size() - 1);
				left = large / 2 * 2;
			} else {
				left = com.itsthejimjam.realcamera.client.Mc.clamp(left + 2 * step, 0, (pages().size() - 1) / 2 * 2);
			}
		}
		return true;
	}

	@Override
	//? if >=1.21.9 {
	public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
		int c = event.codepoint();
	//?} else {
	/*public boolean charTyped(char c, int modifiers) {
	*///?}
		if (writing >= 0 && c >= 32 && c != 127 && c != 0xA7 && text.length() + Character.charCount(c) <= Album.MAX_NOTE) {
			text += Character.toString(c);
		}
		return writing >= 0;
	}

	// ------------------------------------------------------------------ for the game test

	/** Clicks the first thing of this kind (for this page or slot, or any with -1); false when it is not there. */
	public boolean testPress(String what, int at) {
		int kind = List.of("previous", "next", "add", "close", "take", "earlier", "later", "photo", "note", "pick").indexOf(what);
		for (Spot s : spots()) {
			if (s.what == kind && (at < 0 || s.at == at)) {
				press(s);
				return true;
			}
		}
		return false;
	}
}
