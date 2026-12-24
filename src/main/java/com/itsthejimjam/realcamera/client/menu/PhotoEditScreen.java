package com.itsthejimjam.realcamera.client.menu;

import java.io.File;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.Editor;
import com.itsthejimjam.realcamera.client.Input;
import com.itsthejimjam.realcamera.client.SideWindow;
import com.itsthejimjam.realcamera.client.Toast;
import com.itsthejimjam.realcamera.client.Ui;
import com.itsthejimjam.realcamera.client.print.PhotoEdit;
import com.itsthejimjam.realcamera.client.print.PhotoImages;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.lwjgl.glfw.GLFW;

/** Editing a saved photo at the editing station: the Editor of the creative camera, with the photo in place of the live picture. */
public class PhotoEditScreen extends Screen {

	private static final SideWindow WIN = new SideWindow("station_editor", 310.0f, 140.0f);
	private static final Identifier PICTURE = PhotoMode.id("edited_photo");
	private static final String[] BUTTONS = {"Save", "Reset All", "Cancel"};
	private static final float BAR_H = 34.0f, BUTTON_W = 84.0f, BUTTON_H = 20.0f;
	/** Long edge the photo is worked on at while its sliders move; saving uses the full size. */
	private static final int PREVIEW_EDGE = 2560;

	private final EditingStationScreen station;
	private final File photo;
	private PhotoEdit preview;
	private String problem;
	private String opened;         // the settings as they were when this opened
	private boolean saving;
	private boolean closed;
	private long warnedAt;         // when Escape said "not saved": it counts for as long as that is on the screen
	private String beingSaved;
	private boolean leaving;       // by the player's own wish, not closed by the game
	/** Changes to a photo that were not saved when the game closed the station (pushed away, dead, the block gone): offered again. */
	private static File draftOf;
	private static String draft;
	/** Ctrl+Z / Ctrl+Y: the settings before each change, newest first, and those that were undone. */
	private final java.util.ArrayDeque<String> undo = new java.util.ArrayDeque<>();
	private final java.util.ArrayDeque<String> redo = new java.util.ArrayDeque<>();
	private static final int UNDO_STEPS = 100;
	private String settled;        // the settings the next change starts from
	private String seen;           // as they were at the last look
	private int ticks;

	public PhotoEditScreen(EditingStationScreen station, File photo) {
		super(Component.translatable("gui.realcamera.edit"));
		this.station = station;
		this.photo = photo;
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
		Editor.beginPhoto(PhotoEdit.settings(photo));
		opened = Editor.write(false);
		settled = opened;
		seen = opened;
		if (photo.equals(draftOf)) {
			Editor.restore(draft);
			Toast.show("Your unsaved changes are back");
			draftOf = null;
			draft = null;
		}
		var mc = net.minecraft.client.Minecraft.getInstance();   // added() comes before the screen is given its game before 1.21.11
		var window = mc.getWindow();
		int edge = com.itsthejimjam.realcamera.client.Mc.clamp(Math.max(window.getWidth(), window.getHeight()), 640, PREVIEW_EDGE);
		EditingStationScreen.READER.execute(() -> {
			NativeImage pixels = null;
			try {
				pixels = PhotoImages.pixels(PhotoImages.read(photo, edge).image(), true);
			} catch (Throwable t) {   // also a photo too large for the memory
				PhotoMode.LOGGER.warn("[Photo Mode] could not read {}", photo.getName(), t);
			}
			NativeImage ready = pixels;
			mc.execute(() -> {
				if (ready == null) {
					problem = "This photo could not be read";
				} else if (closed) {
					ready.close();
				} else {
					preview = new PhotoEdit(ready);
					com.itsthejimjam.realcamera.client.print.Textures.register(PICTURE, preview.texture());
				}
			});
		});
	}

	@Override
	public void removed() {
		super.removed();
		//? if <1.20
		/*shown = false;*/
		closed = true;
		WIN.release();
		WIN.closeLists();
		if (!leaving && !saving && opened != null && !Editor.write(false).equals(opened)) {
			draftOf = photo;
			draft = Editor.write(false);
		}
		Editor.endPhoto();
		if (preview != null) {
			com.itsthejimjam.realcamera.client.print.Textures.release(PICTURE);
			preview.close();
			preview = null;
		}
	}

