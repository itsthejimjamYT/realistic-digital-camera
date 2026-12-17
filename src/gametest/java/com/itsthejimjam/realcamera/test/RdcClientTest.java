package com.itsthejimjam.realcamera.test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.Bracket;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.Framing;
import com.itsthejimjam.realcamera.client.Freeze;
import com.itsthejimjam.realcamera.client.JbsConfig;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.PhotoModeSession;
import com.itsthejimjam.realcamera.client.SettingsPanelScreen;
import com.itsthejimjam.realcamera.client.ShaderPackCompat;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Background check in a real client (hidden, silent: tools/bgtest.sh): the camera items used with the real mouse
 * buttons, photos through the real shutter. Pictures and report.txt land in {@code <run dir>/rdctest/}.
 */
public class RdcClientTest implements FabricClientGameTest {
	private static final Logger LOG = LoggerFactory.getLogger("realcamera-test");
	private static final int LEFT = GLFW.GLFW_MOUSE_BUTTON_LEFT, RIGHT = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
	private final List<String> report = new ArrayList<>();
	private Path outDir;
	private ClientGameTestContext ctx;
	private TestServerContext server;

	@Override
	public void runTest(ClientGameTestContext context) {
		ctx = context;
		outDir = context.<File, RuntimeException>computeOnClient(mc -> mc.gameDirectory).toPath().resolve("rdctest");
		try {
			Files.createDirectories(outDir);
			for (File f : outDir.toFile().listFiles()) {
				f.delete();
			}
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		run(() -> PhotoCapture.setSaveDir(outDir.toFile()));
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save = null;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			server = world.getServer();
			scene(server);
			note("scene built");
			world.getConnection().waitForChunksRender();
			context.waitTicks(40);
			note("world ready");
			creativeCamera();
			cameraBody();
			drone();
			printing();
		} catch (Throwable t) {
			note("FAILED: " + t);
			writeReport();
			throw t;
		}
		try (TestSingleplayerContext world = save.open()) {
			server = world.getServer();
			world.getConnection().waitForChunksRender();
			ctx.waitTicks(60);
			note("after leaving and coming back: " + prints());
			check("prints are still on the wall, with their pictures", () -> printsShown() == 3);
			shot("print_reloaded");
		} catch (Throwable t) {
			note("FAILED: " + t);
			throw t;
		} finally {
			writeReport();
		}
	}

	private void writeReport() {
		try {
			Files.write(outDir.resolve("report.txt"), report);
		} catch (Exception ignored) {
		}
	}

