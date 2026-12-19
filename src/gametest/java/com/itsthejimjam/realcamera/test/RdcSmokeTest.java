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
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The quick test that runs on every version (bash tools/bgtest.sh with PM_MC=<ver>-fabric): every mixin applied, the
 * editing station with a card in it, View Photos, the drone turned by one mouse movement (it must then stop), and the
 * station held in the hand (picture). Each step logs "[rdctest] ok / WRONG ...". The full test of 26.2 is RdcClientTest.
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
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			server = world.getServer();
			//? if >=26.2 {
			world.getConnection().waitForChunksRender();
			//?} else
			/*world.getClientLevel().waitForChunksRender();*/
			context.waitTicks(20);
			note("world ready");
			station();
			viewPhotos();
			drone();
			hold(new ItemStack(PhotoMode.EDITING_STATION));
			shot("station_in_hand");
		} catch (Throwable t) {
			note("WRONG FAILED: " + t);
			throw t;
		}
		note("done: " + (wrong == 0 ? "ALL OK" : wrong + " WRONG"));
	}

	private void station() {
		server.runCommand("execute as @p at @p run setblock ~2 ~ ~ realcamera:editing_station");
		ctx.waitTicks(5);
		server.runOnServer(s -> {
			ServerPlayer p = player(s);
			BlockPos pos = p.blockPosition().offset(2, 0, 0);
			p.openMenu(new net.minecraft.world.SimpleMenuProvider(   // as EditingStationBlock opens it
					(id, inv, pl) -> new com.itsthejimjam.realcamera.menu.EditingStationMenu(id, inv,
							net.minecraft.world.inventory.ContainerLevelAccess.create(Worlds.of(p), pos)),
					net.minecraft.network.chat.Component.translatable("container.realcamera.editing_station")));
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
		server.runOnServer(s -> player(s).closeContainer());
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(5);
	}

	private void viewPhotos() {
		ItemStack body = new ItemStack(PhotoMode.CAMERA_BODY);
		PhotoMode.setLoadout(body, List.of(new ItemStack(PhotoMode.LENS_35MM), ItemStack.EMPTY, card("a.png", "b.png")));
		hold(body);
		click(RIGHT);
		check("camera body raised", () -> PhotoModeSession.isActive());
		ctx.runOnClient(mc -> McWorld.setScreen(new com.itsthejimjam.realcamera.client.menu.CardViewScreen(Mc.screen())));
		ctx.waitTicks(20);
		check("View Photos open with the card's photos", () -> Mc.screen() instanceof com.itsthejimjam.realcamera.client.menu.CardViewScreen);
		shot("view_photos");
		ctx.runOnClient(mc -> McWorld.setScreen(null));
		ctx.waitTicks(5);
		click(RIGHT);
		check("camera body lowered", () -> !PhotoModeSession.isActive());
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
