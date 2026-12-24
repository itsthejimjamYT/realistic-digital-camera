package com.itsthejimjam.realcamera.client;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/**
 * Freeze Time (single player: the server's tick manager holds everything but the player), and turning the view with
 * the right button while the menu is open.
 */
public final class Freeze {
	private static boolean worldFrozen = false;

	/** The menu is open and its left button is down (a slider is being dragged): the wheel and looking wait. */
	public static boolean menuLeftHeld;

	private Freeze() {
	}

	/** Only a single-player world can be held. */
	public static boolean canFreeze() {
		return Minecraft.getInstance().getSingleplayerServer() != null;
	}

	public static boolean worldFrozen() {
		return worldFrozen;
	}

	public static void setWorldFrozen(boolean frozen) {
		worldFrozen = frozen && canFreeze();
		serverFrozen(worldFrozen);
	}

	/** The server's clock alone, the player's own Freeze Time choice kept: a photo holds the world while it is taken. */
	public static void serverFrozen(boolean frozen) {
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null) {
			server.execute(() -> server.tickRateManager().setFrozen(frozen));
		}
		//? if <1.20.3 {
		/*else {
			PmTickRate.forget();   // ours, not the server's: it would hold the next world
		}
		*///?}
	}

	/** The player's own /tick freeze, found when a photo began: it stays after the photo. Server thread only. */
	private static boolean frozenBefore;
	/** From the press until the server has let go again. */
	private static volatile int holding;

	/** The player's own /tick freeze is on (not Freeze Time, not a photo that is just done). */
	static boolean frozenByPlayer() {
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		return server != null && !worldFrozen && (holding > 0 ? frozenBefore : server.tickRateManager().isFrozen());
	}

	/** Hold the world for a photo. */
	static void holdForShot() {
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		boolean ours = worldFrozen;
		if (server != null) {
			holding++;
			server.execute(() -> {
				frozenBefore = !ours && server.tickRateManager().isFrozen();
				server.tickRateManager().setFrozen(true);
			});
		}
	}

	/** The photo is done or dropped: as it was, or as Freeze Time says. */
	static void releaseAfterShot() {
		MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
		boolean ours = worldFrozen;
		if (server != null) {
			server.execute(() -> {
				server.tickRateManager().setFrozen(ours || frozenBefore);
				Minecraft.getInstance().execute(() -> holding = Math.max(0, holding - 1));
			});
		} else {
			holding = 0;
			serverFrozen(false);
		}
	}

	/** Turns the player's view (or the drone's: {@code PlayerFreezeMixin} passes it on), slower when zoomed in. */
	public static void look(double dYaw, double dPitch) {
		var player = Minecraft.getInstance().player;
		if (player == null || PhotoCapture.wantsBigFrame()) {
			return;
		}
		double k = FilterSession.lookZoomFactor();
		player.turn(dYaw * k, dPitch * k);
	}
}
