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
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			scene(server);
			note("scene built");
			world.getConnection().waitForChunksRender();
			context.waitTicks(40);
			note("world ready");
			creativeCamera();
			cameraBody();
			drone();
		} catch (Throwable t) {
			note("FAILED: " + t);
			throw t;
		} finally {
			try {
				Files.write(outDir.resolve("report.txt"), report);
			} catch (Exception ignored) {
			}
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