	private void creativeCamera() {
		hold(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		click(RIGHT);
		check("creative camera: right click raises it", () -> PhotoModeSession.isActive() && FilterSession.isActive());
		note("pack active: " + get(() -> ShaderPackCompat.shaderPackActive()));
		run(() -> {
			FilterSession.resetAll();
			Framing.setAspect("16:9");
			Framing.setSizeIndex(0);
			FilterSession.setShootModeIndex(1);   // A: the shutter follows the meter
			FilterSession.setApertureIndex(0);
			FilterSession.setFocalMm(50);
		});
		ctx.waitTicks(80);
		shot("finder");
		note("readout: " + get(() -> com.itsthejimjam.realcamera.client.SettingsOverlay.readoutLine()));
		photo("photo_f1.4");
		run(() -> FilterSession.setApertureIndex(24));
		ctx.waitTicks(80);
		photo("photo_f22");
		for (String tab : new String[] {"Camera", "Recipes", "Shot", "Time / Weather", "Editor", "Display", "Advanced Settings"}) {
			run(() -> SettingsPanelScreen.testOpenTab(tab));
			ctx.waitTicks(5);
			shot("tab_" + tab.replaceAll("[^A-Za-z]", ""));
			note(tab + ": " + get(() -> com.itsthejimjam.realcamera.client.SettingsOverlay.readoutLine()));
		}
		run(() -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(null));
		ctx.waitTicks(3);

		// what the editor writes (settings kept between starts, exported recipes) it must read back
		String[] editor = get(() -> {
			String plain = com.itsthejimjam.realcamera.client.Editor.write(true);
			com.itsthejimjam.realcamera.client.Editor.testSet(0, 0, 0.5f);
			String set = com.itsthejimjam.realcamera.client.Editor.write(true);
			String e1 = com.itsthejimjam.realcamera.client.Editor.read(plain, false);
			String back = com.itsthejimjam.realcamera.client.Editor.write(true);
			String e2 = com.itsthejimjam.realcamera.client.Editor.read(set, false);
			String again = com.itsthejimjam.realcamera.client.Editor.write(true);
			com.itsthejimjam.realcamera.client.Editor.read(plain, false);
			return new String[] {e1 + " / " + e2, String.valueOf(!plain.equals(set) && back.equals(plain) && again.equals(set))};
		});
		note((editor[1].equals("true") ? "ok    " : "WRONG ") + "editor settings read back: " + editor[0]);

		// the wheel zooms, with the old smooth steps
		float before = get(() -> FilterSession.currentFocalMm());
		ctx.getInput().scroll(1);
		ctx.waitTicks(2);
		note("wheel: " + before + " -> " + get(() -> FilterSession.currentFocalMm()) + " mm");

		// Photo Size 2x
		run(() -> Framing.setSizeIndex(1));
		photo("photo_2x");
		note("2x: " + get(() -> PhotoCapture.lastNote()));
		run(() -> Framing.setSizeIndex(0));

		// bracket: 3 frames, the world held
		run(() -> Bracket.setFramesIndex(2));
		long t0 = time();
		int n0 = get(() -> PhotoCapture.savedCount());
		click(LEFT);
		waitIdle("bracket");
		ctx.waitTicks(40);
		boolean merged = get(() -> ShaderPackCompat.shaderPackActive() && JbsConfig.get().autoMergeHdr);
		for (int i = 0; i < 300 && get(() -> PhotoCapture.savedCount()) < n0 + (merged ? 1 : 3); i++) {
			ctx.waitTicks(2);
		}
		note("bracket: " + (get(() -> PhotoCapture.savedCount()) - n0) + " files, merged " + merged + ", world moved " + (time() - t0)
				+ " ticks around it");
		run(() -> Bracket.resetFrames());

		// long exposure: 2 s = 40 ticks, with the wheel-in-motion world stepped
		run(() -> {
			FilterSession.setShootModeIndex(3);
			FilterSession.setIsoModeIndex(1);
			for (int i = 0; i < FilterSession.SHUTTER_OPTIONS.length; i++) {
				FilterSession.setShutterIndex(i);
				if (Math.abs(FilterSession.getShutterSeconds() - 2.0) < 0.2) {
					break;
				}
			}
		});
		note("long: shutter " + get(() -> FilterSession.getShutterSeconds()) + " will expose " + get(() -> PhotoModeSession.willLongExpose()));
		long[] span = new long[2];
		int n1 = get(() -> PhotoCapture.savedCount());
		span[0] = time();
		click(LEFT);
		waitIdle("long exposure");
		span[1] = time();
		waitSaved(n1);
		copyLast("photo_long");
		note("long: world moved " + (span[1] - span[0]) + " ticks for a 40 tick shutter (and the few around it); " + get(() -> PhotoCapture.lastNote()));
		check("long: world runs again after", () -> !frozenOnServer());

		// Freeze Time stays on over a photo
		run(() -> {
			FilterSession.resetAll();
			Framing.setAspect("16:9");
			Freeze.setWorldFrozen(true);
		});
		ctx.waitTicks(5);
		photo("photo_frozen");
		check("freeze: still on after a photo", () -> Freeze.worldFrozen() && frozenOnServer());
		run(() -> Freeze.setWorldFrozen(false));
		ctx.waitTicks(3);

		// RAW with a pack
		if (get(() -> ShaderPackCompat.shaderPackActive())) {
			run(() -> JbsConfig.setRawFileIndex(1));
			photo("photo_with_raw");
			ctx.waitTicks(60);
			run(() -> JbsConfig.setRawFileIndex(0));
		}

		// double exposure
		run(() -> PhotoCapture.toggleDouble());
		click(LEFT);
		waitIdle("double 1");
		ctx.waitTicks(10);
		shot("double_ghost");
		photo("photo_double");

		// leave with the right button
		ctx.waitTicks(5);
		click(RIGHT);
		check("right click puts the camera down", () -> !PhotoModeSession.isActive() && !FilterSession.isActive());
		check("world runs after leaving", () -> !frozenOnServer());
		shot("after_exit");
	}

	private void cameraBody() {
		hold(new ItemStack(PhotoMode.CAMERA_BODY));
		click(RIGHT);
		check("body without a lens: up, and says so", () -> PhotoModeSession.isActive() && PhotoModeSession.noLensAttached());
		shot("no_lens");
		click(LEFT);
		check("body without a lens: no photo", () -> !PhotoCapture.wantsBigFrame());
		click(RIGHT);
		check("body put down", () -> !PhotoModeSession.isActive());

		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		body.set(PhotoMode.LOADOUT, ItemContainerContents.fromItems(
				List.of(new ItemStack(PhotoMode.LENS_100_400MM), new ItemStack(PhotoMode.FILTER_ND8))));
		hold(body);
		click(RIGHT);
		check("body with 100-400 + ND", () -> PhotoModeSession.isActive() && !PhotoModeSession.noLensAttached());
		note("lens stops: " + get(() -> Arrays.toString(FilterSession.focalOptions())));
		run(() -> {
			FilterSession.setFocalMm(10);
			FilterSession.setApertureIndex(0);
		});
		note("short end: " + get(() -> FilterSession.currentFocalMm() + " mm f/" + FilterSession.getAperture()) + " (expect 100, f/4.5)");
		run(() -> FilterSession.setFocalMm(9999));
		note("long end: " + get(() -> FilterSession.currentFocalMm() + " mm f/" + FilterSession.getAperture()) + " (expect 400, f/5.6)");
		run(() -> FilterSession.setFilterNdIndex(0));
		note("ND from the filter: " + get(() -> FilterSession.ndStops()) + " stops, locked " + get(() -> FilterSession.filtersLocked()));
		run(() -> FilterSession.setFocalMm(100));
		ctx.waitTicks(40);
		note("readout: " + get(() -> com.itsthejimjam.realcamera.client.SettingsOverlay.readoutLine()));
		shot("body_finder");
		run(() -> SettingsPanelScreen.testOpenTab("Camera"));
		ctx.waitTicks(5);
		shot("body_menu");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_X);
		ctx.waitTicks(5);
		check("body: the freeze key does nothing", () -> !Freeze.worldFrozen());
		run(() -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(null));
		ctx.waitTicks(3);
		photo("photo_body_manual");   // daylight settings behind a 6 stop ND: close to black
		run(() -> FilterSession.setShootModeIndex(1));
		ctx.waitTicks(100);
		note("ND metered: " + get(() -> com.itsthejimjam.realcamera.client.SettingsOverlay.readoutLine()));
		shot("body_metered");
		photo("photo_body");
		click(RIGHT);
		check("body put down again", () -> !PhotoModeSession.isActive());
	}

