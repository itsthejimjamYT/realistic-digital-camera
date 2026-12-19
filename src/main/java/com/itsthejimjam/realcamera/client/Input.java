package com.itsthejimjam.realcamera.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.input.KeyEvent;   // before 1.21.9: oldinput's stand-ins
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Keys and mouse buttons as the mod knows them (GLFW's numbers: left button 0, right 1, middle 2; Shift 1, Ctrl 2,
 * Alt 4) from what the game hands over, which since 26.3 are SDL's.
 */
public final class Input {
	public static final InputConstants.Type KEYBOARD =
			//? if >=26.3 {
			/*InputConstants.Type.KEYBOARD;
			*///?} else
			InputConstants.Type.KEYSYM;

	private Input() {
	}

	public static int key(KeyEvent e) {
		//? if >=26.3 {
		/*return GLFW.fromSdl(e.key());
		*///?} else
		return e.key();
	}

	/** The game's number of a key. */
	public static int game(int key) {
		//? if >=26.3 {
		/*return GLFW.toSdl(key);
		*///?} else
		return key;
	}

	public static int mods(KeyEvent e) {
		int m = e.modifiers();
		//? if >=26.3 {
		/*return ((m & InputConstants.MOD_SHIFT) != 0 ? 1 : 0) | ((m & InputConstants.MOD_CONTROL) != 0 ? 2 : 0)
				| ((m & InputConstants.MOD_ALT) != 0 ? 4 : 0) | ((m & InputConstants.MOD_SUPER) != 0 ? 8 : 0);
		*///?} else
		return m;
	}

	public static int button(MouseButtonEvent e) {
		int b = e.button();
		//? if >=26.3 {
		/*return b == 1 ? 0 : b == 3 ? 1 : b == 2 ? 2 : b - 1;
		*///?} else
		return b;
	}

	/** The game's number of a mouse button. */
	public static int gameButton(int b) {
		//? if >=26.3 {
		/*return b == 0 ? 1 : b == 1 ? 3 : b == 2 ? 2 : b + 1;
		*///?} else
		return b;
	}

	/** The game window's GLFW handle. */
	public static long window() {
		//? if >=1.21.9 {
		return net.minecraft.client.Minecraft.getInstance().getWindow().handle();
		//?} else
		/*return net.minecraft.client.Minecraft.getInstance().getWindow().getWindow();*/
	}

	//? if <1.21.9 {
	/*private static long lastClick;
	private static Object lastClickScreen;
	private static int lastClickButton = -1;

	/^* The modifier keys held now (Shift 1, Ctrl 2, Alt 4, Super 8): the game hands mouse buttons over without them. ^/
	public static int heldMods() {
		long w = window();
		int m = 0;
		if (InputConstants.isKeyDown(w, 340) || InputConstants.isKeyDown(w, 344)) {
			m |= 1;
		}
		if (InputConstants.isKeyDown(w, 341) || InputConstants.isKeyDown(w, 345)) {
			m |= 2;
		}
		if (InputConstants.isKeyDown(w, 342) || InputConstants.isKeyDown(w, 346)) {
			m |= 4;
		}
		if (InputConstants.isKeyDown(w, 343) || InputConstants.isKeyDown(w, 347)) {
			m |= 8;
		}
		return m;
	}

	/^* A button press as the newer game hands it over: with the modifier keys and whether it is a double click (the same
	    button on the same screen within 250 ms, as its MouseHandler decides). ^/
	public static MouseButtonEvent press(Object screen, double x, double y, int button, boolean[] doubleClick) {
		long now = net.minecraft.Util.getMillis();
		doubleClick[0] = lastClickScreen == screen && now - lastClick < 250L && lastClickButton == button;
		lastClick = now;
		lastClickScreen = screen;
		lastClickButton = button;
		return new MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, heldMods()));
	}

	public static MouseButtonEvent button(double x, double y, int button) {
		return new MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, heldMods()));
	}
	*///?}

	/** Shift is held now. */
	public static boolean shiftHeld() {
		//? if >=1.21.9 {
		return net.minecraft.client.Minecraft.getInstance().hasShiftDown();
		//?} else
		/*return (heldMods() & 1) != 0;*/
	}

	/** Ctrl (Cmd on a Mac) is held now. */
	public static boolean controlHeld() {
		//? if >=1.21.9 {
		return net.minecraft.client.Minecraft.getInstance().hasControlDown();
		//?} else
		/*return (heldMods() & (net.minecraft.client.Minecraft.ON_OSX ? 8 : 2)) != 0;*/
	}

	/** The key mapping is bound to the key of this event. */
	public static boolean matches(net.minecraft.client.KeyMapping map, KeyEvent e) {
		//? if >=1.21.9 {
		return map.matches(e);
		//?} else
		/*return map.matches(e.key(), e.scancode());*/
	}
}
