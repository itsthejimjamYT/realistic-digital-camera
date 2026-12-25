package com.itsthejimjam.realcamera.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The keys, the HUD and the per-tick work of photo mode. All of it only does anything while a camera is up
 * ({@link PhotoModeSession}); the client's entry point is {@link PhotoModeClient}.
 */
public final class PhotoControls {
	public static final String MOD_ID = "realcamera";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	//? if >=1.21.9 {
	static final KeyMapping.Category CATEGORY = new KeyMapping.Category(id("main"));
	//?} else
	/*static final String CATEGORY = "key.categories.realcamera.main";*/

	private static KeyMapping panelKey;
	private static KeyMapping focusKey;
	private static KeyMapping shootKey;
	private static KeyMapping cleanKey;
	private static KeyMapping blurKey;
	private static boolean cleanView = false;
	private static boolean reopenMenu = false;
	private static KeyMapping freezeKey;
	private static KeyMapping zoomInKey;
	private static KeyMapping zoomOutKey;
	private static KeyMapping hudKey;
	private static KeyMapping helpKey;
	private static int zoomHeld;

	/** The "open settings panel" mapping, so the panel can close on the same key. */
	public static KeyMapping panelKey() {
		return panelKey;
	}

	/** From {@link PhotoModeClient}, at the game's start. */
	static void init() {
		JbsConfig.load();
		CustomRecipes.load();

		shootKey = register("shoot", GLFW.GLFW_KEY_F8);
		cleanKey = register("clean_view", GLFW.GLFW_KEY_H);
		panelKey = register("panel", GLFW.GLFW_KEY_TAB);
		focusKey = register("focus", GLFW.GLFW_KEY_F);
		freezeKey = register("freeze", GLFW.GLFW_KEY_X);
		blurKey = register("blur_preview", GLFW.GLFW_KEY_B);
		zoomInKey = register("zoom_in", GLFW.GLFW_KEY_PAGE_UP);
		zoomOutKey = register("zoom_out", GLFW.GLFW_KEY_PAGE_DOWN);
		hudKey = register("game_hud", GLFW.GLFW_KEY_F6);
		helpKey = register("help", GLFW.GLFW_KEY_H);
		// the KEYS window's rows, in its order 
		Keys.add("settings", "Settings", panelKey, 0, 0);
		Keys.add("clean_view", "Clean View", cleanKey, 0, 0);
		Keys.add("shoot", "Shoot", shootKey, 0, 0);
		Keys.add("focus", "Focus", focusKey, 0, 0);
		Keys.add("zoom_in", "Zoom In", zoomInKey, Keys.CTRL, 0);
		Keys.add("zoom_out", "Zoom Out", zoomOutKey, Keys.CTRL, 0);
		Keys.add("hide_hud", "Game HUD", hudKey, 0, 0);
		Keys.add("freeze", "Freeze Time", freezeKey, 0, 1);
		Keys.add("preview_blur", "Blur While Editing", blurKey, 0, 1);
		Keys.add("help", "Help (Keys)", helpKey, Keys.CTRL, 1);
		Keys.load();
		Editor.load();

		Loader.hud(id("overlay"), SettingsOverlay::drawHud);

		Loader.tickStart(mc -> {
			TimeWeather.tick(mc);
			if (!FilterSession.isActive() || PhotoModeSession.noLensAttached()) {
				// Keybinds are inert outside photo mode, and with no lens on the mount the camera is dead: only
				// leaving it or opening its menu works. Drained, so a click queued now doesn't fire later.
				while (panelKey.consumeClick()) {
					// no-op
				}
				while (focusKey.consumeClick()) {
					// no-op
				}
				while (freezeKey.consumeClick() || shootKey.consumeClick()
						|| cleanKey.consumeClick()
						|| blurKey.consumeClick() || zoomInKey.consumeClick() || zoomOutKey.consumeClick()
						|| hudKey.consumeClick() || helpKey.consumeClick()) {
					// no-op
				}
				cleanView = false;
				return;
			}

			if (clicked(panelKey)) {
				// Keybinds aren't polled while a screen is open, so this only ever opens;
				// SettingsPanelScreen handles its own Tab/Esc to close. Also leaves Clean View.
				cleanView = false;
				McWorld.setScreen(new SettingsPanelScreen());
			}
			if (clicked(shootKey)) {
				PhotoCapture.request();
			}
			if (clicked(cleanKey)) {
				setCleanView(!cleanView);
			}

			if (clicked(focusKey)) {
				if (FilterSession.isFocusPicking()) {
					FilterSession.cancelFocusPick();
				} else {
					FilterSession.beginFocusPick();
				}
			}

			if (clicked(freezeKey)) {
				toggleFreeze();
			}
			if (clicked(blurKey)) {
				toggleBlurPreview();
			}
			if (clicked(hudKey)) {
				FilterSession.setGameHudShown(!FilterSession.gameHudShown());
			}
			if (clicked(helpKey)) {
				cleanView = false;
				McWorld.setScreen(new SettingsPanelScreen());
				Keys.setOpen(true);
			}
			// Zoom In / Out repeat while held: at once, after 0.40 s, then every tick (spec 1.1: every 0.06 s)
			clicked(zoomInKey);
			clicked(zoomOutKey);
			int zoom = zoomInKey.isDown() && Keys.modsHeld(zoomInKey) ? 1
					: zoomOutKey.isDown() && Keys.modsHeld(zoomOutKey) ? -1 : 0;
			if (zoom != 0) {
				if (zoomHeld == 0 || zoomHeld >= 8) {
					FilterSession.adjustZoom(zoom);
				}
				zoomHeld++;
			} else {
				zoomHeld = 0;
			}

			FilterSession.driveAutoExposure();
		});

		Loader.stopping(() -> {
			CustomRecipes.save();
			JbsConfig.saveIfDirty();
			Editor.saveIfChanged();
		});

	}

