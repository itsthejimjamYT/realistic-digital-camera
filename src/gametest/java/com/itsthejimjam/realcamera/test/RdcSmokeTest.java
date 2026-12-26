package com.itsthejimjam.realcamera.test;

import java.util.List;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.itsthejimjam.realcamera.Comp;
import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.Worlds;
import com.itsthejimjam.realcamera.client.FreeCameraEntity;
import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.McWorld;
import com.itsthejimjam.realcamera.client.PhotoModeSession;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The quick test that runs on every version (bash tools/bgtest.sh with PM_MC=<ver>-fabric): every mixin applied, the
 * editing station with a card in it, View Photos, the drone turned by one mouse movement (it must then stop), and the
 * station held in the hand (picture). Since James's second hand test: Tab opens the camera's menu, the station's Edit opens
 * the edit screen, and a print hung on a wall shows its photo, also after leaving the world and coming back (1.19.2: black). Each step logs "[rdctest] ok / WRONG ...". The full test of 26.2 is RdcClientTest.
 */
public class RdcSmokeTest implements FabricClientGameTest {
	private static final Logger LOG = LoggerFactory.getLogger("realcamera-test");
	static final int RIGHT = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
	ClientGameTestContext ctx;
	TestServerContext server;
	int wrong;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (System.getenv("RDC_MP") != null) {
			try {   // by name: it is only there with our own test harness
				((FabricClientGameTest) Class.forName("com.itsthejimjam.realcamera.test.RdcMpTest").getDeclaredConstructor().newInstance()).runTest(context);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
			return;
		}
		ctx = context;
		note("java " + System.getProperty("java.version") + " (" + System.getProperty("java.home") + ")");
		if (System.getenv("RDC_FILES") != null) {   // only the file window, from the title screen
			fileWindow();
			note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
			return;
		}
		try {
			context.runOnClient(mc -> org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit());
			note("ok    every mixin target loaded and patched (audit)");
		} catch (Throwable t) {
			note("WRONG mixin audit: " + t);
		}
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			server = world.getServer();
			//? if >=26.2 {
			world.getConnection().waitForChunksRender();
			//?} else
			/*world.getClientLevel().waitForChunksRender();*/
			context.waitTicks(20);
			note("world ready");
			if (System.getenv("RDC_TRIPROBE") != null) {
				if (System.getenv("RDC_TRIPROBE").equals("drop")) {
					stands();
					dropProbe();
				} else {
					standProbe();
				}
				return;
			}
			if (System.getenv("RDC_LEAVE") != null) {
				leaving = Integer.parseInt(System.getenv("RDC_LEAVE"));
				fly();
				ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.Freeze.setWorldFrozen(true));
				ctx.waitTicks(5);
				note("leaving 0: drone, time held");
			}
			if (leaving == 0) {
			beside(false);
			ItemStack print = station();
			if (System.getenv("RDC_FRAMES") != null) {   // only the standing prints and the album
				standing(print);
				album(print);
				note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
				return;
			}
			viewPhotos();
			drone();
			hold(new ItemStack(PhotoMode.EDITING_STATION));
			shot("station_in_hand");
			loaderParts(print);
			trouble();
			light("after the loader parts");
			hang(print);
			light("print hung");
			beside(true);
			server.runCommand("execute as @p at @p run tp @p ~40 ~ ~");
			ctx.waitTicks(20);
			stands();
			server.runCommand("execute as @p at @p run tp @p ~-40 ~ ~");
			ctx.waitTicks(20);
			bugs();
			light("after bugs()");
			standing(print);
			album(print);
			light("after the album");
			fly();   // and leave the world with the drone in the air and time held
			ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.Freeze.setWorldFrozen(true));
			ctx.waitTicks(5);
			}
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			throw t;
		}
		for (int i = 1; i <= leaving; i++) {   // RDC_LEAVE=n: only leaving and coming back, every other time without the camera
			try (TestSingleplayerContext world = save.open()) {
				server = world.getServer();
				ctx.waitTicks(20);
				if (i % 2 == 0) {
					fly();
					ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.Freeze.setWorldFrozen(true));
				} else {
					hold(ItemStack.EMPTY);
				}
				ctx.waitTicks(5);
				note("leaving " + i + (i % 2 == 0 ? ": drone, time held" : ": no camera"));
				light("leaving " + i);
			}
		}
		if (leaving > 0) {
			note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
			return;
		}
		try (TestSingleplayerContext world = save.open()) {   // leave the world and come back: the print keeps its photo
			server = world.getServer();
			//? if >=26.2 {
			world.getConnection().waitForChunksRender();
			//?} else
			/*world.getClientLevel().waitForChunksRender();*/
			context.waitTicks(80);
			check("after leaving in flight: the drone is in the hand, the view is the player's", () -> !PhotoModeSession.isActive()
					&& PhotoMode.isDrone(net.minecraft.client.Minecraft.getInstance().player.getMainHandItem())
					&& net.minecraft.client.Minecraft.getInstance().getCameraEntity() == net.minecraft.client.Minecraft.getInstance().player);
			check("after leaving with time held: the next world runs", () -> !serverFrozen());
			check("after rejoining: the print is on the wall with its picture, the other one stands as it did", () -> printsShown() == 2
					&& standingPrint() != null && standingPrint().stand().turn() == 9);
			light("rejoined");
			checkPrintColour("print_rejoined");
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			throw t;
		}
		note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
	}

	private int leaving;

	private void fly() {
		ItemStack drone = new ItemStack(PhotoMode.DRONE);
		PhotoMode.setLoadout(drone, List.of(ItemStack.EMPTY, ItemStack.EMPTY, card()));
		hold(drone);
		click(RIGHT);
		check("drone in the air", () -> PhotoModeSession.isDrone());
	}

	/** What a creeper can do: the stand broken while shooting from it, the player dead with the camera up or the drone out. */
	private void trouble() {
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 10");
		server.runCommand("execute as @p at @p run setworldspawn ~ ~ ~");
		BlockPos stand = server.computeOnServer(s -> player(s).blockPosition().offset(0, 0, 2));
		server.runOnServer(s -> {
			var st = PhotoMode.TRIPOD.defaultBlockState();
			s.overworld().setBlock(stand, st, 2);
			s.overworld().setBlock(stand.above(), st.setValue(com.itsthejimjam.realcamera.block.TripodBlock.HALF,
					net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
		});
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card()));
		hold(body);
		click(RIGHT);
		ctx.waitTicks(5);
		hold(ItemStack.EMPTY);
		click(RIGHT);
		ctx.waitTicks(20);
		check("shooting from the tripod", () -> PhotoModeSession.shootingFromTripod() && PhotoModeSession.cardLabel().equals("CARD 0/36"));
		takePhoto();
		check("its photo is on the card in the stand", () -> PhotoModeSession.cardLabel().equals("CARD 1/36"));
		server.runOnServer(s -> s.overworld().destroyBlock(stand, true));
		ctx.waitTicks(20);
		check("the stand is broken: the camera is let go", RdcSmokeTest::ownView);
		if (ctx.computeOnClient(mc -> PhotoModeSession.isActive())) {
			click(RIGHT);
		}
		int cameras = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(stand).inflate(6), e -> PhotoMode.isCameraBody(e.getItem())
						&& com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(e.getItem())).size() == 1).size()
				+ pockets(player(s)));   // (a tripod picked up first takes the hand)
		if (cameras != 1) {   // what is there instead
			server.runOnServer(s -> {
				for (var e : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(stand).inflate(30))) {
					note("  lies there: " + e.getItem() + " at " + e.position() + ", photos "
							+ com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(e.getItem())).size());
				}
				for (int i = 0; i < 36; i++) {
					ItemStack in = player(s).getInventory().getItem(i);
					if (!in.isEmpty()) {
						note("  in slot " + i + ": " + in + ", photos " + com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(in)).size());
					}
				}
				note("  stand " + s.overworld().getBlockState(stand) + ", player " + player(s).position());
			});
		}
		check("the broken stand drops its camera with lens and card (" + cameras + ")", () -> cameras == 1);
		server.runCommand("kill @e[type=item]");
		hold(body);
		click(RIGHT);
		check("camera up before dying", () -> PhotoModeSession.isActive());
		die("camera up");
		fly();
		die("drone out");
		server.runCommand("kill @e[type=item]");
	}

	private void die(String how) {
		var at = server.computeOnServer(s -> player(s).position());
		server.runCommand("kill @p");
		ctx.waitTicks(30);
		shot("dead_" + how.replace(' ', '_'));
		ctx.runOnClient(mc -> {
			mc.player.respawn();
			McWorld.setScreen(null);
		});
		ctx.waitTicks(10);
		server.runCommand("tp @p " + at.x + " " + at.y + " " + at.z + " 0 10");   // a respawn can be high up: that fall killed the player
		ctx.waitTicks(50);
		check("died with the " + how + ": alive again, camera away, own view", () -> net.minecraft.client.Minecraft.getInstance().player.getHealth() > 0f && ownView());
		if (ctx.computeOnClient(mc -> PhotoModeSession.isActive())) {
			click(RIGHT);
			check("... at least a right-click ends it", RdcSmokeTest::ownView);
		}
		server.runCommand("clear @p");
		ctx.waitTicks(5);
	}

	private static boolean ownView() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		return !PhotoModeSession.isActive() && mc.getCameraEntity() == mc.player && mc.player.input instanceof net.minecraft.client.player.KeyboardInput;
	}

	/** The shader pack of a "bgtest.sh iris" run is on, and Photomode beside us (when it is in the mods folder) opens and closes. */
	private void beside(boolean raised) {
		if (System.getenv("RDC_IRIS") != null) {
			for (int i = 0; i < 100 && !ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.ShaderPackCompat.shaderPackActive()); i++) {
				ctx.waitTicks(2);
			}
			check("the shader pack is on", () -> com.itsthejimjam.realcamera.client.ShaderPackCompat.shaderPackActive());
		}
		if (System.getenv("RDC_PHOTOMODE") == null) {
			return;
		}
		String when = raised ? " with our camera raised" : "";
		if (raised) {
			ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
			PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card()));
			hold(body);
			click(RIGHT);
			check("camera raised before Photomode opens", () -> PhotoModeSession.isActive());
		}
		ctx.getInput().pressKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_P));
		ctx.waitTicks(20);
		check("Photomode opens beside us" + when, RdcSmokeTest::photomodeOn);
		shot("photomode_open" + (raised ? "_raised" : ""));
		ctx.getInput().pressKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_P));
		ctx.waitTicks(20);
		check("Photomode closes again" + when, () -> !photomodeOn());
		if (raised) {
			if (ctx.computeOnClient(mc -> PhotoModeSession.isActive())) {
				click(RIGHT);
			}
			check("our camera can be put down after Photomode", () -> !PhotoModeSession.isActive()
					&& net.minecraft.client.Minecraft.getInstance().getCameraEntity() == net.minecraft.client.Minecraft.getInstance().player);
		}
	}

	private static boolean photomodeOn() {
		try {
			return (Boolean) Class.forName("com.itsthejimjam.photomode.FilterSession").getMethod("isActive").invoke(null);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}

	/** A recipe that does not load is only a line in the log: 1.20.4 had none of the cards that way. */
	private void recipes() {
		int[] n = new int[2];
		server.runOnServer(s -> {
			for (var r : s.getRecipeManager().getRecipes()) {
				//? if >=1.20.2 {
				Object recipe = r.value();
				//?} else
				/*Object recipe = r;*/
				n[0] += recipe instanceof com.itsthejimjam.realcamera.recipe.CardRecipe ? 1 : 0;
				n[1] += recipe instanceof com.itsthejimjam.realcamera.recipe.WorkbenchRecipe ? 1 : 0;
			}
		});
		check("recipes loaded: " + n[0] + " memory cards, " + n[1] + " at the workbench", () -> n[0] == 4 && n[1] == WORKBENCH_RECIPES);
	}

	private ItemStack station() {
		recipes();
		server.runCommand("execute as @p at @p run setblock ~2 ~ ~ realcamera:editing_station");
		ctx.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			BlockPos pos = p.blockPosition().offset(2, 0, 0);
			p.openMenu(new net.minecraft.world.SimpleMenuProvider(   // as EditingStationBlock opens it
					(id, inv, pl) -> new com.itsthejimjam.realcamera.menu.EditingStationMenu(id, inv,
							net.minecraft.world.inventory.ContainerLevelAccess.create(Worlds.of(p), pos)),
					Component.translatable("container.realcamera.editing_station")));
		});
		ctx.waitTicks(10);
		check("editing station opens", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.EditingStationScreen);
		// a card with photos (files that are not there: the list must still be read and shown)
		server.runOnServer(s -> {
			if (player(s).containerMenu instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m) {
				m.getSlot(3).set(card("a.png", "b.png", "c.png"));
				m.broadcastChanges();
			}
		});
		ctx.waitTicks(30);
		check("station with a card in it: still open, no crash", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.EditingStationScreen);
		shot("station_card");
		// a real photo: Edit, then a print of it
		ctx.runOnClient(mc -> {
			var img = new java.awt.image.BufferedImage(256, 256, java.awt.image.BufferedImage.TYPE_INT_RGB);
			for (int y = 0; y < 256; y++) {
				for (int x = 0; x < 256; x++) {
					img.setRGB(x, y, PHOTO);
				}
			}
			try {
				com.itsthejimjam.realcamera.client.print.CardFiles.dir().mkdirs();
				javax.imageio.ImageIO.write(img, "png", new java.io.File(com.itsthejimjam.realcamera.client.print.CardFiles.dir(), "print_me.png"));
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
		});
		server.runOnServer(s -> {
			if (player(s).containerMenu instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m) {
				m.getSlot(3).set(card("print_me.png"));
				m.getSlot(0).set(new ItemStack(net.minecraft.world.item.Items.PAPER, 8));
				m.getSlot(1).set(new ItemStack(net.minecraft.world.item.Items.STONE, 8));
				m.broadcastChanges();
			}
		});
		waitStation();
		ctx.runOnClient(mc -> stationScreen().testEdit());
		for (int i = 0; i < 100 && !ctx.computeOnClient(mc -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.PhotoEditScreen e
				&& e.testReady()); i++) {
			ctx.waitTicks(2);
		}
		check("Edit opens the photo in the edit screen", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.PhotoEditScreen e
				&& e.testReady());
		checkCurvePicture(ctx.takeScreenshot("edit_screen"));
		ctx.runOnClient(mc -> {
			if (Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.PhotoEditScreen e) {
				e.testSave();
			}
		});
		for (int i = 0; i < 150 && ctx.computeOnClient(mc -> stationScreen() == null); i++) {
			ctx.waitTicks(2);
		}
		check("back at the station after the edit screen", () -> stationScreen() != null);
		waitStation();
		check("print size S", () -> stationScreen().testPrint(1));
		ctx.waitTicks(40);
		ItemStack[] out = {ItemStack.EMPTY};
		server.runOnServer(s -> {
			if (player(s).containerMenu instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m) {
				out[0] = m.getSlot(2).getItem().copy();
				m.getSlot(2).set(ItemStack.EMPTY);
				m.getSlot(3).set(ItemStack.EMPTY);
			}
		});
		check("a print came out", () -> out[0].is(PhotoMode.PRINT_ITEM));
		cameraInStation(PhotoMode.CAMERA_BODY, "camera");
		cameraInStation(PhotoMode.DRONE, "drone");
		server.runOnServer(s -> player(s).closeContainer());
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(5);
		return out[0];
	}

	/** The station takes a camera or drone with a card in it: shift-clicked in, its photos listed, one deleted, all of them, back out. */
	private void cameraInStation(net.minecraft.world.item.Item item, String what) {
		String[] got = {"", "", "", ""};
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			if (p.containerMenu instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m) {
				var bag = m.getSlot(4);   // the first of the player's own slots
				bag.set(new ItemStack(item));
				m.quickMoveStack(p, 4);
				got[0] = "without a card refused " + (m.getSlot(3).getItem().isEmpty() && !m.getSlot(3).mayPlace(new ItemStack(item)));
				ItemStack holder = new ItemStack(item);
				PhotoMode.setLoadout(holder, List.of(item == PhotoMode.CAMERA_BODY ? new ItemStack(PhotoMode.LENS_35MM) : ItemStack.EMPTY,
						ItemStack.EMPTY, card("a.png", "b.png", "print_me.png")));
				bag.set(holder);
				m.quickMoveStack(p, 4);
				got[1] = "taken " + m.getSlot(3).getItem().is(item);
				m.broadcastChanges();
			}
		});
		waitStation();
		check(what + " in the station: " + got[0] + ", " + got[1], () -> (got[0] + got[1]).equals("without a card refused truetaken true"));
		check(what + " in the station: its 3 photos are listed", () -> stationScreen() != null && stationScreen().testReady() == 3);
		shot("station_" + what);
		ctx.runOnClient(mc -> {
			stationScreen().testPick("b.png");
			stationScreen().testRemove();
		});
		ctx.waitTicks(20);
		check(what + " in the station: 2 left after Delete", () -> stationScreen() != null && stationScreen().testReady() == 2);
		server.runOnServer(s -> got[2] = left(s));
		ctx.runOnClient(mc -> stationScreen().testFormat());
		ctx.waitTicks(20);
		server.runOnServer(s -> {
			got[3] = left(s);
			if (player(s).containerMenu instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m) {
				m.getSlot(3).set(ItemStack.EMPTY);
			}
		});
		String lens = item == PhotoMode.CAMERA_BODY ? " lens true" : " lens false";
		check(what + " in the station: card in it after Delete " + got[2] + ", after Format " + got[3],
				() -> got[2].equals("[a.png, print_me.png]" + lens) && got[3].equals("[]" + lens));
	}

	private String left(net.minecraft.server.MinecraftServer s) {
		if (!(player(s).containerMenu instanceof com.itsthejimjam.realcamera.menu.EditingStationMenu m)) {
			return "no station";
		}
		ItemStack in = m.getSlot(3).getItem();
		return com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(in)) + " lens " + !PhotoMode.loadoutLens(in).isEmpty();
	}

	private static final int WORKBENCH_RECIPES = 16;
	private static final int PHOTO = 0xE03CC8;   // the test photo's colour: pink, far from black and from grass and sky

	static com.itsthejimjam.realcamera.client.menu.EditingStationScreen stationScreen() {
		return Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.EditingStationScreen s ? s : null;
	}

	void waitStation() {
		for (int i = 0; i < 150 && ctx.computeOnClient(mc -> stationScreen() == null || stationScreen().testReady() < 0); i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(10);
	}

	/** Hang the print on a wall in front of the player. */
	private void hang(ItemStack print) {
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		server.runCommand("execute as @p at @p run fill ~-2 ~ ~3 ~2 ~3 ~3 minecraft:stone");
		hold(print);
		ctx.waitTicks(10);
		click(RIGHT);
		ctx.waitTicks(80);
		check("print hung on the wall with its picture", () -> printsShown() == 1);
		check("a block frame uses the whole block texture, not one pixel of it", () -> {
			float[] f = com.itsthejimjam.realcamera.client.print.PrintFrame.testSpan("minecraft:spruce_planks");
			note("  spruce planks frame: u " + f[0] + ".." + f[1] + " of " + f[2] + ".." + f[3] + ", v " + f[4] + ".." + f[5] + " of " + f[6] + ".." + f[7]);
			return f[3] > f[2] && Math.abs(f[0] - f[2]) < 1e-5f && Math.abs(f[1] - f[3]) < 1e-5f
					&& Math.abs(f[4] - f[6]) < 1e-5f && Math.abs(f[5] - f[7]) < 1e-5f;
		});
		checkPrintColour("print_hung");
	}

	static com.itsthejimjam.realcamera.print.PrintEntity standingPrint() {
		for (var e : net.minecraft.client.Minecraft.getInstance().level.entitiesForRendering()) {
			if (e instanceof com.itsthejimjam.realcamera.print.PrintEntity p && p.print() != null && p.stand() != null) {
				return p;
			}
		}
		return null;
	}

	private int turn() {
		return ctx.computeOnClient(mc -> standingPrint() == null || standingPrint().stand() == null ? -1 : standingPrint().stand().turn());
	}

	/** A print on top of a block: stood there, turned, made bigger, a camera raised in front of it, the block gone. */
	private void standing(ItemStack wall) {
		ItemStack print = sized(wall, 0);
		server.runCommand("clear @p");
		server.runCommand("execute as @p at @p run tp @p ~6 ~ ~ 0 17");
		server.runCommand("execute as @p at @p run setblock ~ ~ ~2 minecraft:stone");
		hold(print);
		ctx.waitTicks(10);
		check("a print in the hand shows where it would stand", () -> Boolean.TRUE.equals(com.itsthejimjam.realcamera.client.print.PrintPreview.testShown()));
		shot("stand_preview");
		click(RIGHT);
		ctx.waitTicks(40);
		check("it stands on the block and left the hand", () -> standingPrint() != null
				&& net.minecraft.client.Minecraft.getInstance().player.getMainHandItem().isEmpty());
		check("its front is to the player", () -> standingPrint().stand().turn() == 8);
		note("  box " + ctx.computeOnClient(mc -> standingPrint().getBoundingBox()));
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 10.5");
		ctx.waitTicks(10);
		checkPrintColour("stand_front");
		click(RIGHT);
		check("a right-click turns it", () -> standingPrint().stand().turn() == 9);
		shot("stand_turned");
		for (int i = 0; i < 6; i++) {
			click(RIGHT);
		}
		check("... and again: " + turn(), () -> standingPrint().stand().turn() == 15);
		shot("stand_back");
		for (int i = 0; i < 9; i++) {
			click(RIGHT);
		}
		check("... all the way round: " + turn(), () -> standingPrint().stand().turn() == 8);
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0.5");   // (sneaking brings the eyes down to the print)
		ctx.getInput().holdKey(o -> o.keyShift);
		ctx.waitTicks(10);
		click(RIGHT);
		ctx.getInput().releaseKey(o -> o.keyShift);
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 10.5");
		ctx.waitTicks(10);
		check("Shift + right-click turns it back, its size stays: " + turn(), () -> standingPrint().stand().turn() == 7
				&& standingPrint().print().size() == 0);
		click(RIGHT);
		// the same photo printed two blocks long, on the ground beside it
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			BlockPos on = p.blockPosition().offset(-2, -1, 3);
			Worlds.of(p).addFreshEntity(com.itsthejimjam.realcamera.print.PrintEntity.at(Worlds.of(p), on, net.minecraft.core.Direction.UP,
					new net.minecraft.world.phys.Vec3(on.getX() + 0.5, on.getY() + 1, on.getZ() + 0.5), 20.0f, sized(print, 2)));
		});
		ctx.waitTicks(20);
		shot("stand_sizes");
		check("a print of two blocks stands on the ground", () -> printsStanding() == 2);
		server.runOnServer(s -> {
			for (var e : Worlds.of(player(s)).getEntitiesOfClass(com.itsthejimjam.realcamera.print.PrintEntity.class,
					new net.minecraft.world.phys.AABB(player(s).blockPosition()).inflate(8), e -> e.print().size() == 2 && e.stand() != null)) {
				e.discard();
			}
		});
		hold(body(PhotoMode.LENS_35MM));
		click(RIGHT);
		check("a camera is raised in front of it, it does not turn", () -> PhotoModeSession.isActive() && standingPrint().stand().turn() == 8);
		click(RIGHT);
		hold(ItemStack.EMPTY);
		// a second one: its block goes, it falls
		server.runCommand("execute as @p at @p run setblock ~3 ~ ~2 minecraft:oak_slab");
		boolean stood = server.computeOnServer(s -> {
			ServerPlayer p = player(s);
			BlockPos on = p.blockPosition().offset(3, 0, 2);
			var e = com.itsthejimjam.realcamera.print.PrintEntity.at(Worlds.of(p), on, net.minecraft.core.Direction.UP,
					new net.minecraft.world.phys.Vec3(on.getX() + 0.5, on.getY() + 0.5, on.getZ() + 0.5), 0.0f, print.copy());
			boolean fits = e.survives() && Math.abs(e.getBoundingBox().minY - on.getY() - 0.5) < 1e-6;
			return fits && Worlds.of(p).addFreshEntity(e);
		});
		check("one stands on a slab", () -> stood);
		String near = server.computeOnServer(s -> {   // on a fence; before a wall with a painting over the block: small yes, large no
			ServerPlayer p = player(s);
			var level = Worlds.of(p);
			BlockPos on = p.blockPosition().offset(-3, 0, 2);
			level.setBlock(on, net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState(), 3);
			String out = "fence " + standAt(level, on, 0.0f, print).survives();
			level.setBlock(on, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
			level.setBlock(on.offset(0, 1, 1), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
			var hung = new com.itsthejimjam.realcamera.print.PrintEntity(level, on.above(), net.minecraft.core.Direction.NORTH, sized(print, 1));
			level.addFreshEntity(hung);
			out += ", before a hung one: small " + standAt(level, on, 45.0f, print).survives() + " large " + standAt(level, on, 90.0f, sized(print, 4)).survives();
			hung.discard();
			level.setBlock(on.offset(0, 1, 1), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
			level.setBlock(on, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
			return out;
		});
		check("places to stand: " + near, () -> near.equals("fence true, before a hung one: small true large false"));
		server.runCommand("execute as @p at @p run setblock ~3 ~ ~2 minecraft:air");
		ctx.waitTicks(130);
		int lying = server.computeOnServer(s -> Worlds.of(player(s)).getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(player(s).blockPosition()).inflate(8), e -> e.getItem().is(PhotoMode.PRINT_ITEM)).size()
				+ player(s).getInventory().countItem(PhotoMode.PRINT_ITEM));
		check("the slab goes, the print falls as an item (" + lying + "), the other one stays", () -> lying == 1 && printsStanding() == 1);
		click(RIGHT);
		check("the one that stays is left turned: " + turn(), () -> standingPrint().stand().turn() == 9);
		server.runCommand("kill @e[type=item]");
		server.runCommand("clear @p");
		server.runCommand("execute as @p at @p run tp @p ~-6 ~ ~ 0 0");
		ctx.waitTicks(10);
	}

	private static ItemStack sized(ItemStack print, int size) {
		var p = Comp.get(print, PhotoMode.PRINT);
		ItemStack out = Comp.one(print);
		Comp.set(out, PhotoMode.PRINT, new com.itsthejimjam.realcamera.print.Print(p.photo(), p.pixelW(), p.pixelH(), size, p.by(), p.day(), p.frame()));
		return out;
	}

	private static com.itsthejimjam.realcamera.print.PrintEntity standAt(net.minecraft.world.level.Level level, BlockPos on, float yaw, ItemStack print) {
		return com.itsthejimjam.realcamera.print.PrintEntity.at(level, on, net.minecraft.core.Direction.UP,
				new net.minecraft.world.phys.Vec3(on.getX() + 0.5, on.getY() + 1, on.getZ() + 0.5), yaw, print.copy());
	}

	private static int printsStanding() {
		int n = 0;
		for (var e : net.minecraft.client.Minecraft.getInstance().level.entitiesForRendering()) {
			n += e instanceof com.itsthejimjam.realcamera.print.PrintEntity p && p.stand() != null ? 1 : 0;
		}
		return n;
	}

	private static com.itsthejimjam.realcamera.client.menu.AlbumScreen albumScreen() {
		return Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.AlbumScreen a ? a : null;
	}

	private static List<com.itsthejimjam.realcamera.print.Album.Page> albumPages() {
		return com.itsthejimjam.realcamera.print.Album.pages(net.minecraft.client.Minecraft.getInstance().player.getMainHandItem());
	}

	private void press(String what, int at) {
		boolean there = ctx.computeOnClient(mc -> albumScreen() != null && albumScreen().testPress(what, at));
		if (!there) {
			check("album: there is \"" + what + "\" to press", () -> false);
		}
		ctx.waitTicks(8);
	}

	/** Prints put in an album, written under, moved, taken out. */
	private void album(ItemStack print) {
		server.runCommand("clear @p");
		server.runOnServer(s -> {
			ItemStack three = print.copy();
			three.setCount(3);
			player(s).getInventory().setItem(5, three);
		});
		hold(new ItemStack(PhotoMode.PHOTO_ALBUM));
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 -30");
		ctx.waitTicks(5);
		click(RIGHT);
		check("the album opens", () -> albumScreen() != null);
		shot("album_empty");
		press("add", -1);
		shot("album_pick");
		for (int i = 0; i < 3; i++) {
			press("pick", 5);
		}
		check("three prints put in, none left in the pockets", () -> albumPages().size() == 3
				&& net.minecraft.client.Minecraft.getInstance().player.getInventory().countItem(PhotoMode.PRINT_ITEM) == 0);
		ctx.waitTicks(5);
		if (ctx.computeOnClient(mc -> albumPages().size() > 2)) {
			press("previous", -1);
			press("note", 1);
			ctx.getInput().typeChars("Home, day 1");
			ctx.waitTicks(5);
			shot("album_writing");
			press("photo", 0);
			ctx.waitTicks(20);
			shot("album_large");
			check("what was typed is written under it", () -> albumPages().get(1).note().equals("Home, day 1"));
			ctx.getInput().pressKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_ESCAPE));
			ctx.waitTicks(5);
			shot("album_pages");
			press("earlier", 1);
			check("moved to the front", () -> albumPages().get(0).note().equals("Home, day 1"));
			press("take", 0);
			boolean named = server.computeOnServer(s -> {
				var inv = player(s).getInventory();
				for (int i = 0; i < 36; i++) {
					if (inv.getItem(i).is(PhotoMode.PRINT_ITEM)) {
						return inv.getItem(i).getHoverName().getString().equals("Home, day 1") && Comp.has(inv.getItem(i), PhotoMode.PRINT);
					}
				}
				return false;
			});
			check("taken out: two left, the print is in the pockets under its name", () -> named && albumPages().size() == 2);
		}
		ctx.getInput().pressKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_ESCAPE));
		ctx.waitTicks(5);
		check("Escape closes the album", () -> Mc.screen() == null);
		// creative, the pockets full: the print must not be gone; and two changes in one go, as with a slow server
		server.runCommand("gamemode creative @p");
		server.runOnServer(s -> {
			for (int i = 1; i < 36; i++) {
				player(s).getInventory().setItem(i, new ItemStack(net.minecraft.world.item.Items.DIRT, 64));
			}
		});
		ctx.waitTicks(5);
		click(RIGHT);
		ctx.runOnClient(mc -> {
			if (albumScreen() != null) {
				albumScreen().testPress("later", 0);
				albumScreen().testPress("take", 1);
			}
		});
		ctx.waitTicks(10);
		int out = server.computeOnServer(s -> Worlds.of(player(s)).getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(player(s).blockPosition()).inflate(8), e -> e.getItem().is(PhotoMode.PRINT_ITEM)).size());
		check("creative with full pockets: the print taken out lies there (" + out + "), two changes at once both done", () -> out == 1 && albumPages().size() == 1);
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		server.runCommand("gamemode survival @p");
		server.runCommand("kill @e[type=item]");
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		server.runCommand("clear @p");
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		ctx.waitTicks(5);
	}

	static int printsShown() {
		int n = 0;
		for (var e : net.minecraft.client.Minecraft.getInstance().level.entitiesForRendering()) {
			if (e instanceof com.itsthejimjam.realcamera.print.PrintEntity p && p.print() != null
					&& com.itsthejimjam.realcamera.client.print.PrintPhotos.texture(p.print().photo()) != null) {
				n++;
			}
		}
		return n;
	}

	/** The middle of the screen (the print) must show the photo's pink, not black. */
	/** The game's light texture and what is bound where (a black world after rejoining, 1.21.4 NeoForge, 2026-12-25): WRONG when full light is dark. */
	void light(String when) {
		//? if >=1.21.2 && <1.21.5 {
		/*String[] out = new String[1];
		ctx.runOnClient(mc -> {
			mc.gameRenderer.lightTexture().turnOnLightLayer();
			int id = com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(2);
			int unit = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);
			org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE2);
			int bound = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
			int sampler = org.lwjgl.opengl.GL.getCapabilities().OpenGL33 || org.lwjgl.opengl.GL.getCapabilities().GL_ARB_sampler_objects
					? org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL33.GL_SAMPLER_BINDING) : 0;
			int pack = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER_BINDING);
			org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0);
			org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, id);
			float[] px = new float[16 * 16 * 4];
			org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_FLOAT, px);
			int min = org.lwjgl.opengl.GL11.glGetTexParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER);
			org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, bound);
			org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, pack);
			org.lwjgl.opengl.GL13.glActiveTexture(unit);
			boolean dark = px[255 * 4] < 0.2f && px[255 * 4 + 1] < 0.2f;
			out[0] = (dark ? "WRONG " : "ok    ") + when + ": light texture " + id + " dark corner " + px[0] + ", full light " + px[255 * 4] + " " + px[255 * 4 + 1] + " " + px[255 * 4 + 2]
					+ ", only sky " + px[240 * 4] + "; slot 2 has " + bound + " sampler " + sampler + " filter " + min
					+ "; blend " + org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND) + " " + org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_SRC_RGB)
					+ "/" + org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_DST_RGB) + "; sky " + mc.level.getSkyDarken(1.0f) + " rain " + mc.level.getRainLevel(1.0f)
					+ " thunder " + mc.level.getThunderLevel(1.0f) + " time " + mc.level.getDayTime() + " gamma " + mc.options.gamma().get();
		});
		if (out[0].startsWith("WRONG")) {
			wrong++;
		}
		note(out[0]);
		*///?}
	}

	void checkPrintColour(String name) {
		checkPrintColour(name, false);
	}

	void checkPrintColour(String name, boolean green) {
		java.nio.file.Path file = ctx.takeScreenshot(name);
		try {
			var img = javax.imageio.ImageIO.read(file.toFile());
			long r = 0, g = 0, b = 0;
			int n = 0;
			for (int y = img.getHeight() / 2 - 8; y < img.getHeight() / 2 + 8; y++) {
				for (int x = img.getWidth() / 2 - 24; x < img.getWidth() / 2 - 8; x++) {   // beside the crosshair
					int c = img.getRGB(x, y);
					r += c >> 16 & 255;
					g += c >> 8 & 255;
					b += c & 255;
					n++;
				}
			}
			r /= n;
			g /= n;
			b /= n;
			boolean pink = green ? g > 60 && g > r * 1.5 && g > b * 1.5 : r > 60 && b > 50 && r > g * 1.6 && b > g * 1.3;
			if (!pink) {
				wrong++;
				light(name);
				ctx.waitTicks(40);
				ctx.takeScreenshot(name + "_later");   // one bad frame, or does it stay?
				light(name + ", 40 ticks later");
			}
			note((pink ? "ok    " : "WRONG ") + name + ": the print shows its photo (middle of the screen rgb " + r + " " + g + " " + b + ")");
		} catch (Exception e) {
			wrong++;
			note("WRONG " + name + ": " + e);
		}
	}

	private void viewPhotos() {
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card("a.png", "b.png")));
		hold(body);
		click(RIGHT);
		check("camera body raised", () -> PhotoModeSession.isActive());
		ctx.getInput().pressKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_TAB));
		ctx.waitTicks(5);
		check("Tab opens the camera's menu", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.SettingsPanelScreen);
		check("HDR bracketing and RAW are off, even when a saved setting asks for them", () -> {
			com.itsthejimjam.realcamera.client.Bracket.setFramesIndex(2);
			boolean off = !com.itsthejimjam.realcamera.client.Bracket.on() && !com.itsthejimjam.realcamera.client.PhotoCapture.experimental();
			com.itsthejimjam.realcamera.client.Bracket.resetFrames();
			return off;
		});
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(5);
		takePhoto();
		ctx.runOnClient(mc -> McWorld.setScreen(new com.itsthejimjam.realcamera.client.menu.CardViewScreen(Mc.screen())));
		ctx.waitTicks(20);
		check("View Photos open with the card's photos", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.CardViewScreen);
		shot("view_photos");
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(5);
		click(RIGHT);
		check("camera body lowered", () -> !PhotoModeSession.isActive());
	}

	/** A real photo with the camera body (26.4 crashed here, 2026-12-19): it must land on the card as a readable picture. */
	void takePhoto() {
		String before = ctx.computeOnClient(mc -> PhotoModeSession.cardLabel());
		int written = ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.savedCount());
		ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.request());
		for (int i = 0; i < 150 && ctx.computeOnClient(mc -> PhotoModeSession.cardLabel()).equals(before); i++) {
			ctx.waitTicks(2);
		}
		for (int i = 0; i < 300 && ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.savedCount()) == written; i++) {
			ctx.waitTicks(2);   // (its name is on the card before it is written)
		}
		ctx.waitTicks(20);
		String after = ctx.computeOnClient(mc -> PhotoModeSession.cardLabel());
		note("  card before / after the shot: " + before + " / " + after);
		check("a photo is taken and goes on the card", () -> !after.equals(before));
		java.io.File newest = ctx.computeOnClient(mc -> {
			java.io.File[] fs = com.itsthejimjam.realcamera.client.print.CardFiles.dir().listFiles(
					f -> f.isFile() && !f.getName().equals("print_me.png") && !f.getName().contains("_RAW") && f.getName().matches(".*\\.(png|jpg)"));
			java.io.File best = null;
			for (java.io.File f : fs == null ? new java.io.File[0] : fs) {
				if (best == null || f.lastModified() > best.lastModified()) {
					best = f;
				}
			}
			return best;
		});
		try {
			var img = newest == null ? null : javax.imageio.ImageIO.read(newest);
			double mean = 0;
			if (img != null) {
				for (int y = 0; y < img.getHeight(); y += 8) {
					for (int x = 0; x < img.getWidth(); x += 8) {
						int c = img.getRGB(x, y);
						mean += ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) / 3.0;
					}
				}
				mean /= (double) ((img.getHeight() + 7) / 8) * ((img.getWidth() + 7) / 8);
			}
			boolean good = img != null && img.getWidth() > 100 && mean > 20 && mean < 250;
			if (!good) {
				wrong++;
			}
			note((good ? "ok    " : "WRONG ") + "the photo file is a picture: " + (newest == null ? "none" : newest.getName() + " "
					+ (img == null ? "unreadable" : img.getWidth() + "x" + img.getHeight() + ", mean " + Math.round(mean))));
		} catch (Exception e) {
			wrong++;
			note("WRONG the photo file: " + e);
		}
	}

	private static boolean overlayUp(net.minecraft.client.Minecraft mc) {
		//? if >=26.2 {
		return mc.gui.overlay() != null;
		//?} else
		/*return mc.getOverlay() != null;*/
	}

	private static boolean serverFrozen() {
		var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
		return server.tickRateManager().isFrozen();
	}

	private ItemStack body(net.minecraft.world.item.Item lens, String... photos) {
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(lens), ItemStack.EMPTY, card(photos)));
		return body;
	}

	/** One check for each bug found by reading the code on 2026-12-24 (all of them were in 1.1.1). */
	private void bugs() {
		server.runCommand("clear @p");
		loadoutMenu();
		droneFromCamera();
		data();
		capture();
		droneInTheWorld();
		files();
		fileWindow();
	}

	/** Windows' folder / open / save window, a program of its own: started from this install and set up, never shown. */
	private void fileWindow() {
		if (!System.getProperty("os.name", "").startsWith("Windows")) {
			return;
		}
		java.io.File dir = new java.io.File("F\u00F6tos & \u5199\u771F").getAbsoluteFile();
		dir.mkdirs();
		for (String kind : new String[] {"folder-check", "open-check", "save-check"}) {
			for (String mod : new String[] {"realcamera.client.menu.SystemFolder", "photomode.SystemWindow"}) {   // Photomode's, when it is there, is the same
				if (mod.startsWith("photomode") && !com.itsthejimjam.realcamera.client.Loader.isModLoaded("photomode")) {
					continue;
				}
				long began = System.nanoTime();
				String got;
				try {
					got = (String) Class.forName("com.itsthejimjam." + mod).getMethod("run", java.util.Map.class).invoke(null, java.util.Map.of("FW_KIND", kind,
							"FW_TITLE", "RDC test", "FW_FOLDER", dir.getPath(), "FW_NAME", "Look.pmrecipe", "FW_LABEL", "Recipe", "FW_FILES", "*.pmrecipe;*.cube", "FW_END", "pmrecipe"));
				} catch (java.lang.reflect.InvocationTargetException e) {
					got = String.valueOf(e.getCause());
				} catch (Exception e) {
					got = e.toString();
				}
				String g = got;
				check("file window " + kind + " of " + mod + " in " + (System.nanoTime() - began) / 1_000_000 + " ms begins in " + g, () -> new java.io.File(g).equals(dir));
			}
		}
	}

	/** The player's own files with a mistake in them, and slider steps too small to see (found in Photomode). */
	private void files() {
		hold(new ItemStack(PhotoMode.CREATIVE_CAMERA));
		click(RIGHT);   // (the clock shown can only be moved with the camera up)
		check("creative camera up for the sliders", () -> PhotoModeSession.isActive());
		String[] got = {"", "", "", ""};
		ctx.runOnClient(mc -> {
			var json = com.itsthejimjam.realcamera.client.Loader.configDir().resolve("realcamera.json");
			var bad = json.resolveSibling("realcamera.json.bad");
			try {
				com.itsthejimjam.realcamera.client.JbsConfig.save();
				String good = java.nio.file.Files.readString(json);
				java.nio.file.Files.deleteIfExists(bad);
				java.nio.file.Files.writeString(json, "{ \"blurIntensity\": 2.0, oops");
				com.itsthejimjam.realcamera.client.JbsConfig.load();
				got[0] = java.nio.file.Files.exists(bad) && java.nio.file.Files.readString(bad).contains("oops") ? "kept" : "lost";
				java.nio.file.Files.writeString(json, good);
				com.itsthejimjam.realcamera.client.JbsConfig.load();
				java.nio.file.Files.deleteIfExists(bad);
				// a LUT for colours 0..2 that changes nothing, its title in another encoding
				StringBuilder s = new StringBuilder("TITLE \"\u00A9\"\nLUT_3D_SIZE 2\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 2 2 2\n");
				for (int i = 0; i < 8; i++) {
					s.append((i & 1) * 2).append(' ').append((i >> 1 & 1) * 2).append(' ').append((i >> 2) * 2).append('\n');
				}
				var cube = json.resolveSibling("rdctest.cube");
				java.nio.file.Files.write(cube, s.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
				String err = com.itsthejimjam.realcamera.client.Editor.readCube(cube.toFile());
				got[1] = err != null ? err : com.itsthejimjam.realcamera.client.Editor.testCube(0) + " .. " + com.itsthejimjam.realcamera.client.Editor.testCube(21);
				java.nio.file.Files.deleteIfExists(cube);
			} catch (Exception e) {
				got[0] += e;
			}
			com.itsthejimjam.realcamera.client.Editor.testNoCube();
			got[2] = com.itsthejimjam.realcamera.client.SideWindow.testSmallSteps(com.itsthejimjam.realcamera.client.Editor::rows);
			got[3] = com.itsthejimjam.realcamera.client.SideWindow.testSmallSteps(com.itsthejimjam.realcamera.client.TimeWeather::rows);
		});
		check("settings file with a typing mistake: " + got[0], () -> got[0].equals("kept"));
		check("LUT with its own input range, odd title: " + got[1], () -> got[1].equals("0.0 .. 1.0"));
		check("Editor sliders a small step does not move: [" + got[2] + "]", () -> got[2].isEmpty());
		check("Time / Weather sliders a small step does not move: [" + got[3] + "]", () -> got[3].isEmpty());
		ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.FilterSession.resetAll());
		click(RIGHT);
	}

	/** The camera's menu writes each change to the camera it was opened on, at once, and to no other. */
	private void loadoutMenu() {
		String[] got = {"", "", ""};
		hold(body(PhotoMode.LENS_35MM, "a.png"));
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.getInventory().setItem(8, body(PhotoMode.LENS_50MM, "other.png"));
			p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) ->
					new com.itsthejimjam.realcamera.menu.CameraBodyMenu(id, inv, pl.getMainHandItem()), Component.literal("camera")));
			var m = p.containerMenu;
			ItemStack held = p.getMainHandItem();
			m.quickMoveStack(p, 0);
			got[0] = "lens out: in the camera " + !PhotoMode.loadoutLens(held).isEmpty() + ", in the pockets " + p.getInventory().countItem(PhotoMode.LENS_35MM);
			com.itsthejimjam.realcamera.card.MemoryCard.change(held, c -> com.itsthejimjam.realcamera.card.MemoryCard.add(c, "late.png"));
			m.broadcastChanges();
			// another camera comes into the hand by its number key, the menu still open
			p.setItemInHand(InteractionHand.MAIN_HAND, p.getInventory().getItem(8));
			p.getInventory().setItem(8, held);
			m.quickMoveStack(p, 2);
			p.closeContainer();
			ItemStack other = p.getMainHandItem();
			got[1] = "first " + com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(held));
			got[2] = "other " + PhotoMode.loadoutLens(other).is(PhotoMode.LENS_50MM) + " " + com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(other));
		});
		ctx.waitTicks(5);
		check("camera menu, " + got[0], () -> got[0].equals("lens out: in the camera false, in the pockets 1"));
		check("camera menu, another camera in the hand meanwhile: " + got[1] + ", " + got[2],
				() -> got[1].equals("first [a.png, late.png]") && got[2].equals("other true [other.png]"));
		server.runCommand("clear @p");
	}

	/** A drone made from a loaded camera has its card; the lens comes back. */
	private void droneFromCamera() {
		String[] got = {""};
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			p.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, pl) -> new com.itsthejimjam.realcamera.menu.WorkbenchMenu(id, inv,
					net.minecraft.world.inventory.ContainerLevelAccess.create(Worlds.of(p), p.blockPosition())), Component.literal("bench")));
			var m = p.containerMenu;
			String grid = "   I    IUDUI IIDCDII IUDUI    I   ";
			for (int i = 0; i < grid.length(); i++) {
				ItemStack in = switch (grid.charAt(i)) {
					case 'I' -> new ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
					case 'U' -> new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
					case 'D' -> new ItemStack(net.minecraft.world.item.Items.DIAMOND);
					case 'C' -> body(PhotoMode.LENS_35MM, "a.png", "b.png");
					default -> ItemStack.EMPTY;
				};
				m.getSlot(1 + i).set(in);
			}
			m.quickMoveStack(p, 0);
			p.closeContainer();
			ItemStack drone = ItemStack.EMPTY;
			for (int i = 0; i < 36; i++) {
				if (PhotoMode.isDrone(p.getInventory().getItem(i))) {
					drone = p.getInventory().getItem(i);
				}
			}
			got[0] = "drone " + !drone.isEmpty() + ", photos on its card " + com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(drone))
					+ ", lens back " + p.getInventory().countItem(PhotoMode.LENS_35MM);
		});
		check("made from a loaded camera: " + got[0], () -> got[0].equals("drone true, photos on its card [a.png, b.png], lens back 1"));
		server.runCommand("clear @p");
	}

	private void data() {
		String[] got = {"", ""};
		server.runOnServer(s -> {
			got[0] = new ItemStack(net.minecraft.world.item.Items.IRON_AXE).getDestroySpeed(PhotoMode.EDITING_STATION.defaultBlockState()) + " "
					+ new ItemStack(net.minecraft.world.item.Items.IRON_AXE).getDestroySpeed(PhotoMode.CAMERA_WORKBENCH.defaultBlockState()) + " "
					+ new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE).getDestroySpeed(PhotoMode.TRIPOD.defaultBlockState());
			int n = 0;
			for (String r : new String[] {"camera_body", "camera_workbench", "editing_station", "memory_card_basic", "memory_card_standard",
					"memory_card_large", "memory_card_pro"}) {
				//? if >=1.20.2 {
				n += s.getAdvancements().get(PhotoMode.id("recipes/" + r)) != null ? 1 : 0;
				//?} else
				/*n += s.getAdvancements().getAdvancement(PhotoMode.id("recipes/" + r)) != null ? 1 : 0;*/
			}
			got[1] = n + " of 7";
		});
		check("axe on the station and the bench, pickaxe on the tripod: " + got[0], () -> got[0].equals("6.0 6.0 6.0"));
		check("recipes the book can tell of: " + got[1], () -> got[1].equals("7 of 7"));
	}

	private void capture() {
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 10");
		hold(body(PhotoMode.LENS_35MM));
		click(RIGHT);
		var reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
		for (int i = 0; i < 600 && !reload.isDone(); i++) {
			ctx.waitTicks(2);
		}
		for (int i = 0; i < 200 && ctx.computeOnClient(mc -> overlayUp(mc)); i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(20);
		check("the camera is still up after the resource packs were loaded again", () -> PhotoModeSession.isActive());
		// the light meter reads a smaller picture before 1.21.5: it must see the same as in the full one
		float[] stops = new float[2];
		for (int way = 0; way < 2; way++) {
			boolean old = way == 0;
			ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.Histogram.testOldWay = old);
			ctx.waitTicks(40);
			stops[way] = ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.Histogram.meterStops());
		}
		check("light meter, whole picture / as read now: " + stops[0] + " / " + stops[1],
				() -> stops[0] != 0.0f && Math.abs(stops[0] - stops[1]) < 0.1f);
		server.runOnServer(sv -> sv.tickRateManager().setFrozen(true));
		ctx.waitTicks(5);
		takePhoto();
		check("the player's own /tick freeze stays after a photo", RdcSmokeTest::serverFrozen);
		server.runOnServer(sv -> sv.tickRateManager().setFrozen(false));
		//? if <1.21.5 {
		/*check("the live picture was held at the window's size during it: " + com.itsthejimjam.realcamera.client.HeldFrame.testDrawnW, () ->
				com.itsthejimjam.realcamera.client.HeldFrame.testDrawnW == net.minecraft.client.Minecraft.getInstance().getWindow().getWidth());
		*///?}
		ctx.runOnClient(mc -> {
			com.itsthejimjam.realcamera.client.FilterSession.setShootModeIndex(3);   // shutter by hand
			com.itsthejimjam.realcamera.client.FilterSession.setIsoModeIndex(1);
			for (int i = 0; i < com.itsthejimjam.realcamera.client.FilterSession.SHUTTER_OPTIONS.length && com.itsthejimjam.realcamera.client.FilterSession.getShutterSeconds() < 2.0; i++) {
				com.itsthejimjam.realcamera.client.FilterSession.setShutterIndex(i);
			}
			note("  long exposure of " + com.itsthejimjam.realcamera.client.FilterSession.getShutterSeconds() + " s");
			com.itsthejimjam.realcamera.client.PhotoCapture.request();
		});
		ctx.waitTicks(4);
		check("a long exposure is being taken", () -> com.itsthejimjam.realcamera.client.PhotoCapture.isLongExposureCapture());
		ctx.runOnClient(mc -> mc.pauseGame(false));
		ctx.waitTicks(4);
		check("the pause menu drops it, camera still up", () -> !com.itsthejimjam.realcamera.client.PhotoCapture.wantsBigFrame() && PhotoModeSession.isActive());
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(10);
		check("... and time runs again", () -> !serverFrozen());
		takePhoto();   // a whole long exposure
		ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.FilterSession.resetAll());
		// the right button over a chest: the camera goes down, the chest stays shut
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		server.runCommand("execute as @p at @p run setblock ~ ~1 ~2 minecraft:chest");
		ctx.waitTicks(10);
		ctx.getInput().holdMouse(com.itsthejimjam.realcamera.client.Input.gameButton(RIGHT));
		ctx.waitTicks(10);
		ctx.getInput().releaseMouse(com.itsthejimjam.realcamera.client.Input.gameButton(RIGHT));
		ctx.waitTicks(10);
		check("a held right-click over a chest puts the camera down and nothing else", () -> !PhotoModeSession.isActive() && Mc.screen() == null);
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		server.runCommand("execute as @p at @p run setblock ~ ~1 ~2 minecraft:air");
		// another body by its number: its own lens
		server.runOnServer(s -> player(s).getInventory().setItem(1, body(PhotoMode.LENS_200_600MM)));
		ctx.waitTicks(5);
		click(RIGHT);
		double first = ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.FilterSession.currentFocalMm()).doubleValue();
		key(GLFW.GLFW_KEY_2);
		double second = ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.FilterSession.currentFocalMm()).doubleValue();
		check("the other camera has its own lens: " + first + " mm, then " + second, () -> first == 35 && second >= 200);
		key(GLFW.GLFW_KEY_2 - 1);
		// the other camera's number in the middle of a long exposure: the photo is for the first one's card
		ctx.runOnClient(mc -> {
			com.itsthejimjam.realcamera.client.FilterSession.setShootModeIndex(3);
			com.itsthejimjam.realcamera.client.FilterSession.setIsoModeIndex(1);
			for (int i = 0; i < com.itsthejimjam.realcamera.client.FilterSession.SHUTTER_OPTIONS.length && com.itsthejimjam.realcamera.client.FilterSession.getShutterSeconds() < 2.0; i++) {
				com.itsthejimjam.realcamera.client.FilterSession.setShutterIndex(i);
			}
		});
		int written = ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.savedCount());
		ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.request());
		ctx.waitTicks(4);
		key(GLFW.GLFW_KEY_2);
		for (int i = 0; i < 300 && ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.savedCount()) == written; i++) {
			ctx.waitTicks(2);
		}
		ctx.waitTicks(10);
		String cards = server.computeOnServer(s -> {
			var inv = player(s).getInventory();
			return com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(inv.getItem(0))).size() + " and "
					+ com.itsthejimjam.realcamera.card.MemoryCard.photos(PhotoMode.loadoutCard(inv.getItem(1))).size();
		});
		check("another camera's number during a photo: photos on the two cards " + cards, () -> cards.equals("3 and 0"));
		ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.FilterSession.resetAll());
		click(RIGHT);
		key(GLFW.GLFW_KEY_2 - 1);   // (the 1; 26.3's own list in GLFW.java has no name for it)
		server.runCommand("clear @p");
	}

	private void key(int glfw) {
		ctx.getInput().pressKey(com.itsthejimjam.realcamera.client.Input.game(glfw));
		ctx.waitTicks(5);
	}

	private void droneInTheWorld() {
		// a hill behind the player
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		server.runCommand("execute as @p at @p run fill ~-2 ~ ~-5 ~2 ~5 ~-1 minecraft:stone");
		ctx.waitTicks(5);
		fly();
		check("the drone does not start inside the wall", () -> net.minecraft.client.Minecraft.getInstance().level.noCollision(PhotoModeSession.getCamera()));
		server.runCommand("execute as @p at @p run fill ~-2 ~ ~-5 ~2 ~5 ~-1 minecraft:air");
		key(GLFW.GLFW_KEY_2);
		key(GLFW.GLFW_KEY_Q);
		click(RIGHT);
		boolean kept = server.computeOnServer(s -> PhotoMode.isDrone(player(s).getInventory().getItem(0)));
		check("number key and Q while it flies: the drone is still in the hand", () -> kept && PhotoMode.isDrone(net.minecraft.client.Minecraft.getInstance().player.getMainHandItem()));
		click(RIGHT);
		check("it flies again", () -> PhotoModeSession.isDrone());
		server.runCommand("execute as @p at @p run tp @p ~4 ~ ~");
		ctx.waitTicks(10);
		check("a short teleport under the drone is taken, it flies on: " + ctx.computeOnClient(mc -> apart()), () -> apart() < 0.5 && PhotoModeSession.isDrone());
		server.runCommand("execute as @p at @p run tp @p ~30 ~ ~");
		ctx.waitTicks(20);
		check("a long one ends the flight: " + ctx.computeOnClient(mc -> apart()), () -> apart() < 0.5 && !PhotoModeSession.isActive());
		if (ctx.computeOnClient(mc -> PhotoModeSession.isActive())) {
			click(RIGHT);
		}
		server.runCommand("execute as @p at @p run tp @p ~-34 ~ ~");
		ctx.waitTicks(20);
	}

	/** Blocks between where the world and where the player's own game have the player. */
	private double apart() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		return mc.player.position().distanceTo(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0).position());
	}

	private void drone() {
		ItemStack drone = new ItemStack(PhotoMode.DRONE);
		PhotoMode.setLoadout(drone, List.of(ItemStack.EMPTY, ItemStack.EMPTY, card()));
		hold(drone);
		click(RIGHT);
		check("drone flies", () -> PhotoModeSession.isDrone());
		float before = yaw();
		// one mouse movement, as the game collects it between frames
		ctx.runOnClient(mc -> ((com.itsthejimjam.realcamera.test.mixin.MouseGrabAccess) mc.mouseHandler).rdctest$setMovedX(40));
		ctx.waitTicks(5);
		float turned = yaw();
		ctx.waitTicks(40);
		float after = yaw();
		note((Math.abs(turned - before) > 0.5f ? "ok    " : "WRONG ") + "drone turned by the movement: " + (turned - before));
		note((Math.abs(after - turned) < 0.01f ? "ok    " : "WRONG ") + "drone stops turning after it: " + (after - turned) + " more in 40 ticks");
		if (Math.abs(after - turned) >= 0.01f) {
			wrong++;
		}
		if (Math.abs(turned - before) <= 0.5f) {
			wrong++;
		}
		click(RIGHT);
		check("drone lands", () -> !PhotoModeSession.isActive());
	}

	/** What each loader registers its own way: the other two menus, the tooltip's picture, the creative tab, the tripod's and the print's drawing. */
	private void loaderParts(ItemStack print) {
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card()));
		hold(body);
		ctx.getInput().holdKey(o -> o.keyShift);
		ctx.waitTicks(5);
		click(RIGHT);
		ctx.getInput().releaseKey(o -> o.keyShift);
		ctx.waitTicks(10);
		check("Shift + right-click opens the camera's loadout", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.CameraBodyScreen
				&& !PhotoModeSession.isActive());
		checkLoadoutPicture();
		server.runOnServer(s -> player(s).closeContainer());
		ctx.waitTicks(5);
		server.runOnServer(s -> player(s).openMenu(new net.minecraft.world.SimpleMenuProvider(
				(id, inv, pl) -> new com.itsthejimjam.realcamera.menu.WorkbenchMenu(id, inv, net.minecraft.world.inventory.ContainerLevelAccess.NULL),
				Component.translatable("container.realcamera.camera_workbench"))));
		ctx.waitTicks(10);
		check("the camera workbench opens", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.CameraWorkbenchScreen);
		server.runOnServer(s -> player(s).closeContainer());
		ctx.waitTicks(5);
		//? if fabric && <26.1 {
		/*// older Fabric asks its event where the screen makes the tooltip, not in ClientTooltipComponent.create
		check("a print's tooltip has its picture", () -> print.getTooltipImage()
				.map(d -> net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback.EVENT.invoker().getComponent(d))
				.orElse(null) instanceof com.itsthejimjam.realcamera.client.print.PrintTooltip);
		*///?} else {
		check("a print's tooltip has its picture", () -> print.getTooltipImage().map(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent::create)
				.orElse(null) instanceof com.itsthejimjam.realcamera.client.print.PrintTooltip);
		//?}
		//? if >=1.20 {
		check("the camera is in a creative tab", () -> {
			var level = net.minecraft.client.Minecraft.getInstance().level;
			net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
			return net.minecraft.world.item.CreativeModeTabs.allTabs().stream().filter(tab -> tab.getType() == net.minecraft.world.item.CreativeModeTab.Type.CATEGORY)
					.anyMatch(tab -> tab.contains(new ItemStack(PhotoMode.CAMERA_BODY)));
		});
		//?}
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		server.runCommand("execute as @p at @p run setblock ~1 ~ ~3 realcamera:tripod");
		hold(print);
		ctx.waitTicks(20);
		ctx.runOnClient(mc -> {
			net.minecraft.world.entity.Entity e = mc.player;
			BlockPos at = new BlockPos(net.minecraft.util.Mth.floor(e.getX() + 1), net.minecraft.util.Mth.floor(e.getY()), net.minecraft.util.Mth.floor(e.getZ() + 3));
			note("  tripod place: " + mc.level.getBlockState(at) + ", block entity " + mc.level.getBlockEntity(at) + ", player " + e.position() + " yaw " + e.getYRot());
		});
		if (ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.ShaderPackCompat.shaderPackActive())) {
			check("the shader pack's own depth can be read", () -> {
				var kind = com.itsthejimjam.realcamera.client.ShaderPackCompat.depthKind;
				com.itsthejimjam.realcamera.client.ShaderPackCompat.depthKind = com.itsthejimjam.realcamera.client.ShaderPackCompat.DepthKind.NO_TRANSLUCENTS;
				try {
					return com.itsthejimjam.realcamera.client.ShaderPackCompat.sceneDepthTexture() != null;
				} finally {
					com.itsthejimjam.realcamera.client.ShaderPackCompat.depthKind = kind;
				}
			});
		}
		// Iris 1.6.11 + Sodium 0.4 (1.18.2, 1.19.2) show the first block entity of a chunk section, a vanilla chest too, only once
		// the view moves (RDC_TRIPROBE pictures): the head turns a little between tries, as any player's does
		for (int i = 0; i < 12; i++) {
			if (checkHandPicture(ctx.takeScreenshot("print_in_hand_and_tripod" + (i == 0 ? "" : "_late")), i == 11)) {
				note("  tripod seen after " + (20 + i * 10) + " ticks");
				break;
			}
			server.runCommand("execute as @p at @p run tp @p ~ ~ ~ " + (i % 2 == 0 ? "0.5" : "0") + " 0");
			ctx.waitTicks(10);
		}
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		server.runCommand("execute as @p at @p run setblock ~1 ~ ~3 minecraft:air");
	}

	/** What a stand leaves behind, each way it can go: one tripod, and its camera when it had one. Nothing in creative but the camera. */
	private void stands() {
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 10");
		BlockPos stand = server.computeOnServer(s -> player(s).blockPosition().offset(0, 0, 4));   // out of the player's reach for pickups
		String[] ways = {"broken by the world", "its top broken by the world", "mined", "its top mined", "punched", "its top punched",
				"creative, mined", "creative, its top mined", "blown up"};
		for (int w = 0; w < ways.length; w++) {
			for (int mounted = 0; mounted < 2; mounted++) {
				if (mounted == 0 && (w == 4 || w == 5)) {
					continue;   // a punch takes a stand only with a camera on it
				}
				int way = w;
				boolean cam = mounted == 1;
				ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
				PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card()));
				server.runCommand("kill @e[type=item]");
				server.runCommand("gamemode " + (w == 6 || w == 7 ? "creative" : "survival") + " @a");
				server.runOnServer(s -> {
					var level = s.overworld();
					ServerPlayer p = player(s);
					var st = PhotoMode.TRIPOD.defaultBlockState();
					level.setBlock(stand, st, 3);
					level.setBlock(stand.above(), st.setValue(com.itsthejimjam.realcamera.block.TripodBlock.HALF,
							net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
					if (cam) {
						level.setBlock(stand, level.getBlockState(stand).setValue(com.itsthejimjam.realcamera.block.TripodBlock.MOUNTED, true), 3);
						((com.itsthejimjam.realcamera.block.TripodBlockEntity) level.getBlockEntity(stand)).setCamera(body.copy());
					}
				});
				ctx.waitTicks(2);
				int early = tripods(stand);
				server.runOnServer(s -> {
					var level = s.overworld();
					ServerPlayer p = player(s);
					BlockPos at = way == 1 || way == 3 || way == 5 || way == 7 ? stand.above() : stand;
					if (way < 2) {
						level.destroyBlock(at, true);
					} else if (way == 4 || way == 5) {
						((com.itsthejimjam.realcamera.block.TripodBlock) PhotoMode.TRIPOD).attack(level.getBlockState(at), level, at, p);
					} else if (way == 8) {
						//? if >=1.19.3 {
						level.explode(null, stand.getX() + 0.5, stand.getY() + 0.5, stand.getZ() + 1.5, 2.0f, net.minecraft.world.level.Level.ExplosionInteraction.TNT);
						//?} else
						/*level.explode(null, stand.getX() + 0.5, stand.getY() + 0.5, stand.getZ() + 1.5, 2.0f, net.minecraft.world.level.Explosion.BlockInteraction.BREAK);*/
					} else {
						p.gameMode.destroyBlock(at);
					}
				});
				ctx.waitTicks(3);
				int trips = tripods(stand);
				int cams = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
						new net.minecraft.world.phys.AABB(stand).inflate(12), e -> PhotoMode.isCameraBody(e.getItem())).size());
				boolean gone = server.computeOnServer(s -> s.overworld().getBlockState(stand).isAir() && s.overworld().getBlockState(stand.above()).isAir());
				int want = way == 6 || way == 7 ? 0 : 1;
				check("a stand" + (cam ? " with a camera" : "") + ", " + ways[w] + ": " + trips + " tripod(s), " + cams + " camera(s), all gone " + gone
						+ (early > 0 ? ", " + early + " tripods BEFORE it" : ""), () -> (trips == want || way == 8 && trips <= 1) && cams == (cam ? 1 : 0) && gone);
				server.runCommand("execute as @p at @p run fill ~-4 ~-2 ~ ~4 ~-1 ~9 minecraft:stone");
			}
		}
		server.runCommand("gamemode survival @a");
		server.runCommand("kill @e[type=item]");
	}

	private static int pockets(ServerPlayer p) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			n += PhotoMode.isCameraBody(p.getInventory().getItem(i)) ? 1 : 0;
		}
		return n;
	}

	private int tripods(BlockPos stand) {
		return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
				new net.minecraft.world.phys.AABB(stand).inflate(12), e -> e.getItem().is(PhotoMode.TRIPOD.asItem())).stream().mapToInt(e -> e.getItem().getCount()).sum());
	}

	/** RDC_TRIPROBE=drop: a stand with a camera broken 60 times, half of them while shooting from it: is a camera ever lost? */
	private void dropProbe() {
		int lost = 0;
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 10");
		BlockPos stand = server.computeOnServer(s -> player(s).blockPosition().offset(0, 0, 2));
		for (int n = 0; n < 60; n++) {
			server.runCommand("kill @e[type=item]");
			server.runCommand("clear @a");
			ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
			PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card()));
			server.runOnServer(s -> {
				var st = PhotoMode.TRIPOD.defaultBlockState();
				s.overworld().setBlock(stand, st, 2);
				s.overworld().setBlock(stand.above(), st.setValue(com.itsthejimjam.realcamera.block.TripodBlock.HALF,
						net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
				player(s).setItemInHand(InteractionHand.MAIN_HAND, body.copy());
			});
			ctx.waitTicks(3);
			click(RIGHT);
			ctx.waitTicks(3);
			hold(ItemStack.EMPTY);
			if (n % 2 == 0) {
				click(RIGHT);
				ctx.waitTicks(4);
			}
			boolean on = server.computeOnServer(s -> s.overworld().getBlockEntity(stand) instanceof com.itsthejimjam.realcamera.block.TripodBlockEntity be
					&& PhotoMode.isCameraBody(be.getCamera()));
			server.runOnServer(s -> s.overworld().destroyBlock(stand, true));
			ctx.waitTicks(20);
			int run = n;
			int found = server.computeOnServer(s -> {
				var all = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(stand).inflate(30));
				int k = 0;
				StringBuilder what = new StringBuilder();
				for (var e : all) {
					k += PhotoMode.isCameraBody(e.getItem()) ? 1 : 0;
					what.append(' ').append(e.getItem()).append(" at ").append(e.position());
				}
				for (int i = 0; i < 36; i++) {
					ItemStack in = player(s).getInventory().getItem(i);
					k += PhotoMode.isCameraBody(in) ? 1 : 0;
					what.append(in.isEmpty() ? "" : " slot " + i + " " + in);
				}
				if (k != 1 || !on) {
					note("  try " + run + ": on the stand " + on + ", cameras " + k + ":" + what);
				}
				return k;
			});
			lost += found == 1 ? 0 : 1;
		}
		int bad = lost;
		check("a broken stand never loses its camera (" + bad + " of 60)", () -> bad == 0);
	}

	/** RDC_TRIPROBE=1: only pictures of a bare stand, before and after other changes near it (is it drawn, and what brings it up?). */
	private void standProbe() {
		String[][] steps = {{"stand", "setblock ~1 ~ ~3 realcamera:tripod"}, {"chest", "setblock ~-1 ~ ~3 minecraft:chest"}, {"stone", "setblock ~2 ~ ~4 minecraft:stone"},
				{"stand2", "setblock ~ ~ ~5 realcamera:tripod[facing=south]"}, {"turned", "tp @p ~ ~ ~ 5 5"},
				{"camera", "data merge block ~1 ~ ~3 {}"}, {"mounted", "setblock ~1 ~ ~3 realcamera:tripod[mounted=true]"}, {"noon", "time set noon"}};
		server.runCommand("execute as @p at @p run tp @p ~ ~ ~ 0 0");
		for (String[] step : steps) {
			server.runCommand("execute as @p at @p run " + step[1]);
			ctx.waitTicks(30);
			shot("probe_" + step[0]);
		}
		//? if fabric {
		// Fabric's "left the world" from another thread, as its network thread sends it at times, with the drone out
		fly();
		ctx.waitTicks(40);
		var handler = ctx.computeOnClient(mc -> mc.getConnection());
		Thread caller = new Thread(() -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.invoker()
				.onPlayDisconnect(handler, net.minecraft.client.Minecraft.getInstance()));
		caller.start();
		ctx.waitTicks(10);
		check("leaving seen on another thread puts the drone away", () -> !caller.isAlive() && !PhotoModeSession.isActive());
		//?}
	}

	/** The mouse on the lens in the loadout: its tooltip (a dark box over the light panel) and the dimmed world behind the screen. */
	private void checkLoadoutPicture() {
		int[] at = ctx.computeOnClient(mc -> {
			var s = (com.itsthejimjam.realcamera.client.menu.CameraBodyScreen) Mc.screen();
			var slot = s.getMenu().getSlot(0);
			return new int[] {(s.width - 176) / 2 + slot.x + 8, (s.height - 166) / 2 + slot.y + 8, s.width, s.height};
		});
		double w = ctx.computeOnClient(mc -> (double) mc.getWindow().getScreenWidth());
		double h = ctx.computeOnClient(mc -> (double) mc.getWindow().getScreenHeight());
		ctx.getInput().setCursorPos(at[0] * w / at[2], at[1] * h / at[3]);
		ctx.waitTicks(5);
		java.nio.file.Path file = ctx.takeScreenshot("loadout_tooltip");
		ctx.getInput().setCursorPos(w * 0.5, h * 0.5);
		try {
			var img = javax.imageio.ImageIO.read(file.toFile());
			double k = (double) img.getWidth() / at[2];
			int dark = 0, all = 0;
			for (int y = (int) ((at[1] - 12) * k); y < (at[1] - 2) * k; y++) {
				for (int x = (int) ((at[0] + 12) * k); x < (at[0] + 50) * k; x++) {
					int c = img.getRGB(x, y);
					all++;
					if ((c >> 16 & 255) < 60 && (c >> 8 & 255) < 60 && (c & 255) < 60) {
						dark++;
					}
				}
			}
			int percent = 100 * dark / all;
			int sky = img.getRGB((int) (img.getWidth() * 0.03), (int) (img.getHeight() * 0.1)), blue = sky & 255;
			check("a lens in the loadout shows its tooltip (" + percent + " % dark beside the mouse)", () -> percent >= 30);
			check("the world behind the loadout is dimmed (sky blue " + blue + ")", () -> blue < 120);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** The Tone Curve's graph (yellow line at the panel's bottom), partly in view at this window size: the clipped way of drawing it. */
	private void checkCurvePicture(java.nio.file.Path file) {
		try {
			var img = javax.imageio.ImageIO.read(file.toFile());
			int w = img.getWidth(), h = img.getHeight(), yellow = 0;
			for (int y = (int) (h * 0.70); y < h * 0.90; y++) {
				for (int x = (int) (w * 0.68); x < w * 0.94; x++) {
					int c = img.getRGB(x, y);
					if ((c >> 16 & 255) > 150 && (c >> 8 & 255) > 120 && (c & 255) < 110) {
						yellow++;
					}
				}
			}
			int line = yellow;
			check("the Tone Curve is drawn (" + line + " yellow pixels)", () -> line >= 100);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** The tripod's head (dark, in front of the grass, left of the middle) and the print's size (white, in the first slot's corner). */
	private boolean checkHandPicture(java.nio.file.Path file, boolean last) {
		try {
			var img = javax.imageio.ImageIO.read(file.toFile());
			int w = img.getWidth(), h = img.getHeight(), dark = 0, all = 0, white = 0;
			int limit = ctx.computeOnClient(mc -> com.itsthejimjam.realcamera.client.ShaderPackCompat.shaderPackActive()) ? 105 : 45;
			for (int y = (int) (h * 0.62); y < h * 0.72; y++) {
				for (int x = (int) (w * 0.33); x < w * 0.40; x++) {
					int c = img.getRGB(x, y);
					all++;
					if ((c >> 16 & 255) < limit && (c >> 8 & 255) < limit && (c & 255) < limit + 10) {
						dark++;
					}
				}
			}
			for (int y = (int) (h * 0.94); y < h; y++) {
				for (int x = (int) (w * 0.28); x < w * 0.335; x++) {
					int c = img.getRGB(x, y);
					if ((c >> 16 & 255) > 235 && (c >> 8 & 255) > 235 && (c & 255) > 235) {
						white++;
					}
				}
			}
			int darkPercent = 100 * dark / all, letters = white;
			if (darkPercent < 15 && !last) {
				return false;
			}
			check("the tripod is drawn (" + darkPercent + " % dark where it stands)", () -> darkPercent >= 15);   // (a shader pack lights it: a wider limit there)
			check("the print's size stands on its icon (" + letters + " white pixels)", () -> letters >= 28);
			return true;
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	private float yaw() {
		return ctx.computeOnClient(mc -> {
			FreeCameraEntity cam = PhotoModeSession.getCamera();
			return cam == null ? Float.NaN : cam.getYRot();
		});
	}

	static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	static ItemStack card(String... names) {
		ItemStack card = new ItemStack(PhotoMode.CARD_STANDARD);
		Comp.set(card, PhotoMode.CARD_PHOTOS, List.of(names));
		return card;
	}

	void hold(ItemStack stack) {
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
		ctx.waitTicks(10);
	}

	void click(int button) {
		// From 26.3 a click into the world while the mouse is not held only takes the mouse (the hidden test window never holds
		// it; a player's game does): the game's flag is set, not the real cursor.
		ctx.runOnClient(mc -> ((com.itsthejimjam.realcamera.test.mixin.MouseGrabAccess) mc.mouseHandler).rdctest$setGrabbed(true));
		ctx.getInput().pressMouse(com.itsthejimjam.realcamera.client.Input.gameButton(button));   // 26.3 numbers buttons 1 / 2 / 3
		ctx.waitTicks(5);
	}

	void check(String what, Supplier<Boolean> ok) {
		boolean good = ctx.computeOnClient(mc -> ok.get());
		if (!good) {
			wrong++;
		}
		note((good ? "ok    " : "WRONG ") + what);
	}

	void note(String line) {
		LOG.info("[rdctest] {}", line);
	}

	void shot(String name) {
		ctx.takeScreenshot(name);
	}
}