	private void drone() {
		hold(new ItemStack(PhotoMode.DRONE));
		click(RIGHT);
		check("drone flies", () -> PhotoModeSession.isDrone());
		ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE, 20);
		ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_S, 20);
		ctx.waitTicks(5);
		shot("drone");
		photo("photo_drone");
		click(RIGHT);
		check("drone lands", () -> !PhotoModeSession.isActive());
	}

	private void printing() {
		try {   // an upright photo, cut from the drone's
			var wide = javax.imageio.ImageIO.read(outDir.resolve("photo_drone.png").toFile());
			int h = wide.getHeight();
			javax.imageio.ImageIO.write(wide.getSubimage((wide.getWidth() - h * 2 / 3) / 2, 0, h * 2 / 3, h), "png",
					outDir.resolve("upright.png").toFile());
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		server.runCommand("gamemode survival @p");
		server.runCommand("setblock 0 201 37 realcamera:editing_station");
		server.runCommand("tp @p 0.5 200 35.5 0 -5");
		server.runCommand("clear @p");
		hold(ItemStack.EMPTY);
		ctx.waitTicks(10);
		shot("station_block");
		click(RIGHT);
		ctx.waitTicks(10);
		check("station opens", () -> station() != null);
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		note("photos listed: " + get(() -> station().testReady()));
		ctx.waitTicks(60);
		shot("station_empty");
		check("no paper: no print", () -> !station().testPrint(3));
		menu(m -> {
			m.getSlot(0).set(new ItemStack(net.minecraft.world.item.Items.PAPER, 20));
			m.getSlot(1).set(new ItemStack(net.minecraft.world.item.Items.DYE.pick(net.minecraft.world.item.DyeColor.BLACK), 8));
		});
		for (int size : new int[] {3, 2, 4}) {
			run(() -> station().testPick(size == 2 ? "upright" : size == 3 ? "photo_f22" : "photo_drone"));
			for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
				ctx.waitTicks(2);
			}
			check("print size " + size, () -> station().testPrint(size));
			ctx.waitTicks(60);
			if (size == 2) {
				shot("station_print");
			}
			menu(m -> {
				note("  came out: " + m.getSlot(2).getItem().get(PhotoMode.PRINT) + ", left: " + m.paper() + " paper, " + m.dye() + " dye");
				m.quickMoveStack(m.slots.getLast().container instanceof net.minecraft.world.entity.player.Inventory inv ? inv.player : null, 2);
			});
			ctx.waitTicks(5);
		}
		run(() -> net.minecraft.client.Minecraft.getInstance().player.closeContainer());
		ctx.waitTicks(5);
		List<ItemStack> made = new ArrayList<>();
		server.runOnServer(s -> {
			var inv = s.getPlayerList().getPlayers().getFirst().getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				note("  in the pockets: " + st);
				if (st.is(PhotoMode.PRINT_ITEM)) {
					made.add(st.copy());
				}
			}
			inv.clearContent();
		});
		note("prints in the pockets: " + made.size());
		server.runCommand("setblock 0 201 37 air");
		server.runCommand("kill @e[type=item]");

		// hang them: the wall is at z 40, its front faces the player
		String[] spots = {"0.5 200 37.5 0 0", "5.5 200 37.5 0 0", "-5.5 200 37.5 0 0"};
		for (int i = 0; i < made.size(); i++) {
			server.runCommand("tp @p " + spots[i]);
			hold(made.get(i));
			click(RIGHT);
			ctx.waitTicks(10);
		}
		ctx.waitTicks(60);
		note("hung: " + prints());
		check("three prints on the wall with their pictures", () -> printsShown() == 3);
		server.runCommand("tp @p 0.5 200 31.5 0 -8");
		ctx.waitTicks(20);
		shot("print_wall");
		server.runCommand("tp @p 0.5 200 37.0 0 0");
		ctx.waitTicks(20);
		shot("print_close");

		// a punch takes it down and gives it back, whole
		hold(ItemStack.EMPTY);
		click(LEFT);
		ctx.waitTicks(40);
		note("after a punch: " + prints());
		check("one is off the wall", () -> printsShown() == 2);
		ItemStack[] back = {ItemStack.EMPTY};
		server.runOnServer(s -> {
			var inv = s.getPlayerList().getPlayers().getFirst().getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				if (inv.getItem(i).is(PhotoMode.PRINT_ITEM)) {
					back[0] = inv.getItem(i).copy();
				}
			}
			if (back[0].isEmpty()) {
				for (var item : s.overworld().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(
						net.minecraft.world.entity.item.ItemEntity.class), e -> e.getItem().is(PhotoMode.PRINT_ITEM))) {
					back[0] = item.getItem().copy();
				}
			}
			inv.clearContent();
		});
		note((!back[0].isEmpty() && ItemStack.isSameItemSameComponents(back[0], made.getFirst()) ? "ok    " : "WRONG ") + "the same print came back");
		server.runCommand("kill @e[type=item]");

		// too little wall
		server.runCommand("tp @p 12.5 200 37.5 0 0");
		hold(made.getFirst());
		click(RIGHT);
		ctx.waitTicks(10);
		check("no room at the wall's end: refused", () -> printsShown() == 2);
		server.runCommand("tp @p 0.5 200 37.5 0 0");
		ctx.waitTicks(5);
		click(RIGHT);
		ctx.waitTicks(40);

		// the picture in the tooltip
		hold(made.getFirst());
		run(() -> {
			var mc = net.minecraft.client.Minecraft.getInstance();
			mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
		});
		ctx.waitTicks(5);
		int[] cursor = get(() -> {
			var w = net.minecraft.client.Minecraft.getInstance().getWindow();
			int g = (int) w.getGuiScale();
			return new int[] {((w.getGuiScaledWidth() - 176) / 2 + 16) * g, ((w.getGuiScaledHeight() - 166) / 2 + 150) * g};
		});
		ctx.getInput().setCursorPos(cursor[0], cursor[1]);
		ctx.waitTicks(10);
		shot("print_tooltip");
		run(() -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(null));
		server.runCommand("tp @p 0.5 200 31.5 0 -8");
		ctx.waitTicks(10);
	}

	private static com.itsthejimjam.realcamera.client.menu.EditingStationScreen station() {
		return net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof com.itsthejimjam.realcamera.client.menu.EditingStationScreen s ? s : null;
	}

	private void menu(java.util.function.Consumer<com.itsthejimjam.realcamera.menu.EditingStationMenu> what) {
		server.runOnServer(s -> {
			if (s.getPlayerList().getPlayers().getFirst().containerMenu
					instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m) {
				what.accept(m);
				m.broadcastChanges();
			}
		});
		ctx.waitTicks(5);
	}

	private static List<com.itsthejimjam.realcamera.print.PrintEntity> hung() {
		List<com.itsthejimjam.realcamera.print.PrintEntity> out = new ArrayList<>();
		for (var e : net.minecraft.client.Minecraft.getInstance().level.entitiesForRendering()) {
			if (e instanceof com.itsthejimjam.realcamera.print.PrintEntity p) {
				out.add(p);
			}
		}
		return out;
	}

	private static int printsShown() {
		return (int) hung().stream().filter(p -> p.print() != null
				&& com.itsthejimjam.realcamera.client.print.PrintPhotos.texture(p.print().photo()) != null).count();
	}

	private String prints() {
		return get(() -> {
			StringBuilder b = new StringBuilder();
			hung().forEach(p -> b.append(p.print() == null ? "empty" : p.print().blocksWide() + "x" + p.print().blocksHigh())
					.append(" at ").append(p.getBoundingBox()).append("; "));
			return b.toString();
		});
	}

	// ------------------------------------------------------------------ helpers

	private static void scene(TestServerContext server) {
		for (String c : new String[] {"time set noon", "weather clear", "gamemode creative @p",
				"fill -12 199 -6 12 199 44 minecraft:white_concrete", "fill -12 200 40 12 212 40 minecraft:bricks",
				"fill 0 200 4 0 201 4 minecraft:oak_log", "setblock -3 200 10 minecraft:gold_block",
				"fill 4 200 14 4 203 14 minecraft:red_wool", "fill -6 200 22 -6 204 22 minecraft:blue_wool",
				"setblock 2 200 26 minecraft:bookshelf", "tp @p 0.5 200 0.5 0 2"}) {
			server.runCommand(c);
		}
	}

	private void hold(ItemStack stack) {
		// through the test's own server context: blocking on the server from the client thread hangs, the two tick in step
		server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
		ctx.waitTicks(10);
	}

	private void click(int button) {
		ctx.getInput().pressMouse(button);
		ctx.waitTicks(5);
	}

	private static boolean frozenOnServer() {
		return net.minecraft.client.Minecraft.getInstance().getSingleplayerServer().tickRateManager().isFrozen();
	}

	private long time() {
		return get(() -> net.minecraft.client.Minecraft.getInstance().getSingleplayerServer().overworld().getGameTime());
	}

	private void run(Runnable r) {
		ctx.runOnClient(mc -> r.run());
	}

	private <T> T get(Supplier<T> s) {
		return ctx.<T, RuntimeException>computeOnClient(mc -> s.get());
	}

	private void check(String what, Supplier<Boolean> ok) {
		note((get(ok) ? "ok    " : "WRONG ") + what);
	}

	private void note(String line) {
		LOG.info("[rdctest] {}", line);
		report.add(line);
	}

	private void shot(String name) {
		copy(ctx.takeScreenshot(name), name + ".png");
	}

	private void waitIdle(String what) {
		for (int i = 0; i < 1200; i++) {
			if (!get(() -> PhotoCapture.wantsBigFrame())) {
				return;
			}
			ctx.waitTick();
		}
		throw new AssertionError(what + ": the capture never ended");
	}

	private void waitSaved(int before) {
		for (int i = 0; i < 300 && get(() -> PhotoCapture.savedCount()) <= before; i++) {
			ctx.waitTicks(2);
		}
	}

	/** One photo with the real left mouse button. */
	private void photo(String name) {
		int before = get(() -> PhotoCapture.savedCount());
		click(LEFT);
		waitIdle(name);
		waitSaved(before);
		if (get(() -> PhotoCapture.savedCount()) <= before) {
			throw new AssertionError(name + ": no photo saved");
		}
		copyLast(name);
	}

	private void copyLast(String name) {
		File f = get(() -> PhotoCapture.lastSavedFile());
		copy(f.toPath(), name + ".png");
		note(name + ": " + f.getName());
	}

	private void copy(Path from, String to) {
		try {
			Files.copy(from, outDir.resolve(to), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			note("copy failed: " + e);
		}
	}
}
