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
	private static final int RIGHT = GLFW.GLFW_MOUSE_BUTTON_RIGHT;
	private ClientGameTestContext ctx;
	private TestServerContext server;
	private int wrong;

	@Override
	public void runTest(ClientGameTestContext context) {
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
			ItemStack print = station();
			viewPhotos();
			drone();
			hold(new ItemStack(PhotoMode.EDITING_STATION));
			shot("station_in_hand");
			loaderParts(print);
			hang(print);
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
			check("after rejoining: the print is on the wall with its picture", () -> printsShown() == 1);
			checkPrintColour("print_rejoined");
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			throw t;
		}
		note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
	}

	private ItemStack station() {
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
		server.runOnServer(s -> player(s).closeContainer());
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(5);
		return out[0];
	}

	private static final int PHOTO = 0xE03CC8;   // the test photo's colour: pink, far from black and from grass and sky

	private static com.itsthejimjam.realcamera.client.menu.EditingStationScreen stationScreen() {
		return Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.EditingStationScreen s ? s : null;
	}

	private void waitStation() {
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

	private static int printsShown() {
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
	private void checkPrintColour(String name) {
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
			boolean pink = r > 60 && b > 50 && r > g * 1.6 && b > g * 1.3;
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
	private void takePhoto() {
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
		checkHandPicture(ctx.takeScreenshot("print_in_hand_and_tripod"));
		server.runCommand("execute as @p at @p run setblock ~1 ~ ~3 minecraft:air");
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
	private void checkHandPicture(java.nio.file.Path file) {
		try {
			var img = javax.imageio.ImageIO.read(file.toFile());
			int w = img.getWidth(), h = img.getHeight(), dark = 0, all = 0, white = 0;
			for (int y = (int) (h * 0.62); y < h * 0.72; y++) {
				for (int x = (int) (w * 0.33); x < w * 0.40; x++) {
					int c = img.getRGB(x, y);
					all++;
					if ((c >> 16 & 255) < 45 && (c >> 8 & 255) < 45 && (c & 255) < 55) {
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
			check("the tripod is drawn (" + darkPercent + " % dark where it stands)", () -> darkPercent >= 15);
			check("the print's size stands on its icon (" + letters + " white pixels)", () -> letters >= 28);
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

	private static ItemStack card(String... names) {
		ItemStack card = new ItemStack(PhotoMode.CARD_STANDARD);
		Comp.set(card, PhotoMode.CARD_PHOTOS, List.of(names));
		return card;
	}

	private void hold(ItemStack stack) {
		server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
		ctx.waitTicks(10);
	}

	private void click(int button) {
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

	private void check(String what, Supplier<Boolean> ok) {
		boolean good = ctx.computeOnClient(mc -> ok.get());
		if (!good) {
			wrong++;
		}
		note((good ? "ok    " : "WRONG ") + what);
	}

	private void note(String line) {
		LOG.info("[rdctest] {}", line);
	}

	private void shot(String name) {
		ctx.takeScreenshot(name);
	}
}