	/** One drag, or a run of wheel steps, is one change: it counts once the settings have stood still for a moment. */
	@Override
	public void tick() {
		super.tick();
		if (++ticks % 5 != 0 || WIN.busy() || Editor.dragging()) {
			return;
		}
		String now = Editor.write(false);
		if (now.equals(seen)) {
			settle(now);
		}
		seen = now;
	}

	private void settle(String now) {
		if (now.equals(settled)) {
			return;
		}
		undo.push(settled);
		// (a LUT is part of the settings, up to 4 MB of text: then fewer steps)
		while (undo.size() > (now.length() > 200_000 ? 10 : UNDO_STEPS)) {
			undo.removeLast();
		}
		redo.clear();
		settled = now;
	}

	private void step(java.util.ArrayDeque<String> from, java.util.ArrayDeque<String> to, String none) {
		if (WIN.busy() || Editor.dragging()) {
			return;
		}
		settle(Editor.write(false));
		if (from.isEmpty()) {
			Toast.show(none);
			return;
		}
		to.push(settled);
		settled = from.pop();
		seen = settled;
		Editor.restore(settled);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void back() {
		leaving = true;
		boolean stillThere = this.minecraft.player != null && this.minecraft.player.containerMenu == station.getMenu();
		com.itsthejimjam.realcamera.client.McWorld.setScreen(stillThere ? station : null);
	}

	/** Escape and Cancel: the first time with unsaved changes only says so. */
	@Override
	public void onClose() {
		if (saving) {
			return;
		}
		if (System.currentTimeMillis() - warnedAt > 5000L && !Editor.write(false).equals(opened)) {
			warnedAt = System.currentTimeMillis();
			Toast.error("Not saved. Press again to leave without saving");
			return;
		}
		back();
	}

	// ------------------------------------------------------------------ saving

	private void save() {
		if (saving || preview == null) {
			return;
		}
		saving = true;
		String settings = Editor.photoSettings();
		beingSaved = Editor.write(false);
		EditingStationScreen.READER.execute(() -> {
			try {
				if (settings == null) {
					PhotoEdit.forget(photo);
					this.minecraft.execute(this::finished);
					return;
				}
				NativeImage pixels = PhotoImages.pixels(PhotoImages.read(photo, PhotoEdit.MAX_EDGE).image(), true);
				this.minecraft.execute(() -> develop(pixels, settings));
			} catch (Throwable t) {   // also a photo too large for the memory
				failed(t);
			}
		});
	}

	private void develop(NativeImage pixels, String settings) {
		PhotoEdit full = null;
		try {
			full = new PhotoEdit(pixels);
			PhotoEdit done = full;
			if (!(closed ? drawWith(done, settings) : done.draw())) {
				throw new IllegalStateException("the effect is not there");
			}
			done.read(picture -> {
				done.close();
				EditingStationScreen.READER.execute(() -> {
					try (picture) {
						PhotoEdit.save(photo, picture, settings);
						this.minecraft.execute(this::finished);
					} catch (Throwable t) {
						failed(t);
					}
				});
			});
		} catch (Throwable t) {
			if (full != null) {
				full.close();
			}
			failed(t);
		}
	}

	/** The station was closed by the game after Save was pressed: the settings are back in the Editor only for this. */
	private static boolean drawWith(PhotoEdit photo, String settings) {
		String other = Editor.editingPhoto() ? Editor.write(false) : null;
		if (other == null) {
			Editor.beginPhoto(settings);
		} else {
			Editor.restore(settings);
		}
		try {
			return photo.draw();
		} finally {
			if (other == null) {
				Editor.endPhoto();
			} else {
				Editor.restore(other);
			}
		}
	}

	private void finished() {
		saving = false;
		if (!closed) {
			back();
		}
	}

	private void failed(Throwable t) {
		PhotoMode.LOGGER.error("[Photo Mode] could not save the edit of {}", photo.getName(), t);
		this.minecraft.execute(() -> {
			saving = false;
			Toast.error("The edited photo could not be saved");
			if (closed) {
				draftOf = photo;
				draft = beingSaved;
			}
		});
	}

	// ------------------------------------------------------------------ drawing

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
		g.fill(0, 0, this.width, this.height, 0xFF141416);   // a plain dark room, to judge the picture by
	}

