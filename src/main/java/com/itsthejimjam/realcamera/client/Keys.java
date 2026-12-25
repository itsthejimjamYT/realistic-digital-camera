package com.itsthejimjam.realcamera.client;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;


import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

import org.lwjgl.glfw.GLFW;

/**
 * The KEYS window and photo mode's hotkeys with Ctrl / Shift / Alt.
 *
 * <p>Each hotkey is one of the game's key mappings (so it also shows in Options > Controls) plus the modifier keys
 * that must be held with it, kept in {@code config/realcamera_keys.properties}. Modifiers must match exactly, as in
 * the Zelda build: Ctrl+H does not fire H.
 */
public final class Keys {
	public static final int SHIFT = GLFW.GLFW_MOD_SHIFT, CTRL = GLFW.GLFW_MOD_CONTROL, ALT = GLFW.GLFW_MOD_ALT;
	private static final int ALL = SHIFT | CTRL | ALT;

	public static final class Action {
		final String id, label;
		final KeyMapping map;
		final int defMods, group;
		int mods;

		Action(String id, String label, KeyMapping map, int defMods, int group) {
			this.id = id;
			this.label = label;
			this.map = map;
			this.defMods = defMods;
			this.mods = defMods;
			this.group = group;
		}
	}

	private static final List<Action> ACTIONS = new ArrayList<>();
	private static final String[] GROUPS = {"CAMERA", "TIME & TOOLS"};
	private static final String[][] MOUSE = {
			{"Left-Click", "Shoot (menu closed)"},
			{"Right-Click", "Put the camera down"},
			{"Inventory Key", "Lens & filter (camera body)"},
			{"Scroll", "Zoom / change hovered setting"},
			{"Hold Right-Click", "Look around with menu open"},
			{"Middle-Click", "Reset a setting or hotkey"},
			{"Click Scene", "Focus there (menu open)"},
	};

	private static boolean open;
	private static Action listening;

	private Keys() {
	}

	public static void add(String id, String label, KeyMapping map, int defMods, int group) {
		ACTIONS.add(new Action(id, label, map, defMods, group));
	}

