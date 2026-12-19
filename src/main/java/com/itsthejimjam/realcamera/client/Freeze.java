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