	@Override
	//? if >=26.4 {
	/*public void extractRenderState(GuiGraphicsExtractor g) {
		int mouseX = com.itsthejimjam.realcamera.client.Mc.guiMouseX(), mouseY = com.itsthejimjam.realcamera.client.Mc.guiMouseY();
		float partialTick = 0.0f;
	*///?} else if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
	//?} else if >=1.21.6 {
	/*public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
	*///?} else if >=1.20 {
	/*public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		//? if >=1.20.2 {
		/^this.renderBackground(g, mouseX, mouseY, partialTick);^/
		//?} else
		/^this.renderBackground(g);^/
	*///?} else {
	/*public void render(com.mojang.blaze3d.vertex.PoseStack pose, int mouseX, int mouseY, float partialTick) {
		GuiGraphicsExtractor g = new GuiGraphicsExtractor(pose);
		this.renderBackground(pose);
	*///?}
		Ui.measure();
		float areaW = Ui.w() - 310.0f - 42.0f;
		float areaH = Ui.h() - BAR_H - 24.0f;
		if (preview != null && preview.draw()) {
			float fit = Math.min(areaW / preview.width(), areaH / preview.height());
			float pw = preview.width() * fit;
			float ph = preview.height() * fit;
			int x0 = Math.round(Ui.toGui(14.0f + (areaW - pw) / 2.0f));
			int y0 = Math.round(Ui.toGui(12.0f + (areaH - ph) / 2.0f));
			int x1 = x0 + Math.max(1, Math.round(Ui.toGui(pw)));
			int y1 = y0 + Math.max(1, Math.round(Ui.toGui(ph)));
			com.itsthejimjam.realcamera.client.Ui.blit(g, PICTURE, x0, y0, 0.0f, 1.0f, x1 - x0, y1 - y0, 1, -1, 1, 1, 0xFFFFFFFF);   // upside down
			Editor.photoAt(Ui.fromGui(x0), Ui.fromGui(y0), Ui.fromGui(x1 - x0), Ui.fromGui(y1 - y0));
		}
		Ui.begin(g);
		try {
			float mx = Ui.fromGui(mouseX);
			float my = Ui.fromGui(mouseY);
			if (preview == null) {
				Ui.textCentered(g, problem == null ? "Reading the photo..." : problem, 14.0f + areaW / 2.0f, 12.0f + areaH / 2.0f,
						Ui.TEXT, SideWindow.LABEL, false);
			} else {
				Editor.drawMasks(g);
			}
			float top = Ui.h() - BAR_H;
			Ui.fill(g, 0, top, Ui.w(), Ui.h(), SideWindow.WIN_BG);
			Ui.text(g, photo.getName(), 14.0f, top + 11.0f, SideWindow.LABEL, false);
			for (int i = 0; i < BUTTONS.length; i++) {
				float x = buttonX(i);
				boolean on = !saving && (i > 0 || preview != null);
				boolean hot = on && buttonAt(mx, my) == i;
				Ui.fill(g, x, top + 7.0f, x + BUTTON_W, top + 7.0f + BUTTON_H, i == 0 && on ? SideWindow.ACCENT : hot ? 0x50FFFFFF : 0x28FFFFFF);
				Ui.textCentered(g, i == 0 && saving ? "Saving..." : BUTTONS[i], x + BUTTON_W / 2.0f, top + 11.0f, Ui.TEXT,
						i == 0 && on ? 0xFF141414 : on ? SideWindow.VALUE : SideWindow.DIM, false);
			}
			WIN.backText = "< STATION";
			WIN.plus = true;
			WIN.plusEnabled = Editor.maskCount() < Editor.MAX_MASKS;
			WIN.draw(g, "EDIT PHOTO", false, Editor.rows(), Editor.footer(), SideWindow.DIM, mx, my, top);
			Editor.drawMenu(g, mx, my);
			String said = Toast.current();
			if (said != null) {
				float half = Ui.textW(said) / 2.0f + 10.0f;
				float cx = 14.0f + areaW / 2.0f;
				Ui.fill(g, cx - half, top - 34.0f, cx + half, top - 12.0f, 0xD0000000);
				Ui.textCentered(g, said, cx, top - 29.0f, Ui.TEXT, Toast.isError() ? 0xFFF25C5C : SideWindow.VALUE, false);
			}
		} finally {
			Ui.end(g);
		}
	}

	private static float buttonX(int i) {
		return Ui.w() - 14.0f - (BUTTONS.length - i) * (BUTTON_W + 6.0f) + 6.0f;
	}

	private static int buttonAt(float mx, float my) {
		float y = Ui.h() - BAR_H + 7.0f;
		for (int i = 0; i < BUTTONS.length && my >= y && my < y + BUTTON_H; i++) {
			if (mx >= buttonX(i) && mx < buttonX(i) + BUTTON_W) {
				return i;
			}
		}
		return -1;
	}

	// ------------------------------------------------------------------ input (as the camera's menu handles its Editor tab)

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
		if (saving) {
			return true;
		}
		settle(Editor.write(false));   // what came before this click is a step of its own
		Ui.measure();
		float mx = Ui.fromGui(event.x());
		float my = Ui.fromGui(event.y());
		boolean left = Input.button(event) == 0;
		if (Editor.menuOpen() && (Editor.menuClick(mx, my) || left)) {
			return true;
		}
		if (Input.button(event) == 1) {
			Editor.release();
			WIN.closeLists();
			return true;
		}
		int res = WIN.click(mx, my, Input.button(event), event.hasShiftDown());
		if (res == 2) {
			onClose();
		} else if (res == 3) {
			float[] at = WIN.plusBox();
			Editor.openMenu(at[0], at[1]);
		}
		if (res != 0 || !left) {
			return true;
		}
		switch (buttonAt(mx, my)) {
			case 0 -> save();
			case 1 -> Editor.resetAll();
			case 2 -> onClose();
			default -> {
				if (preview != null && my < Ui.h() - BAR_H) {
					Editor.press(mx, my);
				}
			}
		}
		return true;
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
	//?} else {
	/*@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		MouseButtonEvent event = Input.button(mouseX, mouseY, button);
	*///?}
		if (Input.button(event) == 0) {
			WIN.release();
			Editor.release();
		}
		return true;
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
	//?} else {
	/*@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		MouseButtonEvent event = Input.button(mouseX, mouseY, button);
	*///?}
		if (Input.button(event) != 0 || saving) {
			return true;
		}
		Ui.measure();
		float mx = Ui.fromGui(event.x());
		float my = Ui.fromGui(event.y());
		if (WIN.busy()) {
			WIN.drag(mx, my, event.hasShiftDown());
		} else if (Editor.dragging()) {
			Editor.drag(mx, my);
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
		if (scrollY != 0 && !saving) {
			Ui.measure();
			WIN.wheel(Ui.fromGui(x), Ui.fromGui(y), scrollY > 0 ? 1 : -1, Input.shiftHeld());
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
		if (Input.key(event) == GLFW.GLFW_KEY_ESCAPE) {
			if (WIN.listOpen()) {
				WIN.closeLists();
			} else if (!Editor.closeMenu()) {
				onClose();
			}
			return true;
		}
		boolean ctrl = (Input.mods(event) & 2) != 0 || Input.controlHeld();
		if (!saving && ctrl && (Input.key(event) == GLFW.GLFW_KEY_Z || Input.key(event) == GLFW.GLFW_KEY_Y)) {
			if (Input.key(event) == GLFW.GLFW_KEY_Z && !event.hasShiftDown()) {
				step(undo, redo, "Nothing to undo");
			} else {
				step(redo, undo, "Nothing to redo");
			}
			return true;
		}
		if (!saving && (event.isUp() || event.isDown() || event.isLeft() || event.isRight() || event.isConfirmation())) {
			WIN.key(event.isUp() ? 0 : event.isDown() ? 1 : event.isLeft() ? 2 : event.isRight() ? 3 : 4);
			return true;
		}
		return true;
	}

	// ------------------------------------------------------------------ for the game test

	public boolean testReady() {
		return preview != null;
	}

	public void testSave() {
		save();
	}

	/** The middle of a row of the side window, in the window's own pixels of the interface; null when it is not shown. */
	public double[] testRow(String label) {
		float[] at = WIN.rowCentre(label);
		return at == null ? null : new double[] {Ui.toGui(at[0]), Ui.toGui(at[1])};
	}
}
