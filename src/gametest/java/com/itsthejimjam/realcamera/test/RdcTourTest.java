package com.itsthejimjam.realcamera.test;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.DofParams;
import com.itsthejimjam.realcamera.client.Editor;
import com.itsthejimjam.realcamera.client.FilmParams;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.Framing;
import com.itsthejimjam.realcamera.client.Freeze;
import com.itsthejimjam.realcamera.client.Input;
import com.itsthejimjam.realcamera.client.Keys;
import com.itsthejimjam.realcamera.client.Lens;
import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.McWorld;
import com.itsthejimjam.realcamera.client.Photo16;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.PhotoControls;
import com.itsthejimjam.realcamera.client.PhotoModeSession;
import com.itsthejimjam.realcamera.client.SettingsPanelScreen;
import com.itsthejimjam.realcamera.client.SideWindow;
import com.itsthejimjam.realcamera.client.TimeWeather;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.lwjgl.glfw.GLFW;

/**
 * Every feature of the README once, in the real game with the released jar (tools/realtest.sh with RDC_TEST=RdcTourTest): the menu by
 * mouse and wheel, keys by key, and each picture setting judged by what it does to the picture. What RdcSmokeTest does (cards, station,
 * prints, album, tripod, drone) is not repeated here. A part that fails is noted and the next one runs.
 */
