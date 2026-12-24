package com.itsthejimjam.realcamera.legacy;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Minecraft before 1.20.3 has no tick rate manager (the /tick command): this is its part photo mode uses. One for the
 * single-player server and one for this client, set as the game's are: what the server is set to reaches the client
 * (the game sends it in a packet). Mixins make the game follow it (mixin/LegacyTick*.java).
 */
public final class TickRateManager {
	public static final TickRateManager SERVER = new TickRateManager(true);
	public static final TickRateManager CLIENT = new TickRateManager(false);

	private final boolean server;
	private volatile float tickrate = 20.0f;
	private volatile boolean frozen;
	private volatile int frozenTicksToRun;
	/** As the game's TickRateManager.runGameElements: decided once a tick in tick(), so a step runs one whole tick. */
	private volatile boolean runGameElements = true;

	/** The world is gone: the next one starts at the normal speed (these two are not made anew with a server, as the game's are). */
	public static void forget() {
		for (TickRateManager m : new TickRateManager[] {SERVER, CLIENT}) {
			m.tickrate = 20.0f;
			m.frozen = false;
			m.frozenTicksToRun = 0;
			m.runGameElements = true;
		}
	}

	private TickRateManager(boolean server) {
		this.server = server;
	}

	/** The manager of a server, a server level or a client level. */
	public static TickRateManager of(Object owner) {
		if (owner instanceof net.minecraft.server.MinecraftServer || owner instanceof net.minecraft.server.level.ServerLevel) {
			return SERVER;
		}
		return CLIENT;
	}

	public float tickrate() {
		return tickrate;
	}

	public void setTickRate(float rate) {
		tickrate = Math.max(rate, 1.0f);
		if (server) {
			CLIENT.tickrate = tickrate;
		}
	}

	public boolean isFrozen() {
		return frozen;
	}

	public void setFrozen(boolean f) {
		frozen = f;
		if (server) {
			CLIENT.frozen = f;
		}
	}

	public boolean stepGameIfPaused(int ticks) {
		if (!frozen) {
			return false;
		}
		frozenTicksToRun += ticks;
		if (server) {
			CLIENT.frozenTicksToRun += ticks;
		}
		return true;
	}

	/** As the game's: ticks a frozen world is still to run (realcamera's long exposure steps it). */
	public int frozenTicksToRun() {
		return frozenTicksToRun;
	}

	public void setFrozenTicksToRun(int ticks) {
		frozenTicksToRun = ticks;
		if (server) {
			CLIENT.frozenTicksToRun = ticks;
		}
	}

	public boolean runsNormally() {
		return runGameElements;
	}

	/** As the game's: players (and what carries them) keep moving in a frozen world. */
	public boolean isEntityFrozen(Entity e) {
		for (Entity p : e.getIndirectPassengers()) {
			if (p instanceof Player) {
				return false;
			}
		}
		return !runsNormally() && !(e instanceof Player);
	}

	/** Once a tick, before the world ticks (as the game's: Minecraft.tick, MinecraftServer.tickServer): whether this tick
	 * runs, and a step asked for is used up. */
	public void tick() {
		runGameElements = !frozen || frozenTicksToRun > 0;
		if (frozenTicksToRun > 0) {
			frozenTicksToRun--;
		}
	}

	/** Milliseconds a tick takes. */
	public long millisPerTick() {
		return (long) Math.max(1.0, 1000.0 / tickrate);
	}
}
