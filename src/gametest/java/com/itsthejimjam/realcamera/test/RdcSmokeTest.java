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
			beside(false);
			ItemStack print = station();
			viewPhotos();
			drone();
			hold(new ItemStack(PhotoMode.EDITING_STATION));
			shot("station_in_hand");
			loaderParts(print);
			trouble();
			hang(print);
			beside(true);
			server.runCommand("execute as @p at @p run tp @p ~40 ~ ~");
			ctx.waitTicks(20);
			stands();
			server.runCommand("execute as @p at @p run tp @p ~-40 ~ ~");
			ctx.waitTicks(20);
			fly();   // and leave the world with the drone in the air
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			throw t;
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
			check("after rejoining: the print is on the wall with its picture", () -> printsShown() == 1);
			checkPrintColour("print_rejoined");
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			throw t;
		}
		note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
	}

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
		ctx.runOnClient(mc -> com.itsthejimjam.realcamera.client.PhotoCapture.request());
		for (int i = 0; i < 150 && ctx.computeOnClient(mc -> PhotoModeSession.cardLabel()).equals(before); i++) {
			ctx.waitTicks(2);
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

	private void drone() {
		ItemStack drone = new ItemStack(PhotoMode.DRONE);
		PhotoMode.setLoadout(drone, List.of(ItemStack.EMPTY, ItemStack.EMPTY, card()));
		hold(drone);
		click(RIGHT);
		check("drone flies", () -> PhotoModeSession.isDrone());
		float before = yaw();
		// one mouse movement, as the game collects it between frames
		ctx.runOnClient(mc -> {
			try {
				java.lang.reflect.Field f = net.minecraft.client.MouseHandler.class.getDeclaredField("accumulatedDX");
				f.setAccessible(true);
				f.setDouble(mc.mouseHandler, 40);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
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
			int limit = System.getenv("RDC_IRIS") != null ? 105 : 45;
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

	private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	static ItemStack card(String... names) {
		ItemStack card = new ItemStack(PhotoMode.CARD_STANDARD);
		Comp.set(card, PhotoMode.CARD_PHOTOS, List.of(names));
		return card;
	}

	private void hold(ItemStack stack) {
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
		ctx.waitTicks(10);
	}

	void click(int button) {
		// From 26.3 a click into the world while the mouse is not held only takes the mouse (the hidden test window never holds
		// it; a player's game does): the game's flag is set, not the real cursor.
		ctx.runOnClient(mc -> {
			try {
				java.lang.reflect.Field f = net.minecraft.client.MouseHandler.class.getDeclaredField("mouseGrabbed");
				f.setAccessible(true);
				f.setBoolean(mc.mouseHandler, true);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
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