	private static Action of(KeyMapping map) {
		for (Action a : ACTIONS) {
			if (a.map == map) {
				return a;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ matching

	private static boolean down(int key) {
		//? if >=26.3 {
		/*return GLFW.glfwGetKey(Input.window(), key) == GLFW.GLFW_PRESS;
		*///?} elif >=1.21.9 {
		return com.mojang.blaze3d.platform.InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), key);
		//?} else
		/*return com.mojang.blaze3d.platform.InputConstants.isKeyDown(Input.window(), key);*/
	}

	private static int heldMods() {
		return (down(GLFW.GLFW_KEY_LEFT_SHIFT) || down(GLFW.GLFW_KEY_RIGHT_SHIFT) ? SHIFT : 0)
				| (down(GLFW.GLFW_KEY_LEFT_CONTROL) || down(GLFW.GLFW_KEY_RIGHT_CONTROL) ? CTRL : 0)
				| (down(GLFW.GLFW_KEY_LEFT_ALT) || down(GLFW.GLFW_KEY_RIGHT_ALT) ? ALT : 0);
	}

	/** The modifier keys held right now are exactly this hotkey's. */
	public static boolean modsHeld(KeyMapping map) {
		Action a = of(map);
		return a == null || heldMods() == a.mods;
	}

	public static boolean matches(KeyMapping map, KeyEvent event) {
		Action a = of(map);
		return Input.matches(map, event) && (a == null || (Input.mods(event) & ALL) == a.mods);
	}

	public static String name(KeyMapping map) {
		Action a = of(map);
		String key = letter(map);
		if (a == null || a.mods == 0) {
			return key;
		}
		return ((a.mods & CTRL) != 0 ? "Ctrl+" : "") + ((a.mods & SHIFT) != 0 ? "Shift+" : "")
				+ ((a.mods & ALT) != 0 ? "Alt+" : "") + key;
	}

	// ------------------------------------------------------------------ kept between game starts

	private static File file() {
		return new File(Minecraft.getInstance().gameDirectory, "config/realcamera_keys.properties");
	}

	public static void load() {
		try (FileInputStream in = new FileInputStream(file())) {
			Properties p = new Properties();
			p.load(in);
			for (Action a : ACTIONS) {
				a.mods = Integer.parseInt(p.getProperty(a.id, String.valueOf(a.defMods))) & ALL;
			}
		} catch (Exception e) {
			// no file yet: the defaults stand
		}
	}

	private static void save() {
		try (FileOutputStream out = new FileOutputStream(file())) {
			Properties p = new Properties();
			for (Action a : ACTIONS) {
				p.setProperty(a.id, String.valueOf(a.mods));
			}
			p.store(out, "Realistic Digital Camera: modifier keys of each hotkey (1 Shift, 2 Ctrl, 4 Alt, added up)");
		} catch (Exception e) {
			PhotoControls.LOGGER.warn("[Photo Mode] hotkeys not saved: {}", e.toString());
		}
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	private static void bind(Action a, int key, int mods) {
		a.map.setKey(Input.KEYBOARD.getOrCreate(Input.game(key)));
		a.mods = mods & ALL;
		save();
	}

	private static void toDefault(Action a) {
		a.map.setKey(a.map.getDefaultKey());
		a.mods = a.defMods;
		save();
	}

	private static boolean clash(Action a) {
		for (Action b : ACTIONS) {
			if (b != a && b.mods == a.mods && b.map.same(a.map) && !a.map.isUnbound()) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ the window

	public static boolean isOpen() {
		return open;
	}

	public static void setOpen(boolean on) {
		open = on;
		listening = null;
	}

	private static float x0, y0, x1, y1, colX, resetX0, resetX1, footY;
	private static final float ROW = 17.0f;
	private static final List<float[]> ROWS = new ArrayList<>();   // y of each action's row, in ACTIONS order

	public static void draw(GuiGraphicsExtractor gr, float mx, float my) {
		if (!open) {
			return;
		}
		float w = Math.min(Ui.w() - 20.0f, 560.0f);
		int perGroup0 = 0;
		for (Action a : ACTIONS) {
			perGroup0 += a.group == 0 ? 1 : 0;
		}
		float bodyH = Math.max((ACTIONS.size() + 2) * ROW + 12.0f, (MOUSE.length + 1) * ROW);
		float h = 46.0f + bodyH + 30.0f;
		x0 = (Ui.w() - w) * 0.5f;
		y0 = Math.max(6.0f, (Ui.h() - h) * 0.5f);
		x1 = x0 + w;
		y1 = y0 + h;
		Ui.fill(gr, 0, 0, Ui.w(), Ui.h(), 0x70000000);
		Ui.fill(gr, x0, y0, x1, y1, 0xF20C0C10);
		Ui.frame(gr, x0, y0, x1, y1, 1.0f, 0x78FFE24D);
		Ui.text(gr, "KEYS & HOTKEYS", x0 + 12.0f, y0 + 8.0f, Ui.TEXT * 1.35f, SideWindow.ACCENT, false);
		boolean overX = mx >= x1 - 24.0f && mx < x1 - 6.0f && my >= y0 + 6.0f && my < y0 + 24.0f;
		Ui.text(gr, "X", x1 - 19.0f, y0 + 9.0f, Ui.TEXT * 1.2f, overX ? SideWindow.ACCENT : SideWindow.LABEL, false);
		Ui.text(gr, listening != null ? "Press any key or combo (Ctrl/Shift/Alt + key)  -  Esc to cancel"
				: "Click a keybind to change (combos supported)  -  Middle-click resets", x0 + 12.0f, y0 + 27.0f,
				Ui.TEXT * 0.92f, SideWindow.DIM, false);
		Ui.fill(gr, x0 + 8.0f, y0 + 42.0f, x1 - 8.0f, y0 + 42.0f + Ui.px(), 0x22FFFFFF);

		colX = x0 + w * 0.5f;
		float y = y0 + 48.0f;
		ROWS.clear();
		int group = -1;
		for (Action a : ACTIONS) {
			if (a.group != group) {
				group = a.group;
				y += group > 0 ? 6.0f : 0.0f;
				Ui.text(gr, GROUPS[group], x0 + 12.0f, y + 3.0f, Ui.TEXT, SideWindow.ACCENT, false);
				y += ROW;
			}
			boolean hot = mx >= x0 + 8.0f && mx < colX - 8.0f && my >= y && my < y + ROW;
			boolean act = a == listening;
			if (hot || act) {
				Ui.fill(gr, x0 + 8.0f, y, colX - 8.0f, y + ROW, act ? 0x30FFE24D : 0x22FFE24D);
			}
			Ui.text(gr, a.label, x0 + 16.0f, y + 3.0f, Ui.TEXT, SideWindow.LABEL, false);
			String key = act ? "Press key(s)..." : name(a.map);
			float kw = Ui.textW(key, Ui.TEXT) + 12.0f;
			float kx1 = colX - 14.0f;
			Ui.frame(gr, kx1 - kw, y + 1.5f, kx1, y + ROW - 1.5f, 1.0f, act ? SideWindow.ACCENT : 0x5AFFFFFF);
			Ui.text(gr, key, kx1 - kw + 6.0f, y + 3.0f, Ui.TEXT, act ? SideWindow.ACCENT : SideWindow.VALUE, false);
			if (!act && clash(a)) {
				Ui.text(gr, " !", kx1 + 1.0f, y + 3.0f, Ui.TEXT, 0xFFF25C5C, false);
			}
			ROWS.add(new float[] {y, y + ROW});
			y += ROW;
		}

		Ui.fill(gr, colX, y0 + 48.0f, colX + Ui.px(), y0 + 46.0f + bodyH, 0x22FFFFFF);
		float ry = y0 + 48.0f;
		Ui.text(gr, "MOUSE & CAMERA", colX + 12.0f, ry + 3.0f, Ui.TEXT, SideWindow.ACCENT, false);
		ry += ROW;
		for (String[] m : MOUSE) {
			Ui.text(gr, m[0], colX + 16.0f, ry + 3.0f, Ui.TEXT, SideWindow.VALUE, false);
			Ui.text(gr, m[1], colX + 16.0f + Math.min(100.0f, (x1 - colX) * 0.38f), ry + 3.0f, Ui.TEXT * 0.95f,
					SideWindow.LABEL, false);
			ry += ROW;
		}

		footY = y1 - 26.0f;
		Ui.fill(gr, x0 + 8.0f, footY - 2.0f, x1 - 8.0f, footY - 2.0f + Ui.px(), 0x22FFFFFF);
		String reset = "Reset All Keys";
		resetX0 = x0 + 12.0f;
		resetX1 = resetX0 + Ui.textW(reset, Ui.TEXT) + 16.0f;
		boolean overReset = mx >= resetX0 && mx < resetX1 && my >= footY + 2.0f && my < footY + 20.0f;
		Ui.frame(gr, resetX0, footY + 2.0f, resetX1, footY + 20.0f, 1.0f, overReset ? SideWindow.ACCENT : 0x5AFFFFFF);
		Ui.text(gr, reset, resetX0 + 8.0f, footY + 5.0f, Ui.TEXT, overReset ? SideWindow.ACCENT : SideWindow.VALUE, false);
		String close = PhotoControls.helpKeyName() + " / Esc: close";
		Ui.text(gr, close, x1 - 12.0f - Ui.textW(close, Ui.TEXT * 0.92f), footY + 6.0f, Ui.TEXT * 0.92f, SideWindow.DIM,
				false);
	}

	/** Every click belongs to the window while it is open. */
	public static void click(float mx, float my, int button) {
		if (mx >= x1 - 24.0f && mx < x1 - 6.0f && my >= y0 + 6.0f && my < y0 + 24.0f) {
			setOpen(false);
			return;
		}
		if (button == 0 && mx >= resetX0 && mx < resetX1 && my >= footY + 2.0f && my < footY + 20.0f) {
			for (Action a : ACTIONS) {
				a.map.setKey(a.map.getDefaultKey());
				a.mods = a.defMods;
			}
			save();
			listening = null;
			Toast.show("All hotkeys reset to defaults");
			return;
		}
		for (int i = 0; i < ROWS.size() && i < ACTIONS.size(); i++) {
			float[] r = ROWS.get(i);
			if (mx >= x0 + 8.0f && mx < colX - 8.0f && my >= r[0] && my < r[1]) {
				Action a = ACTIONS.get(i);
				if (button == 0) {
					listening = listening == a ? null : a;
				} else {
					toDefault(a);
					listening = null;
					Toast.show(a.label + " reset to " + name(a.map));
				}
				return;
			}
		}
		listening = null;
	}

	/** Every key belongs to the window while it is open. */
	public static void key(KeyEvent event) {
		int key = Input.key(event);
		if (listening != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				listening = null;
				return;
			}
			if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT || key == GLFW.GLFW_KEY_LEFT_CONTROL
					|| key == GLFW.GLFW_KEY_RIGHT_CONTROL || key == GLFW.GLFW_KEY_LEFT_ALT || key == GLFW.GLFW_KEY_RIGHT_ALT
					|| key == GLFW.GLFW_KEY_LEFT_SUPER || key == GLFW.GLFW_KEY_RIGHT_SUPER || key == GLFW.GLFW_KEY_UNKNOWN) {
				return;   // waits for the key that goes with the modifier
			}
			Action a = listening;
			listening = null;
			bind(a, key, Input.mods(event));
			Toast.show(a.label + ": " + name(a.map));
			return;
		}
		if (key == GLFW.GLFW_KEY_ESCAPE || PhotoControls.isHelpKey(event)) {
			setOpen(false);
		}
	}

	public static String describe() {
		StringBuilder b = new StringBuilder();
		for (Action a : ACTIONS) {
			b.append(b.length() > 0 ? ", " : "").append(a.label).append(' ').append(name(a.map).toUpperCase(Locale.ROOT));
		}
		return b.toString();
	}

	/** For the background test: bind an action as the window would. */
	public static void testBind(String id, int key, int mods) {
		for (Action a : ACTIONS) {
			if (a.id.equals(id)) {
				if (key < 0) {
					toDefault(a);
				} else {
					bind(a, key, mods);
				}
			}
		}
	}

	/** The key's own name; a single letter as a capital (before 1.20 the game names them in small letters). */
	static String letter(net.minecraft.client.KeyMapping key) {
		String s = key.getTranslatedKeyMessage().getString();
		return s.length() == 1 ? s.toUpperCase(java.util.Locale.ROOT) : s;
	}
}
