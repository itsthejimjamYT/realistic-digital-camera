package com.itsthejimjam.realcamera.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The camera, the world and the screens as the game names them in each version. */
public final class McWorld {
	private McWorld() {
	}

	/** How dark the sky is now, 0 (day) .. 11, as the game's updateSkyBrightness counts it. Before 1.21.2 the client
	 *  world works it out only when it is made (its own sky uses another formula), so here it is worked out the same
	 *  way from the time, rain and thunder of this frame (Level.updateSkyBrightness of 1.21.1 / 1.20.1). */
	public static int skyDarken(net.minecraft.client.multiplayer.ClientLevel level) {
		//? if >=1.21.2 {
		return level.getSkyDarken();
		//?} else {
		/*double rain = 1.0 - level.getRainLevel(1.0f) * 5.0f / 16.0;
		double thunder = 1.0 - level.getThunderLevel(1.0f) * 5.0f / 16.0;
		double day = 0.5 + 2.0 * net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.cos(level.getTimeOfDay(1.0f) * 6.2831855f), -0.25, 0.25);
		return (int) ((1.0 - day * rain * thunder) * 11.0);
		*///?}
	}

	/** The game's fraction of a tick for the picture now (runs: the entity's clock is not frozen). */
	public static float partialTick(boolean runs) {
		//? if >=1.21.2 {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(runs);
		//?} else if >=1.21 {
		/*return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(runs);
		*///?} else
		/*return Minecraft.getInstance().getFrameTime();*/
	}

	/** The world an entity is in (before 1.20 a field). */
	public static Level level(Entity e) {
		//? if >=1.20 {
		return e.level();
		//?} else
		/*return e.level;*/
	}

	public static Vec3 camPos(Camera c) {
		//? if >=1.21.5 {
		return c.position();
		//?} else
		/*return c.getPosition();*/
	}

	public static float camYaw(Camera c) {
		//? if >=1.21.11 {
		return c.yRot();
		//?} else
		/*return c.getYRot();*/
	}

	public static float camPitch(Camera c) {
		//? if >=1.21.11 {
		return c.xRot();
		//?} else
		/*return c.getXRot();*/
	}

	public static org.joml.Vector3fc camForward(Camera c) {
		//? if >=1.21.11 {
		return c.forwardVector();
		//?} else if >=1.19.3 {
		/*return c.getLookVector();
		*///?} else
		/*return PmJoml.of(c.getLookVector());*/
	}

	public static org.joml.Vector3fc camUp(Camera c) {
		//? if >=1.21.11 {
		return c.upVector();
		//?} else if >=1.19.3 {
		/*return c.getUpVector();
		*///?} else
		/*return PmJoml.of(c.getUpVector());*/
	}

	public static org.joml.Vector3fc camLeft(Camera c) {
		//? if >=1.21.11 {
		return c.leftVector();
		//?} else if >=1.19.3 {
		/*return c.getLeftVector();
		*///?} else
		/*return PmJoml.of(c.getLeftVector());*/
	}

	/** Opens a screen (null: closes the one open). */
	public static void setScreen(Screen s) {
		//? if >=1.21.9 {
		Minecraft.getInstance().setScreenAndShow(s);
		//?} else
		/*Minecraft.getInstance().setScreen(s);*/
	}
}
