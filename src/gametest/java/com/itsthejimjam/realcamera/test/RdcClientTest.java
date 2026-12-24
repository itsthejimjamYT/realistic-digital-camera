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
			cards();
			printing();
			editing();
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
		// Save To on the Shot tab: the folder list inside the game, and the camera stays up behind it
		note((get(() -> PhotoCapture.defaultDir().getName()).equals("screenshots") ? "ok    " : "WRONG ") + "photos go to the screenshots folder unless told otherwise");
		run(() -> SettingsPanelScreen.testOpenTab("Shot"));
		ctx.waitTicks(3);
		com.itsthejimjam.realcamera.client.menu.SystemFolder.use = false;   // no window on the screen
		run(() -> SettingsPanelScreen.testPickSaveDir());
		ctx.waitTicks(5);
		check("Save To opens the folder list", () -> folders() != null && folders().testHere().equals(outDir.toFile().getAbsolutePath()));
		shot("folder_shot_tab");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		check("escape: back in the camera's menu", () -> net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof SettingsPanelScreen
				&& PhotoModeSession.isActive() && FilterSession.isActive());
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

		// no photo longer than the cap, whatever the size asked for
		note((get(() -> PhotoCapture.MAX_EDGE) == 8192 ? "ok    " : "WRONG ") + "the longest side of a photo is 8192");
		int[] capped = get(() -> {
			PhotoCapture.MAX_EDGE = 1200;
			int[] r = PhotoCapture.realSizeFor(1);
			int[] out = {r[0], r[1], Framing.maxSizeIndex()};
			PhotoCapture.MAX_EDGE = 8192;
			return out;
		});
		note((Math.max(capped[0], capped[1]) <= 1200 && capped[2] == 1 ? "ok    " : "WRONG ") + "a cap of 1200: 2x gives "
				+ capped[0] + "x" + capped[1] + ", sizes offered " + (capped[2] + 1));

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
		for (int i = 0; i < 20 && get(() -> frozenOnServer()); i++) {   // the server thread lets go a moment later
			ctx.waitTicks(1);
		}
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
				List.of(new ItemStack(PhotoMode.LENS_100_400MM), new ItemStack(PhotoMode.FILTER_ND8), new ItemStack(PhotoMode.CARD_BASIC))));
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
		ItemStack loaded = new ItemStack(PhotoMode.DRONE);
		PhotoMode.setLoadout(loaded, List.of(ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(PhotoMode.CARD_BASIC)));
		hold(loaded);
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

	private static ItemStack card(net.minecraft.world.item.Item kind, String... names) {
		ItemStack card = new ItemStack(kind);
		card.set(PhotoMode.CARD_PHOTOS, List.of(names));
		return card;
	}

	private static ItemStack body(ItemStack card) {
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card));
		return body;
	}

	private static String[] names(int n) {
		return java.util.stream.IntStream.range(0, n).mapToObj(i -> "old_" + i + ".png").toArray(String[]::new);
	}

	private List<String> onServer(java.util.function.Function<net.minecraft.server.level.ServerPlayer, ItemStack> where) {
		List<String> out = new ArrayList<>();
		server.runOnServer(s -> out.addAll(com.itsthejimjam.realcamera.card.MemoryCard.photos(
				where.apply(s.getPlayerList().getPlayers().getFirst()))));
		return out;
	}

	private void took(String what, List<String> card, int expected) {
		String last = get(() -> PhotoCapture.lastSavedFile().getName());
		note((card.size() == expected && card.getLast().equals(last) ? "ok    " : "WRONG ") + what + ": " + card.size()
				+ " on the card, last " + (card.isEmpty() ? "none" : card.getLast()));
	}

	private void refused(String what) {
		int before = get(() -> PhotoCapture.savedCount());
		click(LEFT);
		ctx.waitTicks(20);
		note((get(() -> !PhotoCapture.wantsBigFrame() && PhotoCapture.savedCount() == before) ? "ok    " : "WRONG ") + what + ": "
				+ get(() -> String.valueOf(com.itsthejimjam.realcamera.client.Toast.current())));
	}

	private void cards() {
		server.runCommand("gamemode survival @p");
		server.runCommand("clear @p");
		hold(body(ItemStack.EMPTY));
		click(RIGHT);
		refused("no card, no photo");
		server.runCommand("gamemode creative @p");
		ctx.waitTicks(5);
		refused("creative mode without a card");
		server.runCommand("gamemode survival @p");
		ctx.waitTicks(5);
		shot("card_none");
		click(RIGHT);

		hold(body(new ItemStack(PhotoMode.CARD_BASIC)));
		click(RIGHT);
		run(() -> FilterSession.setShootModeIndex(1));
		ctx.waitTicks(40);
		photo("photo_card");
		ctx.waitTicks(10);
		took("body with a card", onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem())), 1);
		check("the photo is on the card, not in the photo folder", () -> {
			File f = PhotoCapture.lastSavedFile();
			return f.getParentFile().equals(com.itsthejimjam.realcamera.client.print.CardFiles.dir()) && f.isFile()
					&& !Files.exists(outDir.resolve(f.getName()));
		});
		check("the finder counts it", () -> PhotoModeSession.isActive() && PhotoModeSession.cardLabel().equals("CARD 1/12"));
		shot("card_finder");
		click(RIGHT);
		check("camera down", () -> !PhotoModeSession.isActive());

		hold(body(card(PhotoMode.CARD_BASIC, names(11))));
		click(RIGHT);
		run(() -> Bracket.setFramesIndex(2));
		boolean merged = get(() -> ShaderPackCompat.shaderPackActive() && JbsConfig.get().autoMergeHdr);
		if (!merged) {
			refused("three frames do not fit in one place");
		}
		run(() -> Bracket.resetFrames());
		photo("photo_card_last");
		ctx.waitTicks(10);
		took("the last place", onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem())), 12);
		refused("full card");
		click(RIGHT);

		// the camera's own menu
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> new com.itsthejimjam.realcamera.menu.CameraBodyMenu(
					id, inv, pl.getMainHandItem()), net.minecraft.network.chat.Component.literal("Camera Body")));
		});
		ctx.waitTicks(10);
		shot("card_camera_menu");
		check("the camera's menu is up", () -> net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof com.itsthejimjam.realcamera.client.menu.CameraBodyScreen);
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			p.containerMenu.quickMoveStack(p, 2);
			p.closeContainer();
		});
		ctx.waitTicks(5);
		// cards are made at the ordinary crafting table (James 2026-12-19), each from the one before, photos kept
		String[] madeBox = new String[1];
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			java.util.function.BiFunction<String, ItemStack, String> craft = (rows, k) -> {
				List<ItemStack> grid = new java.util.ArrayList<>();
				for (char c : rows.toCharArray()) {
					grid.add(switch (c) {
						case 'C' -> new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT);
						case 'R' -> new ItemStack(net.minecraft.world.item.Items.REDSTONE);
						case 'P' -> new ItemStack(net.minecraft.world.item.Items.PAPER);
						case 'I' -> new ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
						case 'G' -> new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
						case 'D' -> new ItemStack(net.minecraft.world.item.Items.DIAMOND);
						case 'K' -> k.copy();
						default -> ItemStack.EMPTY;
					});
				}
				var in = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, grid);
				var level = (net.minecraft.server.level.ServerLevel) p.level();
				return level.recipeAccess().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, in, level)
						.map(h -> {
							ItemStack out = h.value().assemble(in);
							return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(out.getItem()).getPath()
									+ com.itsthejimjam.realcamera.card.MemoryCard.photos(out);
						}).orElse("nothing");
			};
			madeBox[0] = craft.apply("CRCCPCCCC", ItemStack.EMPTY) + " " + craft.apply("IIIIKIIII", card(PhotoMode.CARD_BASIC, "a.png"))
					+ " " + craft.apply("GGGGKGGGG", card(PhotoMode.CARD_STANDARD, "a.png", "b.png"))
					+ " " + craft.apply(" D DKD D ", card(PhotoMode.CARD_LARGE, "a.png"))
					+ " " + craft.apply("IIIIKIIII", card(PhotoMode.CARD_LARGE, "a.png"));
		});
		String made = madeBox[0];
		note((made.equals("memory_card_basic[] memory_card_standard[a.png] memory_card_large[a.png, b.png] memory_card_pro[a.png] nothing")
				? "ok    " : "WRONG ") + "cards at the crafting table: " + made);

		// the workbench's screen (ContainerLevelAccess.NULL: no block behind it, so it stays open)
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> new com.itsthejimjam.realcamera.menu.WorkbenchMenu(
					id, inv), net.minecraft.network.chat.Component.translatable("container.realcamera.camera_workbench")));
		});
		ctx.waitTicks(10);
		shot("workbench_menu");
		run(() -> net.minecraft.client.Minecraft.getInstance().player.closeContainer());
		ctx.waitTicks(5);
		List<String> loose = onServer(p -> com.itsthejimjam.realcamera.card.CardPayloads.looseCard(p.getInventory()));
		List<String> left = onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem()));
		note((loose.size() == 12 && left.isEmpty() ? "ok    " : "WRONG ") + "card taken out of the camera with its photos: " + loose.size());
		server.runOnServer(s -> {
			ItemStack b = s.getPlayerList().getPlayers().getFirst().getMainHandItem();
			note((!PhotoMode.loadoutLens(b).isEmpty() ? "ok    " : "WRONG ") + "the lens stayed on");
		});

		// on the tripod
		server.runCommand("clear @p");
		server.runCommand("tp @p 0.5 200 0.5 0 10");
		hold(ItemStack.EMPTY);
		server.runOnServer(s -> {
			var level = s.overworld();
			var pos = new net.minecraft.core.BlockPos(0, 200, 2);
			var st = PhotoMode.TRIPOD.defaultBlockState();
			level.setBlock(pos, st, 2);
			level.setBlock(pos.above(), st.setValue(com.itsthejimjam.realcamera.block.TripodBlock.HALF,
					net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
		});
		ctx.waitTicks(5);
		hold(body(ItemStack.EMPTY));
		click(RIGHT);       // mounts it
		ctx.waitTicks(5);
		hold(new ItemStack(PhotoMode.CARD_STANDARD));
		click(RIGHT);       // slots the card in
		ctx.waitTicks(5);
		click(RIGHT);       // an empty hand now: shoot from it
		ctx.waitTicks(40);
		check("tripod: camera up with the card", () -> PhotoModeSession.shootingFromTripod() && PhotoModeSession.cardLabel().equals("CARD 0/36"));
		photo("photo_tripod");
		ctx.waitTicks(10);
		took("tripod", onServer(p -> p.level().getBlockEntity(new net.minecraft.core.BlockPos(0, 200, 2))
				instanceof com.itsthejimjam.realcamera.block.TripodBlockEntity be ? PhotoMode.loadoutCard(be.getCamera()) : ItemStack.EMPTY), 1);
		click(RIGHT);
		check("tripod left", () -> !PhotoModeSession.isActive());
		server.runCommand("fill 0 200 2 0 201 2 air");
		server.runCommand("kill @e[type=item]");

		// the drone needs a card in it: one in the pockets does not count; the inventory key opens its card slot in flight
		hold(new ItemStack(PhotoMode.DRONE));
		click(RIGHT);
		refused("drone without a card");
		server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().setItem(20, card(PhotoMode.CARD_LARGE, names(3))));
		ctx.waitTicks(10);
		refused("drone with a card only in the pockets");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
		ctx.waitTicks(10);
		shot("drone_card_slot");
		check("in flight the inventory key opens the drone's card slot", () -> net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof com.itsthejimjam.realcamera.client.menu.CameraBodyScreen s && s.getMenu().drone() && PhotoModeSession.isDrone());
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			p.containerMenu.quickMoveStack(p, 3 + 20 - 9);   // the card in pocket slot 20 (the menu lists the pockets before the hotbar)
			p.containerMenu.broadcastChanges();
		});
		ctx.waitTicks(5);
		run(() -> net.minecraft.client.Minecraft.getInstance().player.closeContainer());
		ctx.waitTicks(10);
		check("card put in: counted, the drone out of the hand again", () -> PhotoModeSession.cardLabel().equals("CARD 3/100")
				&& net.minecraft.client.Minecraft.getInstance().player.getMainHandItem().isEmpty());
		photo("photo_drone_card");
		ctx.waitTicks(10);
		took("drone", onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem())), 4);
		click(RIGHT);
		ctx.waitTicks(10);

		// View Photos looks at that card, deletes from it and formats it
		ItemStack drone = new ItemStack(PhotoMode.DRONE);
		PhotoMode.setLoadout(drone, List.of(ItemStack.EMPTY, ItemStack.EMPTY, card(PhotoMode.CARD_BASIC, "old_0.png")));
		hold(drone);
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> new com.itsthejimjam.realcamera.menu.CameraBodyMenu(
					id, inv, pl.getMainHandItem()), net.minecraft.network.chat.Component.translatable("container.realcamera.drone")));
		});
		ctx.waitTicks(10);
		shot("card_drone_menu");
		server.runOnServer(s -> {
			var p = s.getPlayerList().getPlayers().getFirst();
			note((p.containerMenu instanceof com.itsthejimjam.realcamera.menu.CameraBodyMenu m && m.drone() && !m.getSlot(0).isActive()
					&& !m.getSlot(1).isActive() && m.getSlot(2).isActive() && !m.getSlot(0).mayPlace(new ItemStack(PhotoMode.LENS_35MM))
					? "ok    " : "WRONG ") + "the drone's menu has the card slot alone");
			p.closeContainer();
		});
		ctx.waitTicks(5);
		click(RIGHT);
		ctx.waitTicks(20);
		check("drone: its own card is the one in use", () -> PhotoModeSession.isDrone() && PhotoModeSession.cardLabel().equals("CARD 1/12"));
		photo("photo_drone_own");
		ctx.waitTicks(20);
		took("drone's own card", onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem())), 2);
		check("the drone is out of the hand while it flies, its count is up", () -> net.minecraft.client.Minecraft.getInstance().player
				.getMainHandItem().isEmpty() && PhotoModeSession.cardLabel().equals("CARD 2/12"));
		File taken = get(() -> PhotoCapture.lastSavedFile());
		run(() -> SettingsPanelScreen.testOpenTab("Shot"));
		ctx.waitTicks(3);
		run(() -> SettingsPanelScreen.viewPhotos());
		for (int i = 0; i < 200 && get(() -> view() == null ? -1 : view().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(20);
		check("view photos: the card's photos, newest picked", () -> view().testReady() == 2 && view().testPicked().equals(taken.getName()));
		shot("view_photos");
		run(() -> view().testPress(0));
		ctx.waitTicks(20);
		List<String> after = onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem()));
		note((after.equals(List.of("old_0.png")) && !taken.exists() ? "ok    " : "WRONG ") + "view photos: delete takes it off the card and deletes its file: " + after);
		check("view photos: one left", () -> view().testReady() == 1);
		run(() -> view().testPress(1));
		ctx.waitTicks(20);
		after = onServer(p -> PhotoMode.loadoutCard(p.getMainHandItem()));
		note((after.isEmpty() ? "ok    " : "WRONG ") + "view photos: format empties the card: " + after);
		shot("view_formatted");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		check("view photos: escape goes back to the camera's menu", () -> net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof SettingsPanelScreen && PhotoModeSession.isDrone() && PhotoModeSession.cardLabel().equals("CARD 0/12"));
		run(() -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(null));
		ctx.waitTicks(3);
		click(RIGHT);
		check("drone lands with its card", () -> !PhotoModeSession.isActive()
				&& PhotoMode.isDrone(net.minecraft.client.Minecraft.getInstance().player.getMainHandItem()));

		// (a bigger card keeps the photos: checked with the crafting table recipes)
		server.runCommand("clear @p");
		server.runCommand("gamemode creative @p");
		server.runCommand("tp @p 0.5 200 0.5 0 2");
	}

	private static com.itsthejimjam.realcamera.client.menu.PhotoEditScreen editScreen() {
		return net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof com.itsthejimjam.realcamera.client.menu.PhotoEditScreen s ? s : null;
	}

	private void openEdit() {
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		run(() -> station().testEdit());
		for (int i = 0; i < 200 && !get(() -> editScreen() != null && editScreen().testReady()); i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(5);
	}

	private void ctrl(int key) {
		ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_CONTROL);
		ctx.getInput().pressKey(key);
		ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_CONTROL);
		ctx.waitTicks(2);
	}

	private static com.itsthejimjam.realcamera.client.menu.FolderPickScreen folders() {
		return net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof com.itsthejimjam.realcamera.client.menu.FolderPickScreen s ? s : null;
	}

	private void saveEdit() {
		run(() -> editScreen().testSave());
		for (int i = 0; i < 300 && get(() -> station() == null); i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(5);
	}

	/** Mean and largest difference of two pictures, and their mean brightness: {mean, max, a, b}; -1 = other sizes. */
	private double[] compare(String a, String b) {
		try {
			var x = javax.imageio.ImageIO.read(outDir.resolve(a).toFile());
			var y = javax.imageio.ImageIO.read(outDir.resolve(b).toFile());
			if (x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) {
				return new double[] {-1, -1, 0, 0};
			}
			double sum = 0, max = 0, la = 0, lb = 0;
			for (int j = 0; j < x.getHeight(); j++) {
				for (int i = 0; i < x.getWidth(); i++) {
					int p = x.getRGB(i, j), q = y.getRGB(i, j);
					for (int k = 0; k < 24; k += 8) {
						int u = p >> k & 255, v = q >> k & 255;
						sum += Math.abs(u - v);
						max = Math.max(max, Math.abs(u - v));
						la += u;
						lb += v;
					}
				}
			}
			double n = x.getWidth() * (double) x.getHeight() * 3;
			return new double[] {sum / n, max, la / n, lb / n};
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private void editing() {
		String live = get(() -> com.itsthejimjam.realcamera.client.Editor.write(true));
		byte[] original;
		try {
			original = Files.readAllBytes(outDir.resolve("photo_f22.png"));
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		server.runCommand("gamemode survival @p");
		server.runCommand("setblock 0 201 37 realcamera:editing_station");
		server.runCommand("tp @p 0.5 200 35.5 0 -5");
		server.runCommand("clear @p");
		hold(ItemStack.EMPTY);
		click(RIGHT);
		ctx.waitTicks(10);
		menu(m -> m.getSlot(3).set(card(PhotoMode.CARD_STANDARD, "upright.png", "photo_f22.png")));

		// a mask that changes nothing: the picture must come out as it went in, the right way up
		openEdit();
		check("edit screen opens", () -> editScreen() != null && editScreen().testReady());
		run(() -> com.itsthejimjam.realcamera.client.Editor.addMask(0));
		saveEdit();
		double[] same = compare("photo_f22.png", "photo_f22_edit.png");
		note((same[0] >= 0 && same[0] < 0.6 ? "ok    " : "WRONG ") + "an edit that changes nothing: " + Arrays.toString(same));

		// a real one, the exposure slider dragged with the mouse
		openEdit();
		check("the earlier mask is there again", () -> com.itsthejimjam.realcamera.client.Editor.maskCount() == 1);
		run(() -> com.itsthejimjam.realcamera.client.Editor.testPick(0));
		ctx.waitTicks(3);
		double[] row = get(() -> editScreen().testRow("Basic/Exposure (EV)"));
		double g = get(() -> (double) net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
		note("exposure row at " + Arrays.toString(row));
		if (row != null) {
			ctx.getInput().setCursorPos(row[0] * g, row[1] * g);
			ctx.waitTicks(2);
			ctx.getInput().holdMouse(LEFT);
			ctx.waitTicks(2);
			ctx.getInput().setCursorPos(row[0] * g + 20, row[1] * g);
			ctx.waitTicks(2);
			ctx.getInput().releaseMouse(LEFT);
			ctx.waitTicks(2);
		}
		note("after the drag: exposure " + get(() -> com.itsthejimjam.realcamera.client.Editor.full(2)));
		check("the slider moves with the mouse", () -> com.itsthejimjam.realcamera.client.Editor.full(2) != 0);
		run(() -> {
			com.itsthejimjam.realcamera.client.Editor.testSet(0, 2, -40);
			com.itsthejimjam.realcamera.client.Editor.testSet(0, 10, -100);
			com.itsthejimjam.realcamera.client.Editor.testSet(1, 2, 60);
			com.itsthejimjam.realcamera.client.Editor.testPick(1);
		});
		ctx.waitTicks(5);
		shot("edit_screen");
		saveEdit();
		note("edited: " + Arrays.toString(compare("photo_f22.png", "photo_f22_edit.png")));
		check("darker, and without colour", () -> compare("photo_f22.png", "photo_f22_edit.png")[0] > 8);
		ctx.waitTicks(40);
		shot("station_edited");
		try {
			note((Arrays.equals(original, Files.readAllBytes(outDir.resolve("photo_f22.png"))) ? "ok    " : "WRONG ") + "the photo itself is untouched");
		} catch (Exception e) {
			throw new RuntimeException(e);
		}

		// undo and redo
		openEdit();
		String start = get(() -> com.itsthejimjam.realcamera.client.Editor.write(false));
		run(() -> com.itsthejimjam.realcamera.client.Editor.testSet(0, 2, 30));
		ctx.waitTicks(15);
		run(() -> com.itsthejimjam.realcamera.client.Editor.testSet(0, 3, 25));
		ctx.waitTicks(15);
		String two = get(() -> com.itsthejimjam.realcamera.client.Editor.write(false));
		run(() -> com.itsthejimjam.realcamera.client.Editor.resetAll());
		ctrl(GLFW.GLFW_KEY_Z);
		check("ctrl+Z brings back what Reset All took", () -> com.itsthejimjam.realcamera.client.Editor.write(false).equals(two));
		ctrl(GLFW.GLFW_KEY_Z);
		check("ctrl+Z again: the last slider", () -> com.itsthejimjam.realcamera.client.Editor.full(3) != 25
				&& com.itsthejimjam.realcamera.client.Editor.full(2) == 30);
		ctrl(GLFW.GLFW_KEY_Z);
		check("and the one before", () -> com.itsthejimjam.realcamera.client.Editor.write(false).equals(start));
		ctrl(GLFW.GLFW_KEY_Z);
		check("nothing left to undo", () -> com.itsthejimjam.realcamera.client.Editor.write(false).equals(start));
		ctrl(GLFW.GLFW_KEY_Y);
		ctrl(GLFW.GLFW_KEY_Y);
		check("ctrl+Y redoes both", () -> com.itsthejimjam.realcamera.client.Editor.write(false).equals(two));
		ctrl(GLFW.GLFW_KEY_Z);
		ctrl(GLFW.GLFW_KEY_Z);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		check("undone to the start: escape does not ask", () -> station() != null);

		// save to PC, delete: a photo that lives on the card
		File[] own = {null, null};
		run(() -> {
			own[0] = new File(com.itsthejimjam.realcamera.client.print.CardFiles.dir(), "own_photo.png");
			own[1] = outDir.resolve("own_photo.png").toFile();
		});
		try {
			Files.createDirectories(own[0].getParentFile().toPath());
			Files.write(own[0].toPath(), original);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		menu(m -> m.getSlot(3).set(card(PhotoMode.CARD_STANDARD, "upright.png", "photo_f22.png", "own_photo.png")));
		run(() -> station().testPick("own_photo"));
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		check("not on the PC before it is saved", () -> !own[1].exists());
		// another folder to save to, picked at the station
		File sub = outDir.resolve("picked here").toFile();
		sub.mkdirs();
		run(() -> station().testPickFolder());
		ctx.waitTicks(5);
		check("the station opens the folder list", () -> folders() != null);
		check("a folder in the list opens", () -> folders().testClick("picked here") && folders().testHere().equals(sub.getAbsolutePath()));
		check("and .. goes back up", () -> folders().testClick("..") && folders().testHere().equals(outDir.toFile().getAbsolutePath()));
		run(() -> folders().testClick("picked here"));
		ctx.waitTicks(3);
		shot("folder_station");
		run(() -> folders().testUse());
		ctx.waitTicks(10);
		check("back at the station with that folder set", () -> station() != null && PhotoCapture.saveDir().equals(sub));
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		run(() -> station().testPick("own_photo"));
		run(() -> station().testSave());
		ctx.waitTicks(20);
		note((new File(sub, "own_photo.png").isFile() ? "ok    " : "WRONG ") + "save to PC goes to the picked folder");
		run(() -> PhotoCapture.setSaveDir(outDir.toFile()));
		ctx.waitTicks(3);
		run(() -> station().testSave());
		ctx.waitTicks(20);
		shot("station_saved");
		note((own[1].isFile() && own[1].length() == original.length ? "ok    " : "WRONG ") + "save to PC");
		run(() -> station().testSave());
		ctx.waitTicks(20);
		note((!outDir.resolve("own_photo_2.png").toFile().exists() ? "ok    " : "WRONG ") + "saving twice makes one file");
		run(() -> station().testRemove());
		ctx.waitTicks(20);
		note((!own[0].exists() && own[1].isFile() ? "ok    " : "WRONG ") + "deleted from the card, the copy on the PC stays");
		run(() -> station().testPick("photo_f22"));

		// escape: asks once, then leaves without saving
		openEdit();
		check("the settings are there again", () -> com.itsthejimjam.realcamera.client.Editor.full(2) == -40);
		run(() -> com.itsthejimjam.realcamera.client.Editor.testSet(0, 2, 100));
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		check("escape with changes asks first", () -> editScreen() != null);
		shot("edit_unsaved");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		check("then goes back to the station", () -> station() != null);
		check("the creative camera's editor is as it was", () -> com.itsthejimjam.realcamera.client.Editor.write(true).equals(live));

		// the print shows the edit
		menu(m -> {
			m.getSlot(0).set(new ItemStack(net.minecraft.world.item.Items.PAPER, 20));
			m.getSlot(1).set(new ItemStack(net.minecraft.world.item.Items.DYE.pick(net.minecraft.world.item.DyeColor.BLACK), 8));
		});
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		check("print the edited photo", () -> station().testPrint(3));
		ctx.waitTicks(60);
		menu(m -> {
			var print = m.getSlot(2).getItem().get(PhotoMode.PRINT);
			try {
				byte[] jpeg = com.itsthejimjam.realcamera.print.PhotoStore.load(
						net.minecraft.client.Minecraft.getInstance().getSingleplayerServer(), print.photo());
				Files.write(outDir.resolve("printed_edit.jpg"), jpeg);
				var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(jpeg));
				int rgb = img.getRGB(4, 4);
				note("  printed corner colour " + Integer.toHexString(rgb) + " (grey = the edit)");
			} catch (Exception e) {
				note("WRONG printed file: " + e);
			}
		});

		// Reset All and Save: back to the photo as taken
		openEdit();
		run(() -> com.itsthejimjam.realcamera.client.Editor.resetAll());
		saveEdit();
		note((!Files.exists(outDir.resolve("photo_f22_edit.png")) ? "ok    " : "WRONG ") + "reset and saved: the edit is gone");
		run(() -> net.minecraft.client.Minecraft.getInstance().player.closeContainer());
		ctx.waitTicks(5);
		List<String> given = onServer(p -> com.itsthejimjam.realcamera.card.CardPayloads.looseCard(p.getInventory()));
		note((given.size() == 2 ? "ok    " : "WRONG ") + "closing the station gives the card back: " + given.size() + " photos");
		server.runCommand("clear @p");
		server.runCommand("setblock 0 201 37 air");
		server.runCommand("tp @p 0.5 200 31.5 0 -8");
		ctx.waitTicks(10);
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
		check("survival without a card: nothing listed", () -> station().testReady() == -1);
		menu(m -> m.getSlot(3).set(card(PhotoMode.CARD_BASIC, "photo_f1.4.png", "gone.png", "photo_drone.png", "upright.png", "photo_f22.png")));
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(60);
		shot("station_card");
		check("the card's photos are listed", () -> station().testReady() == 5);
		File small = get(() -> new File(com.itsthejimjam.realcamera.client.print.CardFiles.dir(), "thumbs/photo_f22.png.jpg"));
		note((small.isFile() ? "ok    " : "WRONG ") + "a small copy is kept for the list: " + small.length() + " bytes");
		long smallMade = small.lastModified();
		run(() -> net.minecraft.client.Minecraft.getInstance().player.closeContainer());
		ctx.waitTicks(10);
		click(RIGHT);
		ctx.waitTicks(10);
		menu(m -> m.getSlot(3).set(card(PhotoMode.CARD_BASIC, "photo_f1.4.png", "gone.png", "photo_drone.png", "upright.png", "photo_f22.png")));
		for (int i = 0; i < 200 && get(() -> station() == null ? -1 : station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(40);
		shot("station_reopened");
		check("opened again: listed from the small copies", () -> station().testReady() == 5 && small.lastModified() == smallMade);
		run(() -> {
			station().testPick("gone");
			station().testRemove();
		});
		ctx.waitTicks(10);
		run(() -> station().testPick("photo_f22"));
		ctx.waitTicks(5);
		check("a missing photo can be taken off the card", () -> station().testReady() == 4);
		check("no paper: no print", () -> !station().testPrint(3));
		check("a block or a dye goes in the frame slot, nothing else", () -> com.itsthejimjam.realcamera.print.Print.isFrame(
				new ItemStack(net.minecraft.world.item.Items.STONE)) && com.itsthejimjam.realcamera.print.Print.isFrame(
				new ItemStack(net.minecraft.world.item.Items.DYE.pick(net.minecraft.world.item.DyeColor.RED)))
				&& !com.itsthejimjam.realcamera.print.Print.isFrame(new ItemStack(net.minecraft.world.item.Items.PAPER))
				&& !com.itsthejimjam.realcamera.print.Print.isFrame(new ItemStack(net.minecraft.world.item.Items.STICK)));
		menu(m -> m.getSlot(0).set(new ItemStack(net.minecraft.world.item.Items.PAPER, 20)));
		for (int size : new int[] {3, 2, 4}) {
			// a frame of oak planks, one of stone, a border in red dye
			ItemStack frame = new ItemStack(size == 3 ? net.minecraft.world.item.Items.OAK_PLANKS : size == 2 ? net.minecraft.world.item.Items.STONE
					: net.minecraft.world.item.Items.DYE.pick(net.minecraft.world.item.DyeColor.RED), 8);
			String frameId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(frame.getItem()).toString();
			menu(m -> m.getSlot(1).set(frame.copy()));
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
				var out = m.getSlot(2).getItem().get(PhotoMode.PRINT);
				note((out != null && out.frame().equals(frameId) ? "ok    " : "WRONG ") + "the print's frame is what was in the slot: " + frameId);
				note("  came out: " + out + ", left: " + m.paper() + " paper, " + m.frame() + " for the frame");
				m.getSlot(1).set(ItemStack.EMPTY);
				m.quickMoveStack(m.slots.getLast().container instanceof net.minecraft.world.entity.player.Inventory inv ? inv.player : null, 2);
			});
			ctx.waitTicks(5);
		}
		// format: every photo off the card, and the files it has in the world deleted
		File mine = get(() -> new File(com.itsthejimjam.realcamera.client.print.CardFiles.dir(), "format_me.png"));
		try {
			Files.write(mine.toPath(), Files.readAllBytes(outDir.resolve("photo_f22.png")));
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		menu(m -> m.getSlot(3).set(card(PhotoMode.CARD_BASIC, "upright.png", "format_me.png")));
		for (int i = 0; i < 200 && get(() -> station().testReady()) < 0; i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(20);
		shot("station_look");
		run(() -> station().testFormat());
		ctx.waitTicks(20);
		menu(m -> note((com.itsthejimjam.realcamera.card.MemoryCard.photos(m.card()).isEmpty() ? "ok    " : "WRONG ")
				+ "format: nothing left on the card"));
		note((!mine.exists() && outDir.resolve("upright.png").toFile().isFile() ? "ok    " : "WRONG ")
				+ "format: the card's own file is deleted, the photo folder is left alone");
		shot("station_formatted");
		menu(m -> m.getSlot(3).set(ItemStack.EMPTY));
		shot("station_no_card");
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
			ctx.waitTicks(40);
			check("the preview shows where it goes", () -> Boolean.TRUE.equals(com.itsthejimjam.realcamera.client.print.PrintPreview.testShown()));
			if (i < 2) {
				shot("print_preview" + i);
			}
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
		ctx.waitTicks(20);
		check("the preview says there is no room", () -> Boolean.FALSE.equals(com.itsthejimjam.realcamera.client.print.PrintPreview.testShown()));
		shot("print_preview_no_room");
		click(RIGHT);
		ctx.waitTicks(10);
		check("no room at the wall's end: refused", () -> printsShown() == 2);
		server.runCommand("tp @p 0.5 200 37.5 0 0");
		ctx.waitTicks(5);
		click(RIGHT);
		ctx.waitTicks(40);

		// the picture in the tooltip
		hold(made.getFirst());
		server.runOnServer(s -> {
			var inv = s.getPlayerList().getPlayers().getFirst().getInventory();
			for (int i = 1; i < made.size(); i++) {
				inv.setItem(i, made.get(i).copyWithCount(i + 1));
			}
		});
		ctx.waitTicks(40);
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

	private static com.itsthejimjam.realcamera.client.menu.CardViewScreen view() {
		return net.minecraft.client.Minecraft.getInstance().gui.screen()
				instanceof com.itsthejimjam.realcamera.client.menu.CardViewScreen s ? s : null;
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