public class RdcTourTest extends RdcSmokeTest {
	private static final int LEFT = GLFW.GLFW_MOUSE_BUTTON_LEFT, RIGHT = GLFW.GLFW_MOUSE_BUTTON_RIGHT, MIDDLE = GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
	private static final double[] ALL = {0.02, 0.02, 0.98, 0.98}, SUBJECT = {0.44, 0.44, 0.56, 0.60}, BACK = {0.75, 0.05, 0.98, 0.45};   // (only books)

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		note("java " + System.getProperty("java.version"));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			//? if >=26.2 {
			world.getConnection().waitForChunksRender();
			//?} else
			/*world.getClientLevel().waitForChunksRender();*/
			context.waitTicks(20);
			scene();
			part("menu of the creative camera", () -> menu(true));
			part("exposure", this::exposure);
			part("focus and blur", this::focus);
			part("focus and black bars, a row that stays", this::bars);
			part("filters and film looks", this::looks);
			part("editor", this::editor);
			part("time and weather", this::weather);
			part("display", this::display);
			part("keys", this::keys);
			part("photos", this::photos);
			part("lenses", this::lenses);
			part("menu of the camera body", () -> menu(false));
			part("crafting", this::crafting);
		}
		note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
	}

	private void part(String name, Runnable what) {
		note("--- " + name);
		try {
			what.run();
		} catch (Throwable t) {
			wrong++;
			note("WRONG " + name + " stopped: " + t);
			for (int i = 0; i < Math.min(6, t.getStackTrace().length); i++) {
				note("    " + t.getStackTrace()[i]);
			}
		}
		ctx.runOnClient(mc -> {
			McWorld.setScreen(null);
			FilterSession.resetAll();
			Editor.resetAll();
			Freeze.setWorldFrozen(false);
		});
		ctx.waitTicks(3);
		if (get(PhotoModeSession::isActive)) {
			click(RIGHT);
		}
		if (get(PhotoModeSession::isActive)) {
			wrong++;
			note("WRONG after " + name + ": a right-click does not put the camera down");
			ctx.runOnClient(mc -> PhotoModeSession.exit());
			ctx.waitTicks(5);
		}
	}

	// ------------------------------------------------------------------ the place

	/** A block 4 blocks ahead, a wall of books 14 blocks away, coloured blocks and a pig between. */
	private void scene() {
		at("fill ~-14 ~-1 ~-6 ~14 ~-1 ~15 grass_block");
		at("fill ~-14 ~ ~-6 ~14 ~9 ~15 air");
		at("fill ~-14 ~ ~14 ~14 ~8 ~14 bookshelf");
		at("setblock ~ ~1 ~4 mossy_cobblestone");   // (nothing a right-click would open)
		at("setblock ~ ~ ~4 stone");
		String[] c = {"red", "yellow", "lime", "blue", "white", "black"};
		for (int i = 0; i < c.length; i++) {
			at("setblock ~" + (i < 3 ? i - 6 : i - 1) + " ~1 ~9 " + c[i] + "_concrete");
		}
		at("setblock ~3 ~2 ~9 sea_lantern");
		at("setblock ~-2 ~1 ~9 cyan_concrete");   // the colours the Editor's mixer has and the rest of the scene has not
		at("setblock ~-3 ~1 ~9 light_blue_concrete");
		at("setblock ~-2 ~ ~9 purple_concrete");
		at("setblock ~-3 ~ ~9 magenta_concrete");
		at("summon pig ~2 ~ ~6 {NoAI:1b,Silent:1b}");
		at("tp @p ~ ~ ~ 0 0");
		server.runCommand("gamemode creative @p");
		server.runCommand("time set 6000");
		server.runCommand("weather clear");
		ctx.waitTicks(40);
	}

	private void at(String command) {
		server.runCommand("execute as @p at @p run " + command);
	}

	private void up(ItemStack camera) {
		server.runCommand("time set 6000");
		hold(camera);
		if (!get(PhotoModeSession::isActive)) {
			click(RIGHT);
		}
		if (!get(PhotoModeSession::isActive)) {
			shot("camera_not_up");
			throw new IllegalStateException("the camera did not go up (picture camera_not_up)");   // the rest of this part would say nothing
		}
		ctx.waitTicks(10);
	}

	/** The creative camera, everything at its default, only the picture on the screen. */
	private void clean() {
		up(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		ctx.runOnClient(mc -> {
			FilterSession.resetAll();
			Editor.resetAll();
			Framing.setAspect("Native");
			FilterSession.setFocalMm(50);
			FilterSession.setGridIndex(0);
			PhotoControls.setCleanView(true);
		});
		ctx.waitTicks(20);
	}

	// ------------------------------------------------------------------ the menu, by mouse

	private void menu(boolean studio) {
		if (studio) {
			up(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		} else {
			ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
			PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_24_70MM), ItemStack.EMPTY, card()));
			up(body);
		}
		ctx.runOnClient(mc -> FilterSession.resetAll());
		key(GLFW.GLFW_KEY_TAB);
		check("Tab opens the menu", SettingsPanelScreen::isOpen);
		String who = studio ? "creative" : "body";
		String[] tabs = studio ? new String[] {"Camera", "Recipes", "Shot", "Time / Weather", "Editor", "Display", "Advanced Settings"}
				: new String[] {"Camera", "Recipes", "Shot", "Display", "Advanced Settings"};
		for (String tab : tabs) {
			clickAt(tab, LEFT);
			check("the tab " + tab + " opens by mouse", () -> SettingsPanelScreen.testTabName().equals(tab));
			shot("menu_" + who + "_" + tab.replaceAll("[^A-Za-z]", ""));
			int pages = get(SettingsPanelScreen::testPages), cells = 0;
			for (int page = 0; page < pages; page++) {
				for (String[] cell : get(SettingsPanelScreen::testCells)) {
					cells += cell(tab, cell) ? 1 : 0;
				}
				if (pages > 1) {   // the arrow at the right edge
					pointer(get(() -> new double[] {net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() - 3.0,
							SettingsPanelScreen.testPoint("@shutter")[1]}));
					String first = get(() -> SettingsPanelScreen.testCells()[0][0]);
					press(LEFT);
					check(tab + ": the arrow turns page " + (page + 1) + " of " + pages, () -> !SettingsPanelScreen.testCells()[0][0].equals(first));
					shot("menu_" + who + "_" + tab.replaceAll("[^A-Za-z]", "") + "_" + (page + 2));
				}
			}
			note(tab + ": " + cells + " cells worked by mouse on " + pages + " page(s)");
			if (studio && (tab.startsWith("Time") || tab.equals("Editor"))) {
				window(tab);
			}
		}
		key(GLFW.GLFW_KEY_TAB);
		check("Tab closes the menu", () -> !SettingsPanelScreen.isOpen() && PhotoModeSession.isActive());
	}

	/** One cell: the wheel changes it, a middle click puts it back, a left click flips it or opens its list (Escape closes that). */
	private boolean cell(String tab, String[] cell) {
		String label = cell[0], was = cell[1];
		if (cell[2].equals("button")) {
			return false;
		}
		clickAt(label, MIDDLE);
		String def = value(label);
		if (value(label) == null) {
			return false;   // (hidden by the setting before it)
		}
		if (get(() -> find(label)[2]).equals("locked")) {
			wheel(label, 1);
			String now = value(label);
			if (!def.equals(now) && !label.equals("Aperture") && !label.equals("Shutter Speed")) {   // (those two follow the light meter)
				bad(tab + " / " + label + " is locked and still changes: " + def + " -> " + now);
			}
			return true;
		}
		wheel(label, 1);
		if (def.equals(value(label))) {
			wheel(label, -1);
		}
		String moved = value(label);
		if (def.equals(moved)) {
			bad(tab + " / " + label + ": the wheel changes nothing (" + def + ")");
		}
		clickAt(label, MIDDLE);
		if (!def.equals(value(label))) {
			bad(tab + " / " + label + ": a middle click does not put it back: " + def + " -> " + moved + " -> " + value(label));
		}
		clickAt(label, LEFT);
		if (Integer.parseInt(cell[2]) == 2) {
			if (def.equals(value(label))) {
				bad(tab + " / " + label + ": a click does not flip it (" + def + ")");
			}
			clickAt(label, MIDDLE);
		} else {
			if (!get(SettingsPanelScreen::testPopup).equals(label)) {
				bad(tab + " / " + label + ": a click does not open its list");
			}
			ctx.getInput().pressKey(Input.game(GLFW.GLFW_KEY_ESCAPE));
			ctx.waitTicks(1);
			if (!get(SettingsPanelScreen::testPopup).isEmpty() || !get(SettingsPanelScreen::isOpen)) {
				bad(tab + " / " + label + ": Escape does not close only its list");
				ctx.runOnClient(mc -> SettingsPanelScreen.testOpenTab(tab));
				ctx.waitTicks(2);
			}
		}
		if (!was.equals(value(label)) && !tab.equals("Camera")) {
			note("  " + tab + " / " + label + ": " + was + " when opened, " + value(label) + " is its default");
		}
		return true;
	}

	/** The rows of a side window that are in view: the wheel over a slider changes it. */
	private void window(String tab) {
		int moved = 0;
		for (int section = 0; section < (tab.equals("Editor") ? 1 : 2); section++) {
			int s = section;
			ctx.runOnClient(mc -> TimeWeather.setSection(s));
			ctx.waitTicks(3);
			shot("window_" + tab.replaceAll("[^A-Za-z]", "") + "_" + section);
			for (String row : get(() -> SideWindow.testSliders(rows(tab)))) {
				double[] at = get(() -> SettingsPanelScreen.testPoint("#" + row));
				double bottom = get(() -> SettingsPanelScreen.testPoint(tab)[1]);
				if (at == null || at[1] > bottom - 30 || at[1] < 30) {
					continue;   // further down in the window
				}
				String before = get(() -> SideWindow.testValue(rows(tab), row));
				pointer(at);
				ctx.getInput().holdShift();   // (without it the wheel moves a window that is longer than its frame)
				for (int k = 0; k < 16 && before.equals(get(() -> SideWindow.testValue(rows(tab), row))); k++) {
					ctx.getInput().scroll(k < 8 ? 1 : -1);
					ctx.waitTicks(1);
				}
				ctx.getInput().releaseShift();
				String after = get(() -> SideWindow.testValue(rows(tab), row));
				if (before.equals(after)) {
					bad(tab + " / " + row + ": the wheel changes nothing (" + before + ")");
				}
				moved++;
			}
		}
		note(tab + ": " + moved + " sliders moved by wheel");
		clickAt("@bar:RESET PAGE", LEFT);
	}

	private static List<SideWindow.Row> rows(String tab) {
		return tab.equals("Editor") ? Editor.rows() : TimeWeather.rows();
	}

	private static String[] find(String label) {
		for (String[] c : SettingsPanelScreen.testCells()) {
			if (c[0].equals(label)) {
				return c;
			}
		}
		return null;
	}

	private String value(String label) {
		return get(() -> find(label) == null ? null : find(label)[1]);
	}

	private void wheel(String label, int dir) {
		pointer(get(() -> SettingsPanelScreen.testPoint(label)));
		ctx.getInput().scroll(dir);
		ctx.waitTicks(1);
	}

	private void clickAt(String label, int button) {
		pointer(get(() -> SettingsPanelScreen.testPoint(label)));
		press(button);
	}

	private void press(int button) {
		ctx.getInput().pressMouse(Input.gameButton(button));
		ctx.waitTicks(2);
	}

	/** The mouse to a place in the interface's own coordinates. */
	private void pointer(double[] gui) {
		if (gui == null) {
			throw new IllegalStateException("not on the screen");
		}
		double[] k = get(() -> {
			var w = net.minecraft.client.Minecraft.getInstance().getWindow();
			return new double[] {(double) w.getScreenWidth() / w.getGuiScaledWidth(), (double) w.getScreenHeight() / w.getGuiScaledHeight()};
		});
		ctx.getInput().setCursorPos(gui[0] * k[0], gui[1] * k[1]);
		ctx.waitTicks(1);
	}

	private void key(int glfw) {
		ctx.getInput().pressKey(Input.game(glfw));
		ctx.waitTicks(4);
	}

	private void bad(String what) {
		wrong++;
		note("WRONG " + what);
	}

	private void good(boolean ok, String what) {
		if (ok) {
			note("ok    " + what);
		} else {
			bad(what);
		}
	}

	private <T> T get(Supplier<T> what) {
		return ctx.computeOnClient(mc -> what.get());
	}

	private void set(Runnable what) {
		ctx.runOnClient(mc -> what.run());
	}

	// ------------------------------------------------------------------ pictures

	private BufferedImage picture(String name) {
		ctx.waitTicks(12);
		try {
			return javax.imageio.ImageIO.read(ctx.takeScreenshot(name).toFile());
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	private BufferedImage picture(String name, Runnable setting) {
		set(setting);
		return picture(name);
	}

	/** Mean red, green, blue and brightness of a part of the picture (0..255). */
	private static double[] mean(BufferedImage p, double[] r) {
		double[] m = new double[4];
		int n = 0;
		for (int y = (int) (r[1] * p.getHeight()); y < r[3] * p.getHeight(); y += 2) {
			for (int x = (int) (r[0] * p.getWidth()); x < r[2] * p.getWidth(); x += 2) {
				int c = p.getRGB(x, y);
				m[0] += c >> 16 & 255;
				m[1] += c >> 8 & 255;
				m[2] += c & 255;
				n++;
			}
		}
		for (int i = 0; i < 3; i++) {
			m[i] /= n;
		}
		m[3] = 0.299 * m[0] + 0.587 * m[1] + 0.114 * m[2];
		return m;
	}

	/** How much neighbouring pixels differ, as a share of the brightness there: sharp detail is high, blur is low. */
	private static double detail(BufferedImage p, double[] r) {
		double d = 0;
		int n = 0;
		for (int y = (int) (r[1] * p.getHeight()); y < r[3] * p.getHeight() - 1; y++) {
			for (int x = (int) (r[0] * p.getWidth()); x < r[2] * p.getWidth() - 1; x++) {
				int a = p.getRGB(x, y) >> 8 & 255;
				double right = a - (p.getRGB(x + 1, y) >> 8 & 255), down = a - (p.getRGB(x, y + 1) >> 8 & 255);
				d += right * right + down * down;   // squared: a soft edge has the same sum of steps as a hard one
				n++;
			}
		}
		return 100 * Math.sqrt(d / n) / Math.max(8, mean(p, r)[1]);
	}

	/** Mean difference of two pictures, 0..255. */
	private static double apart(BufferedImage a, BufferedImage b) {
		if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
			return 255;
		}
		double d = 0;
		int n = 0;
		for (int y = 0; y < a.getHeight(); y += 2) {
			for (int x = 0; x < a.getWidth(); x += 2) {
				int p = a.getRGB(x, y), q = b.getRGB(x, y);
				d += Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255));
				n += 3;
			}
		}
		return d / n;
	}

	private static String f(double v) {
		return String.format(java.util.Locale.ROOT, "%.2f", v);
	}

	private double noise;   // what two pictures with the same settings differ by

	private BufferedImage base(String name) {
		BufferedImage a = picture(name), b = picture(name + "_again");
		noise = apart(a, b);
		note("  the same picture twice differs by " + f(noise));
		return b;
	}

	private void changes(String what, BufferedImage base, BufferedImage now) {
		double d = apart(base, now);
		good(d > noise * 1.5 + 0.15, what + " changes the picture (" + f(d) + ")");
	}

	// ------------------------------------------------------------------ parts

	private static void shutter(double seconds) {
		int best = 0;
		double off = 1e9;
		for (int i = 0; i < FilterSession.SHUTTER_OPTIONS.length; i++) {
			FilterSession.setShutterIndex(i);
			double d = Math.abs(Math.log(FilterSession.getShutterSeconds() / seconds));
			if (d < off) {
				off = d;
				best = i;
			}
		}
		FilterSession.setShutterIndex(best);
	}

	private static void aperture(float f) {
		int best = 0;
		for (int i = 0; i < FilterSession.APERTURE_OPTIONS.length; i++) {
			FilterSession.setApertureIndex(i);
			float now = FilterSession.getAperture();
			FilterSession.setApertureIndex(best);
			if (Math.abs(now - f) < Math.abs(FilterSession.getAperture() - f)) {
				best = i;
			}
		}
		FilterSession.setApertureIndex(best);
	}

	private static void iso(int value) {
		for (int i = 1; i < FilterSession.ISO_MODE_OPTIONS.length; i++) {
			if (FilterSession.ISO_MODE_OPTIONS[i].equals(String.valueOf(value))) {
				FilterSession.setIsoModeIndex(i);
			}
		}
	}

	private void exposure() {
		clean();
		Runnable manual = () -> {
			FilterSession.setShootModeIndex(3);
			aperture(8);
			shutter(1 / 500.0);
			iso(200);
		};
		double m = mean(picture("exp_manual", manual), ALL)[3];
		double wide = mean(picture("exp_wide", () -> aperture(4)), ALL)[3];
		set(manual);
		double slow = mean(picture("exp_slow", () -> shutter(1 / 125.0)), ALL)[3];
		set(manual);
		double fast = mean(picture("exp_fast", () -> shutter(1 / 4000.0)), ALL)[3];
		set(manual);
		double iso = mean(picture("exp_iso", () -> iso(800)), ALL)[3];
		note("  brightness: M f/8 1/500 ISO 200 " + f(m) + ", f/4 " + f(wide) + ", 1/125 " + f(slow) + ", 1/4000 " + f(fast) + ", ISO 800 " + f(iso));
		good(wide > m + 8, "M: a wider aperture is brighter");
		good(slow > m + 8, "M: a slower shutter is brighter");
		good(fast < m - 8, "M: a faster shutter is darker");
		good(iso > m + 8, "M: a higher ISO is brighter");
		// (a stop of aperture, shutter and ISO weigh differently in ExposureParams on purpose, so they are only close)
		good(Math.abs(wide - slow) < 40 && Math.abs(wide - iso) < 40, "M: two stops by aperture, shutter or ISO are close to each other");
		String[] modes = {"P", "A", "S"};
		for (int i = 0; i < 3; i++) {
			int mode = i;
			double[] ev = new double[3];
			for (int e = 0; e < 3; e++) {
				int steps = FilterSession.EXPOSURE_OPTIONS.length, at = e == 0 ? steps / 2 : e == 1 ? 0 : steps - 1;
				ev[e] = mean(picture("exp_" + modes[i] + e, () -> {
					FilterSession.setShootModeIndex(mode);
					FilterSession.setIsoModeIndex(0);
					aperture(5.6f);
					shutter(1 / 250.0);
					FilterSession.setExposureIndex(at);
				}), ALL)[3];
				ctx.waitTicks(30);
			}
			note("  " + modes[i] + ": brightness " + f(ev[0]) + ", exposure compensation lowest " + f(ev[1]) + ", highest " + f(ev[2]) + "; "
					+ get(() -> "f/" + FilterSession.getAperture() + " " + FilterSession.getShutterLabel() + " ISO " + FilterSession.getIso()));
			good(ev[1] < ev[0] - 5 && ev[2] > ev[0] + 5, modes[i] + ": exposure compensation darkens and brightens");
			good(ev[0] > 50 && ev[0] < 200, modes[i] + ": the meter gives a normal exposure by day (" + f(ev[0]) + ")");
		}
		set(() -> {
			FilterSession.resetExposure();
			FilterSession.setShootModeIndex(1);
			aperture(2);
		});
		ctx.waitTicks(40);
		double s1 = get(FilterSession::getShutterSeconds);
		set(() -> aperture(11));
		ctx.waitTicks(40);
		double s2 = get(FilterSession::getShutterSeconds);
		int i2 = get(FilterSession::getIso);
		good(s2 > s1 || i2 > 200, "A: the shutter follows the aperture (" + s1 + " s, then " + s2 + " s, ISO " + i2 + ")");
		double[] cold = mean(picture("wb_low", () -> FilterSession.setWhiteBalanceIndex(0)), ALL),
				warm = mean(picture("wb_high", () -> FilterSession.setWhiteBalanceIndex(FilterSession.WB_OPTIONS.length - 1)), ALL);
		good(cold[2] / cold[0] > warm[2] / warm[0] * 1.15, "white balance: low is blue (" + f(cold[2] / cold[0]) + "), high is warm (" + f(warm[2] / warm[0]) + ")");
		for (int i = 0; i < 3; i++) {
			int which = i;
			set(() -> {
				FilterSession.resetWhiteBalance();
				FilterSession.setMeteringIndex(which);
			});
			ctx.waitTicks(30);
			double b = mean(picture("metering_" + i), ALL)[3];
			good(b > 25 && b < 230, "metering " + FilterSession.METERING_OPTIONS[i] + " gives a picture (" + f(b) + ")");
		}
		server.runCommand("time set 18000");
		ctx.waitTicks(80);
		set(() -> {
			FilterSession.resetMetering();
			FilterSession.setShootModeIndex(0);
		});
		ctx.waitTicks(60);
		note("  P at night: " + get(() -> "f/" + FilterSession.getAperture() + " " + FilterSession.getShutterLabel() + " ISO " + FilterSession.getIso()));
		good(get(FilterSession::getIso) > 400, "Auto ISO goes up at night");
		picture("exp_night");
		server.runCommand("time set 6000");
		ctx.waitTicks(40);
	}

	private void focus() {
		clean();
		set(() -> {
			FilterSession.setShootModeIndex(1);
			FilterSession.setApertureIndex(0);
			FilterSession.setFocus(0.5f, 0.5f);
		});
		ctx.waitTicks(40);
		BufferedImage near = picture("focus_near");
		BufferedImage small = picture("focus_f22", () -> aperture(22));
		ctx.waitTicks(20);
		double n1 = detail(near, BACK), s1 = detail(small, BACK), n2 = detail(near, SUBJECT);
		good(n1 < s1 * 0.6, "a wide aperture blurs the wall behind (detail " + f(n1) + " against " + f(s1) + " at f/22)");
		set(() -> FilterSession.setApertureIndex(0));
		// the focus key, the pointer to the wall, a click
		key(GLFW.GLFW_KEY_F);
		check("F starts picking the focus point", FilterSession::isFocusPicking);
		shot("focus_picking");
		set(() -> FilterSession.moveCursor(-net.minecraft.client.Minecraft.getInstance().getWindow().getScreenWidth() * 0.4, 0));
		click(LEFT);
		check("a click sets the point there", () -> !FilterSession.isFocusPicking() && FilterSession.getFocusU() < 0.35f);
		note("  focus point " + get(FilterSession::getFocusU) + " " + get(FilterSession::getFocusV));
		set(() -> PhotoControls.setCleanView(true));
		ctx.waitTicks(40);
		BufferedImage far = picture("focus_far");
		good(detail(far, BACK) > n1 * 1.5 && detail(far, SUBJECT) < n2 * 0.8, "focus on the wall: the wall is sharp (" + f(detail(far, BACK))
				+ "), the near block soft (" + f(detail(far, SUBJECT)) + " against " + f(n2) + ")");
		BufferedImage m4 = picture("focus_4m", () -> FilterSession.setFocusModeIndex(8));
		BufferedImage inf = picture("focus_infinity", () -> FilterSession.setFocusModeIndex(FilterSession.FOCUS_OPTIONS.length - 1));
		good(detail(m4, SUBJECT) > detail(inf, SUBJECT) * 1.2 && detail(inf, BACK) > detail(m4, BACK) * 1.3, "manual focus: "
				+ FilterSession.FOCUS_OPTIONS[8] + " against infinity (near block " + f(detail(m4, SUBJECT)) + " / " + f(detail(inf, SUBJECT)) + ", wall "
				+ f(detail(m4, BACK)) + " / " + f(detail(inf, BACK)) + ")");
		BufferedImage off = picture("dof_off", () -> FilterSession.setDofIndex(0));
		good(detail(off, SUBJECT) > detail(inf, SUBJECT) * 1.2, "Depth of Field off: no blur");
		set(() -> {
			FilterSession.resetDof();
			FilterSession.resetFocusMode();
			FilterSession.setFocus(0.5f, 0.5f);
		});
		String[] follows = get(FilterSession::focusFollowsOptions);
		for (int i = 0; i < follows.length; i++) {
			int which = i;
			set(() -> FilterSession.setFocusFollowsIndex(which));
			ctx.waitTicks(20);
			note("  focus follows " + follows[i] + ": " + get(FilterSession::focusFollowsLabel));
			shot("focus_follows_" + i);
		}
		set(() -> FilterSession.setFocusFollowsIndex(0));
		ctx.waitTicks(20);
		BufferedImage base = base("lens_straight");
		changes("Tilt", base, picture("lens_tilt", () -> Lens.set(8, 0, 0, 0)));
		changes("Tilt Direction", base, picture("lens_tilt_90", () -> Lens.set(8, 90, 0, 0)));
		changes("Shift X", base, picture("lens_shift_x", () -> Lens.set(0, 0, 8, 0)));
		changes("Shift Y", base, picture("lens_shift_y", () -> Lens.set(0, 0, 0, 8)));
		set(Lens::reset);
		good(apart(base, picture("lens_back")) < noise * 2 + 0.6, "the lens straight again: the picture as before");
	}

	/** Found by playing Photomode (2026-12-24): the focus on a black bar, and cells that came and went under the pointer. */
	private void bars() {
		up(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		set(() -> {
			FilterSession.resetAll();
			Framing.setAspect("1:1");
			FilterSession.setFocus(0.5f, 0.5f);
		});
		good(get(() -> Math.abs(Framing.ratio() - 1) < 0.001), "the frame is square");
		key(GLFW.GLFW_KEY_F);
		set(() -> FilterSession.moveCursor(-1e6, 0));
		ctx.waitTicks(2);
		shot("bars_picking");
		click(LEFT);
		float edge = get(FilterSession::getFocusU);
		int[] box = get(() -> Framing.cropRect(1000, (int) (1000.0 * net.minecraft.client.Minecraft.getInstance().getWindow().getHeight()
				/ net.minecraft.client.Minecraft.getInstance().getWindow().getWidth())));
		good(Math.abs(edge - box[0] / 1000.0) < 0.01, "the focus pointer stops at the picture's edge (" + edge + ", edge " + box[0] / 1000.0 + ")");
		set(() -> FilterSession.setFocus(0.5f, 0.5f));
		key(GLFW.GLFW_KEY_TAB);
		clickAt("Camera", LEFT);
		double[] gui = get(() -> {
			var w = net.minecraft.client.Minecraft.getInstance().getWindow();
			return new double[] {w.getGuiScaledWidth(), w.getGuiScaledHeight()};
		});
		pointer(new double[] {gui[0] * 0.03, gui[1] * 0.4});
		press(LEFT);
		good(get(FilterSession::getFocusU) == 0.5f, "a click on a black bar does not move the focus (" + get(FilterSession::getFocusU) + ")");
		pointer(new double[] {gui[0] * 0.45, gui[1] * 0.4});
		press(LEFT);
		good(Math.abs(get(FilterSession::getFocusU) - 0.45f) < 0.02f, "a click on the picture does (" + get(FilterSession::getFocusU) + ")");
		for (int page = 0; page < get(SettingsPanelScreen::testPages) && value("Tilt") == null; page++) {
			pointer(get(() -> new double[] {net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() - 3.0,
					SettingsPanelScreen.testPoint("@shutter")[1]}));
			press(LEFT);
		}
		String row = get(this::labels), was = value("Tilt");
		wheel("Tilt", 1);
		good(!was.equals(value("Tilt")) && row.equals(get(this::labels)), "tilting leaves the row as it is (" + was + " -> " + value("Tilt") + "; " + row + ")");
		shot("row_tilted");
		set(() -> FilterSession.setDofIndex(0));
		ctx.waitTicks(2);
		good(row.equals(get(this::labels)), "Depth of Field off leaves the row as it is");
		set(() -> {
			Lens.reset();
			FilterSession.resetDof();
			Framing.resetAspect();
		});
		key(GLFW.GLFW_KEY_TAB);
	}

	private String labels() {
		StringBuilder s = new StringBuilder();
		for (String[] c : SettingsPanelScreen.testCells()) {
			s.append(c[0]).append(" | ");
		}
		return s.toString();
	}

	private void looks() {
		clean();
		set(() -> {
			FilterSession.setShootModeIndex(3);
			aperture(8);
			shutter(1 / 60.0);
			iso(200);
		});
		BufferedImage base = base("look_none");
		double b = mean(base, ALL)[3];
		double nd = mean(picture("filter_nd8", () -> FilterSession.setFilterNdIndex(1)), ALL)[3];
		double nd3 = mean(picture("filter_nd1000", () -> FilterSession.setFilterNdIndex(3)), ALL)[3];
		good(nd < b * 0.7 && nd3 < nd * 0.5, "ND filters darken a manual exposure (" + f(b) + ", ND8 " + f(nd) + ", ND1000 " + f(nd3) + ")");
		set(FilterSession::resetFilterNd);
		changes("the polarizer", base, picture("filter_polarizer", () -> FilterSession.setPolarizerIndex(10)));
		set(FilterSession::resetPolarizer);
		changes("the mist filter", base, picture("filter_mist", () -> FilterSession.setMistIndex(10)));
		set(FilterSession::resetMist);
		List<BufferedImage> seen = new ArrayList<>();
		for (int i = 0; i < FilmParams.RECIPE_NAMES.length; i++) {
			int r = i;
			BufferedImage p = picture("recipe_" + i + "_" + FilmParams.RECIPE_NAMES[i].replaceAll("[^A-Za-z0-9]", ""), () -> FilterSession.setRecipeIndex(r));
			double d = apart(base, p), closest = 255;
			for (BufferedImage s : seen) {
				closest = Math.min(closest, apart(s, p));
			}
			seen.add(p);
			note("  film look " + FilmParams.RECIPE_NAMES[i] + ": " + f(d) + " from none, " + f(closest) + " from the nearest other");
			if (i > 0 && i < FilmParams.RECIPE_NAMES.length - 3 && (d < noise * 1.5 + 0.4 || closest < noise + 0.05)) {
				bad("film look " + FilmParams.RECIPE_NAMES[i] + " looks like another one or like none");
			}
		}
		for (int i = 2; i < 4; i++) {   // one with clarity, one with grain too
			int r = i;
			set(() -> FilterSession.setRecipeIndex(r));
			BufferedImage zero = picture("recipe_strength_0_" + i, () -> FilterSession.setStrengthIndex(0));
			good(apart(base, zero) < noise * 2 + 0.15, "the film look " + FilmParams.RECIPE_NAMES[i] + " at 0% is the plain picture (" + f(apart(base, zero)) + ")");
		}
		set(() -> {
			FilterSession.resetRecipeStrength();
			FilterSession.resetRecipe();
		});
		String[] names = {"Highlights", "Shadows", "Saturation", "Warmth", "Clarity"};
		for (int i = 0; i < 5; i++) {
			int t = i;
			changes("Recipes / " + names[i], base, picture("tweak_" + names[i], () -> Editor.setTweak(t, 5)));
			set(() -> Editor.setTweak(t, 0));
		}
		changes("Recipes / Vignette", base, picture("tweak_vignette", () -> Editor.setVignette(-80)));
		set(() -> Editor.setVignette(0));
		changes("Recipes / Bloom", base, picture("tweak_bloom", () -> {
			Editor.setBloom(true);
			Editor.setEffect(0, 100);
			Editor.setEffect(2, 20);
		}));
		set(() -> Editor.setBloom(false));
		changes("Recipes / Chromatic Aberration", base, picture("tweak_ca", () -> {
			Editor.setCa(true);
			Editor.setEffect(3, 100);
		}));
		set(() -> Editor.setCa(false));
		changes("Recipes / Grain", base, picture("tweak_grain", () -> Editor.setFull(Editor.GRAIN, 100)));
	}

	private void editor() {
		clean();
		set(() -> {
			FilterSession.setShootModeIndex(3);
			aperture(11);
			shutter(1 / 60.0);
			iso(200);
		});
		BufferedImage base = base("editor_none");
		int n = 0;
		for (String row : get(() -> SideWindow.testSliders(Editor.rows()))) {
			String plain = get(() -> Editor.write(true));
			// a grading saturation or a LUT amount shows only with its partner; hue alone does nothing, as in any editor
			boolean alone = !row.endsWith(" Hue") && !row.contains("GRAIN SIZE") && !row.contains("ROUGHNESS") && !row.contains("OPACITY") && !row.contains("Balance")
					|| row.startsWith("Camera Calibration") ;
			set(() -> SideWindow.testSet(Editor.rows(), row, 1.0f));
			ctx.waitTicks(1);
			BufferedImage p = picture("editor_" + String.format("%02d", n++));
			double d = apart(base, p);
			note("  " + row + " " + get(() -> SideWindow.testValue(Editor.rows(), row)) + ": " + f(d));
			if (alone && d < noise * 1.2 + 0.02) {
				bad("Editor / " + row + " at its highest changes nothing");
			}
			set(() -> Editor.read(plain, false));
		}
		note("  " + n + " sliders of the Editor");
		good(apart(base, picture("editor_back")) < noise * 2 + 0.6, "the Editor's settings read back: the picture as before");
		String[] masks = {"radial", "linear", "subject", "all but the middle"};
		for (int i = 0; i < 4; i++) {
			int k = i;
			set(() -> {
				Editor.addMask(k);
				SideWindow.testSet(Editor.rows(), "Basic/Exposure (EV)", 1.0f);
			});
			good(get(Editor::maskCount) == 1, "a " + masks[i] + " mask is added");
			ctx.waitTicks(20);
			changes("a brighter " + masks[i] + " mask", base, picture("mask_" + i));
			set(Editor::resetAll);
		}
		File dir = get(() -> net.minecraft.client.Minecraft.getInstance().gameDirectory);
		File recipe = new File(dir, "tour_recipe.ini"), cube = new File(dir, "tour.cube");
		set(() -> {
			Editor.testCurve(0.5f, 0.75f);
			SideWindow.testSet(Editor.rows(), "Basic/Saturation", 0.0f);
		});
		BufferedImage grey = picture("editor_curve_grey");
		double[] g = mean(grey, ALL);
		good(Math.abs(g[0] - g[2]) < 4, "saturation at its lowest: a grey picture (red " + f(g[0]) + ", blue " + f(g[2]) + ")");
		String[] io = new String[3];
		set(() -> {
			io[0] = String.valueOf(Editor.saveTo(recipe));
			Editor.resetAll();
		});
		BufferedImage reset = picture("editor_reset");
		set(() -> io[1] = Editor.loadFrom(recipe));
		BufferedImage back = picture("editor_loaded");
		good(io[0].equals("true") && apart(base, reset) < noise * 2 + 0.6 && apart(grey, back) < noise * 2 + 0.6,
				"a recipe saved to a file and opened again gives the same picture (" + io[0] + ", " + io[1] + ", " + f(apart(grey, back)) + ")");
		set(() -> {
			Editor.resetAll();
			StringBuilder s = new StringBuilder("LUT_3D_SIZE 2\n");
			for (int i = 0; i < 8; i++) {   // red and blue changed places
				s.append(i >> 2).append(' ').append(i >> 1 & 1).append(' ').append(i & 1).append('\n');
			}
			try {
				java.nio.file.Files.writeString(cube.toPath(), s);
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			io[2] = Editor.loadFrom(cube);
		});
		BufferedImage swapped = picture("editor_lut");
		double[] a = mean(base, ALL), c = mean(swapped, ALL);
		good(Math.abs(a[0] - c[2]) < 6 && Math.abs(a[2] - c[0]) < 6, "a LUT that swaps red and blue does so (" + io[2] + "; " + f(a[0]) + " " + f(a[2])
				+ " -> " + f(c[0]) + " " + f(c[2]) + ")");
		set(() -> {
			Editor.testNoCube();
			Editor.resetAll();
		});
		recipe.delete();
		cube.delete();
	}

	private void weather() {
		clean();
		set(() -> {
			FilterSession.setShootModeIndex(3);
			aperture(8);
			shutter(1 / 250.0);
			iso(200);
			TimeWeather.setSection(1);
		});
		BufferedImage base = base("weather_none");
		for (String row : new String[] {"ATMOS FOG", "RAIN", "SNOW", "STORM CLOUDS"}) {
			set(() -> SideWindow.testSet(TimeWeather.rows(), row, 1.0f));
			changes(row, base, picture("weather_" + row.replace(' ', '_')));
			if (row.equals("ATMOS FOG")) {
				BufferedImage fog = picture("weather_fog");
				for (String more : new String[] {"FOG BRIGHTNESS", "FOG DISTANCE"}) {
					set(() -> SideWindow.testSet(TimeWeather.rows(), more, 0.0f));
					changes(more, fog, picture("weather_" + more.replace(' ', '_')));
				}
			}
			set(TimeWeather::clearWeather);
		}
		set(() -> SideWindow.testSet(TimeWeather.rows(), "LIGHTNING", 1.0f));
		double most = 0;
		for (int i = 0; i < 12; i++) {
			most = Math.max(most, apart(base, picture("weather_lightning")));
		}
		good(most > noise + 0.5, "LIGHTNING flashes (" + f(most) + ")");
		set(TimeWeather::clearWeather);
		for (int i = 1; i < 3; i++) {
			int w = i;
			set(() -> TimeWeather.setWeatherIndex(w));
			ctx.waitTicks(120);
			note("  game weather " + get(() -> SideWindow.testValue(TimeWeather.rows(), "GAME WEATHER")));
			if (i == 1) {
				double d = apart(base, picture("weather_game_1"));
				good(d < noise + 1, "GAME WEATHER Clear leaves a clear day as it is (" + f(d) + ")");
			} else {
				changes("GAME WEATHER " + i, base, picture("weather_game_" + i));
			}
		}
		set(() -> TimeWeather.setWeatherIndex(0));
		ctx.waitTicks(120);
		long before = server.computeOnServer(s -> (long) s.getTickCount());
		double day = mean(picture("time_12"), ALL)[3], night = mean(picture("time_0", () -> TimeWeather.setHour(0)), ALL)[3];
		ctx.waitTicks(10);
		double evening = mean(picture("time_18", () -> TimeWeather.setHour(18)), ALL)[3];
		good(night < day * 0.6, "DAY TIME: midnight is dark (" + f(day) + " at noon, " + f(evening) + " at 18:00, " + f(night) + " at midnight)");
		set(TimeWeather::resetTime);
		ctx.waitTicks(10);
		good(Math.abs(mean(picture("time_reset"), ALL)[3] - day) < 12, "DAY TIME reset: day again");
		set(() -> TimeWeather.setSlowMotion(2));
		note("  slow motion " + get(TimeWeather::slowMotion) + ", ticks so far " + (server.computeOnServer(s -> (long) s.getTickCount()) - before));
		set(() -> TimeWeather.setSlowMotion(0));
	}

	private void display() {
		up(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		set(() -> {
			FilterSession.resetAll();
			FilterSession.setShootModeIndex(3);
			aperture(8);
			shutter(1 / 250.0);
			iso(200);
			FilterSession.setGridIndex(0);
			FilterSession.setHistogramIndex(0);
			FilterSession.setMeterIndex(0);
			FilterSession.fpsCounter = false;
		});
		BufferedImage base = base("display_none");
		for (int i = 1; i < FilterSession.GRID_TYPES.length; i++) {
			int g = i;
			BufferedImage p = picture("grid_" + i, () -> FilterSession.setGridIndex(g));
			good(apart(base, p) > noise + 0.03, "grid " + FilterSession.GRID_TYPES[i] + " is drawn (" + f(apart(base, p)) + ")");
		}
		set(() -> FilterSession.setGridIndex(0));
		for (int i = 1; i < 3; i++) {
			int h = i;
			changes("histogram " + FilterSession.HISTOGRAM_MODES[i], base, picture("histogram_" + i, () -> FilterSession.setHistogramIndex(h)));
		}
		set(() -> FilterSession.setHistogramIndex(0));
		BufferedImage meter = picture("meter", () -> FilterSession.setMeterIndex(1));
		good(apart(base, meter) > noise + 0.02, "the meter is drawn (" + f(apart(base, meter)) + ")");
		set(() -> FilterSession.setMeterIndex(0));
		BufferedImage peak = picture("peaking", () -> FilterSession.setPeakingIndex(1));
		good(apart(base, peak) > noise + 0.1, "focus peaking is drawn (" + f(apart(base, peak)) + ")");
		set(() -> {
			FilterSession.setPeakingIndex(0);
			shutter(1 / 15.0);
			aperture(1.8f);
			iso(1600);
		});
		BufferedImage bright = picture("clip_off"), clip = picture("clip_on", () -> FilterSession.setClipWarningIndex(1));
		good(apart(bright, clip) > noise + 0.1, "the clip warning marks an overexposed picture (" + f(apart(bright, clip)) + ")");
		set(() -> FilterSession.setClipWarningIndex(0));
		for (int i = 1; i < 3; i++) {   // (still overexposed: these pictures must not care)
			int d = i;
			BufferedImage p = picture("depth_" + i, () -> FilterSession.showDepth = d);
			changes("Show Depth " + FilterSession.SHOW_DEPTH[i], base, p);
			double front = mean(p, SUBJECT)[3], back = mean(p, BACK)[3];
			good(Math.abs(front - back) > 20, "Show Depth " + FilterSession.SHOW_DEPTH[i] + " tells near from far (" + f(front) + " / " + f(back) + ")");
		}
		set(() -> {
			FilterSession.showDepth = 0;
			shutter(1 / 250.0);
			aperture(8);
			iso(200);
		});
		for (int i = 1; i < Framing.ASPECT_OPTIONS.length; i++) {
			int a = i;
			BufferedImage p = picture("aspect_" + i, () -> Framing.setAspectIndex(a));
			note("  frame " + Framing.ASPECT_OPTIONS[i] + ": " + f(apart(base, p)) + ", photo " + get(Framing::outputWidth) + "x" + get(Framing::outputHeight));
		}
		set(Framing::resetAspect);
		for (int i = 1; i < 4; i++) {
			int c = i;
			good(apart(base, picture("overlay_" + i, () -> FilterSession.setHudAnchorIndex(c))) > noise + 0.05, "the overlay moves to " + FilterSession.HUD_ANCHORS[i]);
		}
	}

	private void keys() {
		up(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		key(GLFW.GLFW_KEY_H);
		check("H hides everything but the picture", PhotoControls::cleanView);
		shot("key_h");
		key(GLFW.GLFW_KEY_H);
		check("H again shows it", () -> !PhotoControls.cleanView());
		boolean blur = get(DofParams::previewBlur);
		key(GLFW.GLFW_KEY_B);
		check("B switches the blur of the preview", () -> DofParams.previewBlur() != blur);
		key(GLFW.GLFW_KEY_B);
		check("B again puts it back", () -> DofParams.previewBlur() == blur);
		key(GLFW.GLFW_KEY_F6);
		check("F6 shows the game's own HUD", FilterSession::gameHudShown);
		shot("key_f6");
		key(GLFW.GLFW_KEY_F6);
		check("F6 again hides it", () -> !FilterSession.gameHudShown());
		key(GLFW.GLFW_KEY_X);
		check("X freezes time", Freeze::worldFrozen);
		ctx.waitTicks(5);
		good(server.computeOnServer(sv -> sv.tickRateManager().isFrozen()), "the world stands still on the server too");
		key(GLFW.GLFW_KEY_X);
		check("X again: time runs", () -> !Freeze.worldFrozen());
		ctx.getInput().holdControl();
		ctx.getInput().pressKey(Input.game(GLFW.GLFW_KEY_H));
		ctx.getInput().releaseControl();
		ctx.waitTicks(4);
		check("Ctrl+H opens the list of keys", () -> Keys.isOpen() && SettingsPanelScreen.isOpen());
		shot("key_list");
		key(GLFW.GLFW_KEY_ESCAPE);
		check("Escape closes the list", () -> !Keys.isOpen());
		set(() -> McWorld.setScreen(null));
		ctx.waitTicks(3);
		float mm = get(FilterSession::currentFocalMm);
		ctx.getInput().scroll(2);
		ctx.waitTicks(3);
		float in = get(FilterSession::currentFocalMm);
		ctx.getInput().scroll(-4);
		ctx.waitTicks(3);
		float out = get(FilterSession::currentFocalMm);
		good(in > mm && out < in, "the wheel zooms in and out (" + mm + ", " + in + ", " + out + " mm)");
		float[] byKey = new float[2];
		for (int i = 0; i < 2; i++) {
			ctx.getInput().holdControl();
			ctx.getInput().holdKeyFor(Input.game(i == 0 ? GLFW.GLFW_KEY_PAGE_UP : GLFW.GLFW_KEY_PAGE_DOWN), 5);
			ctx.getInput().releaseControl();
			ctx.waitTicks(3);
			byKey[i] = get(FilterSession::currentFocalMm);
		}
		good(byKey[0] > out && byKey[1] < byKey[0], "Ctrl + Page Up / Page Down zoom in and out (" + out + ", " + byKey[0] + ", " + byKey[1] + " mm)");
		double[] at = get(() -> new double[] {player().getX(), player().getZ()});
		ctx.getInput().holdKeyFor(Input.game(GLFW.GLFW_KEY_A), 10);
		ctx.waitTicks(5);
		double[] now = get(() -> new double[] {player().getX(), player().getZ()});
		note("  walking with the camera up: moved " + f(Math.hypot(now[0] - at[0], now[1] - at[1])) + " blocks, movement setting " + get(PhotoModeSession::movementIndex));
		at("tp @p " + at[0] + " ~ " + at[1] + " 0 0");
		ctx.waitTicks(5);
	}

	private static net.minecraft.client.player.LocalPlayer player() {
		return net.minecraft.client.Minecraft.getInstance().player;
	}

	/** The photo itself, by the given press; its picture. */
	private BufferedImage photo(String name, Runnable shoot) {
		int n = get(PhotoCapture::savedCount);
		shoot.run();
		for (int i = 0; i < 900 && get(PhotoCapture::savedCount) == n; i++) {
			ctx.waitTicks(1);
		}
		if (get(PhotoCapture::savedCount) == n) {
			bad(name + ": no photo was saved");
			return null;
		}
		File file = get(PhotoCapture::lastSavedFile);
		get(() -> {
			PhotoCapture.awaitWritten(file);
			return 0;
		});
		ctx.waitTicks(5);
		try {
			BufferedImage p = javax.imageio.ImageIO.read(file);
			java.nio.file.Files.createDirectories(new File("screenshots").toPath());
			if (file.length() < 9_000_000) {
				java.nio.file.Files.copy(file.toPath(), new File("screenshots/photo_" + name + ".png").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
			note("  " + name + ": " + p.getWidth() + "x" + p.getHeight() + ", " + p.getColorModel().getComponentSize(0) + " bit, brightness " + f(mean(p, ALL)[3])
					+ ", " + file.length() / 1024 + " KB, " + get(PhotoCapture::lastNote));
			return p;
		} catch (java.io.IOException e) {
			bad(name + " cannot be read: " + e);
			return null;
		}
	}

	private void photos() {
		up(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		File dir = new File(get(() -> net.minecraft.client.Minecraft.getInstance().gameDirectory), "tour_photos");
		dir.mkdirs();
		set(() -> {
			FilterSession.resetAll();
			PhotoCapture.setSaveDir(dir);
			Framing.setAspect("Native");
			FilterSession.setShootModeIndex(3);
			aperture(8);
			shutter(1 / 250.0);
			iso(200);
		});
		set(() -> PhotoControls.setCleanView(true));
		BufferedImage finder = picture("photo_finder");
		set(() -> PhotoControls.setCleanView(false));
		int[] one = null;
		for (int i = 0; i < 4; i++) {
			int size = i;
			set(() -> Framing.setSizeIndex(size));
			int[] want = get(PhotoCapture::realSize);
			BufferedImage p = photo("size_" + (i + 1) + "x", () -> {
				if (size % 2 == 0) {
					click(LEFT);
				} else {
					key(GLFW.GLFW_KEY_F8);
				}
			});
			if (p == null) {
				continue;
			}
			one = one == null ? want : one;
			good(p.getWidth() == want[0] && p.getHeight() == want[1] && want[0] >= one[0] * Math.min(i + 1, 8192 / one[0]), (i + 1) + "x: the photo has the size it should ("
					+ p.getWidth() + "x" + p.getHeight() + ")");
			good(Math.abs(mean(p, ALL)[3] - mean(finder, ALL)[3]) < 8, (i + 1) + "x: as bright as the viewfinder (" + f(mean(p, ALL)[3]) + " / " + f(mean(finder, ALL)[3]) + ")");
			if (i > 0) {
				good(detail(p, SUBJECT) > 0.5, (i + 1) + "x: the near block is a real picture");
			}
		}
		set(() -> Framing.setSizeIndex(0));
		if (get(Mc::has16Bit)) {
			for (int i = 0; i < 2; i++) {
				int t = i;
				set(() -> Photo16.set(t));
				BufferedImage p = photo("type_" + i, () -> click(LEFT));
				int bits = p == null ? 0 : p.getColorModel().getComponentSize(0);
				good(bits == (i == 1 ? 16 : 8), "file type " + Photo16.OPTIONS[i] + " gives " + bits + " bits");
			}
		}
		for (int i = 1; i < Framing.ASPECT_OPTIONS.length; i++) {
			int a = i;
			set(() -> Framing.setAspectIndex(a));
			ctx.waitTicks(3);
			BufferedImage p = photo("aspect_" + i, () -> click(LEFT));
			double r = get(Framing::ratio);
			good(p != null && Math.abs((double) p.getWidth() / p.getHeight() / r - 1) < 0.01, "a photo in " + Framing.ASPECT_OPTIONS[i] + " has that shape");
		}
		set(() -> {
			Framing.setAspect("Native");
			shutter(2);
			aperture(22);
			iso(100);
			FilterSession.setFilterNdIndex(1);
		});
		ctx.waitTicks(5);
		double seen = mean(picture("long_view"), ALL)[3];
		check("2 s is a long exposure", PhotoModeSession::willLongExpose);
		BufferedImage p = photo("long_2s", () -> click(LEFT));
		if (p != null) {
			double b = mean(p, ALL)[3];
			good(Math.abs(b - seen) < 15, "a 2 s exposure is as bright as the viewfinder (" + f(b) + " / " + f(seen) + ")");
		}
		set(() -> {
			FilterSession.resetFilterNd();
			shutter(1 / 250.0);
			aperture(8);
			iso(200);
			PhotoCapture.toggleDouble();
		});
		ctx.waitTicks(3);
		int n = get(PhotoCapture::savedCount);
		click(LEFT);
		for (int i = 0; i < 200 && get(PhotoCapture::wantsBigFrame); i++) {
			ctx.waitTicks(1);
		}
		ctx.waitTicks(10);
		good(get(PhotoCapture::savedCount) == n, "double exposure: the first shot is kept back");
		at("tp @p ~ ~ ~ 25 0");
		ctx.waitTicks(10);
		shot("double_ghost");
		BufferedImage two = photo("double", () -> click(LEFT));
		good(two != null && apart(two, finder) > 3, "double exposure: the second shot makes one picture of both");
		set(PhotoCapture::doubleOff);
		at("tp @p ~ ~ ~ 0 0");
		ctx.waitTicks(5);
		set(() -> {
			PhotoCapture.setSaveDir(null);
			FilterSession.resetAll();
		});
		for (File f : dir.listFiles()) {
			f.delete();
		}
		dir.delete();
	}

	private void lenses() {
		Item[] lenses = {PhotoMode.LENS_14MM, PhotoMode.LENS_24MM, PhotoMode.LENS_35MM, PhotoMode.LENS_50MM, PhotoMode.LENS_85MM, PhotoMode.LENS_135MM,
				PhotoMode.LENS_16_35MM, PhotoMode.LENS_24_70MM, PhotoMode.LENS_70_200MM, PhotoMode.LENS_100_400MM, PhotoMode.LENS_200_600MM};
		int[][] range = {{14, 14}, {24, 24}, {35, 35}, {50, 50}, {85, 85}, {135, 135}, {16, 35}, {24, 70}, {70, 200}, {100, 400}, {200, 600}};
		float[][] widest = {{1.8f, 1.8f}, {1.4f, 1.4f}, {1.4f, 1.4f}, {1.4f, 1.4f}, {1.4f, 1.4f}, {1.8f, 1.8f}, {2.8f, 2.8f}, {2.8f, 2.8f}, {2.8f, 2.8f}, {4.5f, 5.6f}, {5.6f, 6.3f}};
		double size = 0;
		for (int i = 0; i < lenses.length; i++) {
			ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
			PhotoMode.setLoadout(body, List.of(new ItemStack(lenses[i]), ItemStack.EMPTY, card()));
			up(body);
			float[] got = new float[4];
			for (int end = 0; end < 2; end++) {   // the wheel, to each end
				for (int k = 0; k < 60; k++) {
					ctx.getInput().scroll(end == 0 ? -1 : 1);
				}
				ctx.waitTicks(5);
				got[end * 2] = get(FilterSession::currentFocalMm);
				set(() -> {
					FilterSession.setShootModeIndex(1);
					FilterSession.setApertureIndex(0);
				});
				ctx.waitTicks(2);
				got[end * 2 + 1] = get(FilterSession::getAperture);
				if (end == 0) {
					shot("lens_" + range[i][0] + "_short");
				}
			}
			good(Math.abs(got[0] - range[i][0]) < 0.6 && Math.abs(got[2] - range[i][1]) < 0.6 && Math.abs(got[1] - widest[i][0]) < 0.11 && Math.abs(got[3] - widest[i][1]) < 0.11,
					"lens " + range[i][0] + "-" + range[i][1] + ": the wheel goes from " + got[0] + " mm f/" + got[1] + " to " + got[2] + " mm f/" + got[3]);
			double fov = get(() -> (double) FilterSession.renderFov());
			double want = Math.toDegrees(2 * Math.atan(36.0 / 2 / range[i][1] * get(() -> {
				var w = net.minecraft.client.Minecraft.getInstance().getWindow();
				return (double) w.getHeight() / w.getWidth();
			})));
			note("  field of view " + f(fov) + " degrees (36 mm wide sensor: " + f(want) + ")");
			click(RIGHT);
			check("lens " + range[i][0] + ": the camera goes down", () -> !PhotoModeSession.isActive());
		}
		Item[] filters = {PhotoMode.FILTER_ND8, PhotoMode.FILTER_POLARIZER, PhotoMode.FILTER_MIST};
		for (Item filter : filters) {
			ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
			PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), new ItemStack(filter), card()));
			up(body);
			float[] v = get(() -> new float[] {FilterSession.ndStops(), FilterSession.getPolarizer(), FilterSession.getMist()});
			boolean nd = filter == PhotoMode.FILTER_ND8, po = filter == PhotoMode.FILTER_POLARIZER;
			good(v[0] > 0 == nd && v[1] > 0 == po && v[2] > 0 == (!nd && !po), "the fitted filter works: ND " + v[0] + " stops, polarizer " + v[1] + ", mist " + v[2]
					+ " (" + get(PhotoModeSession::filterLabel) + ")");
			shot("fitted_" + (nd ? "nd" : po ? "polarizer" : "mist"));
			click(RIGHT);
		}
	}

	// ------------------------------------------------------------------ crafting

	private final Map<String, ItemStack> items = new HashMap<>();

	private ItemStack item(String id) {
		return items.computeIfAbsent(id, k -> {
			server.runCommand("clear @p");
			server.runCommand("give @p " + k + " 1");
			ctx.waitTicks(2);
			return server.computeOnServer(s -> player(s).getInventory().getItem(0).copy());
		});
	}

	/** Every recipe laid into the real crafting table or Camera Workbench, opened by a right-click on the block; the result taken out. */
	private void crafting() {
		String[] table = {"camera_body", "camera_workbench", "editing_station", "photo_album", "memory_card_basic", "memory_card_standard", "memory_card_large", "memory_card_pro"};
		String[] bench = {"drone", "tripod", "filter_mist", "filter_nd8", "filter_polarizer", "lens_14mm", "lens_24mm", "lens_35mm", "lens_50mm", "lens_85mm", "lens_135mm",
				"lens_16_35mm", "lens_24_70mm", "lens_70_200mm", "lens_100_400mm", "lens_200_600mm"};
		for (int b = 0; b < 2; b++) {
			for (String name : b == 0 ? table : bench) {
				craft(name, b == 0 ? 3 : 7, b == 0 ? "minecraft:crafting_table" : "realcamera:camera_workbench");
			}
		}
	}

	private void craft(String name, int width, String block) {
		com.google.gson.JsonObject json = null;
		for (String folder : new String[] {"recipe", "recipes"}) {
			var in = PhotoMode.class.getResourceAsStream("/data/realcamera/" + folder + "/" + name + ".json");
			if (in != null) {
				json = new com.google.gson.Gson().fromJson(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8), com.google.gson.JsonObject.class);
			}
		}
		if (json == null || !json.has("pattern")) {
			bad("recipe " + name + ": " + (json == null ? "not in the jar" : "has no pattern"));
			return;
		}
		Map<Character, ItemStack> key = new HashMap<>();
		for (var e : json.getAsJsonObject("key").entrySet()) {
			var v = e.getValue();
			while (v.isJsonArray()) {
				v = v.getAsJsonArray().get(0);
			}
			String id = v.isJsonPrimitive() ? v.getAsString() : v.getAsJsonObject().has("tag") ? "#" + v.getAsJsonObject().get("tag").getAsString()
					: v.getAsJsonObject().get("item").getAsString();
			key.put(e.getKey().charAt(0), item(id.equals("#minecraft:planks") ? "minecraft:oak_planks" : id));
			if (key.get(e.getKey().charAt(0)).isEmpty()) {
				bad("recipe " + name + ": no item for " + id);
			}
		}
		ItemStack want = item("realcamera:" + name);
		server.runCommand("clear @p");
		at("setblock ~ ~1 ~2 " + block);
		at("tp @p ~ ~ ~ 0 0");
		ctx.waitTicks(4);
		click(RIGHT);
		boolean open = server.computeOnServer(s -> player(s).containerMenu != player(s).inventoryMenu);
		if (!open) {
			bad("recipe " + name + ": a right-click does not open the " + block);
			return;
		}
		var rows = json.getAsJsonArray("pattern");
		server.runOnServer(s -> {
			var menu = player(s).containerMenu;
			for (int y = 0; y < rows.size(); y++) {
				String row = rows.get(y).getAsString();
				for (int x = 0; x < row.length(); x++) {
					if (row.charAt(x) != ' ') {
						menu.getSlot(1 + y * width + x).set(key.get(row.charAt(x)).copy());
					}
				}
			}
			menu.broadcastChanges();
		});
		ctx.waitTicks(4);
		shot("craft_" + name);
		String made = server.computeOnServer(s -> {
			var p = player(s);
			var menu = p.containerMenu;
			boolean right = menu.getSlot(0).getItem().getItem() == want.getItem();
			menu.quickMoveStack(p, 0);
			boolean got = false, left = false;
			for (int i = 0; i < 36; i++) {
				got |= p.getInventory().getItem(i).getItem() == want.getItem();
			}
			for (int i = 1; i <= rows.size() * width; i++) {
				left |= menu.getSlot(i).hasItem();
			}
			return right && got && !left ? "" : "result " + menu.getSlot(0).getItem() + " right " + right + ", taken " + got + ", things left in the grid " + left;
		});
		good(made.isEmpty(), "crafted by hand: " + name + (made.isEmpty() ? "" : " (" + made + ")"));
		set(() -> player().closeContainer());
		ctx.waitTicks(3);
		at("setblock ~ ~1 ~2 air");
	}
}