	private static void toggleBlurPreview() {
		DofParams.setPreviewBlur(!DofParams.previewBlur());
		Toast.show(DofParams.previewBlur() ? "Blur shown in the preview"
				: "Blur off in the preview (photos keep it; " + Keys.name(blurKey)
						+ " turns it back on)");
	}

	private static void toggleFreeze() {
		if (PhotoModeSession.studioTools() && Freeze.canFreeze()) {
			Freeze.setWorldFrozen(!Freeze.worldFrozen());
			Toast.show(Freeze.worldFrozen() ? "Time frozen" : "Time running");
		}
	}

	/** Photo mode's own keys while its menu is open (key mappings are not polled then). */
	public static boolean menuKey(KeyEvent event) {
		if (Keys.matches(shootKey, event)) {
			PhotoCapture.request();
		} else if (Keys.matches(freezeKey, event)) {
			toggleFreeze();
		} else if (Keys.matches(cleanKey, event)) {
			setCleanView(true);
		} else if (Keys.matches(blurKey, event)) {
			toggleBlurPreview();
		} else if (Keys.matches(hudKey, event)) {
			FilterSession.setGameHudShown(!FilterSession.gameHudShown());
		} else if (Keys.matches(helpKey, event)) {
			Keys.setOpen(true);
		} else if (Keys.matches(focusKey, event)) {
			var mc = Minecraft.getInstance();
			double mx = Mc.mouseX() / Math.max(1, mc.getWindow().getScreenWidth());
			double my = Mc.mouseY() / Math.max(1, mc.getWindow().getScreenHeight());
			// only over the picture, not over the menu strip or a side window
			if (SettingsPanelScreen.pointerOverPicture(Mc.mouseX() / Math.max(1, mc.getWindow().getScreenWidth()) * Ui.w(),
					Mc.mouseY() / Math.max(1, mc.getWindow().getScreenHeight()) * Ui.h()) && Framing.onPicture((float) mx, 1.0f - (float) my)) {
				FilterSession.setFocus((float) mx, 1.0f - (float) my);
				Toast.show("Focus set at the pointer");
			} else {
				Toast.error("Point at the scene, then press the focus key");
			}
		} else {
			return false;
		}
		return true;
	}

	/** Clean View: all of photo mode's drawing hidden except the framing bars. */
	public static boolean cleanView() {
		return cleanView && FilterSession.isActive();
	}

	public static void setCleanView(boolean on) {
		Minecraft mc = Minecraft.getInstance();
		if (on) {
			reopenMenu = Mc.screen() instanceof SettingsPanelScreen;
			if (FilterSession.isFocusPicking()) {
				FilterSession.cancelFocusPick();
			}
			if (reopenMenu) {
				McWorld.setScreen(null);
			}
			cleanView = true;
			PhotoModeSession.clearHint();
		} else {
			cleanView = false;
			if (reopenMenu && FilterSession.isActive()) {
				McWorld.setScreen(new SettingsPanelScreen());
			}
			reopenMenu = false;
		}
	}

	/** Photo mode closes while the menus are hidden: they stay closed. */
	static void endCleanView() {
		cleanView = false;
		reopenMenu = false;
	}

	public static String cleanKeyName() {
		return Keys.name(cleanKey);
	}

	public static String helpKeyName() {
		return Keys.name(helpKey);
	}

	public static boolean isHelpKey(KeyEvent event) {
		return Keys.matches(helpKey, event);
	}

	/** Zoom In / Out while the menu is open (the system's own key repeat repeats it). */
	public static boolean zoomKey(KeyEvent event) {
		int dir = Keys.matches(zoomInKey, event) ? 1 : Keys.matches(zoomOutKey, event) ? -1 : 0;
		if (dir != 0) {
			FilterSession.adjustZoom(dir);
		}
		return dir != 0;
	}

	/** Every queued press of a key is taken; true if one came with exactly the hotkey's modifier keys. */
	private static boolean clicked(KeyMapping k) {
		boolean any = false;
		while (k.consumeClick()) {
			any |= Keys.modsHeld(k);
		}
		return any;
	}

	public static String keyName(String which) {
		KeyMapping k = switch (which) {
			case "settings" -> panelKey;
			case "focus" -> focusKey;
			default -> shootKey;
		};
		return Keys.name(k);
	}

	private static KeyMapping register(String name, int defaultKey) {
		KeyMapping mapping = new KeyMapping("key.realcamera." + name,
				Input.KEYBOARD, Input.game(defaultKey), CATEGORY);
		return Loader.key(mapping);
	}
}
