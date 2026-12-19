package com.itsthejimjam.realcamera;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** The world an entity is in: a method from 1.20, a field before. Safe on a server (client/McWorld is the client's). */
public final class Worlds {

	private Worlds() {
	}

	public static Level of(Entity e) {
		//? if >=1.20 {
		return e.level();
		//?} else
		/*return e.level;*/
	}
}
