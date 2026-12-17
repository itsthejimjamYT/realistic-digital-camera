package com.itsthejimjam.realcamera.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Anything focus can stay on: a live creature or player of the game. Focus Follows Target holds it as a plain Object. */
final class Focusable {
	private Focusable() {
	}

	/** Where to focus for it now (world: its eyes), or null when it is gone. */
	static double[] placeOf(Object o) {
		if (!(o instanceof Entity e)) {
			return null;
		}
		var self = Minecraft.getInstance().player;
		if (e != self && self != null && e.getUUID().equals(self.getUUID())) {
			e = self;   // you, after a respawn
		}
		if (e.isRemoved() || McWorld.level(e) != Minecraft.getInstance().level) {
			return null;
		}
		Vec3 p = e.getEyePosition(McWorld.partialTick(
				!McWorld.level(e).tickRateManager().isEntityFrozen(e)));
		return new double[] {p.x, p.y, p.z};
	}

	static String nameOf(Object o) {
		return o instanceof Entity e ? e.getName().getString() : "";
	}

	/** Your own character's head (the drone can look back at you). */
	static double[] ownHead() {
		var p = Minecraft.getInstance().player;
		return p == null ? null : new double[] {p.getX(), p.getEyeY(), p.getZ()};
	}

	/** The live creature or player the + mark is on; null = none. */
	static Object atMark() {
		View.update();
		Minecraft mc = Minecraft.getInstance();
		if (!View.ok || mc.level == null) {
			return null;
		}
		float sx = FilterSession.getFocusU() * Ui.w(), sy = (1.0f - FilterSession.getFocusV()) * Ui.h();
		double[] hit = View.hit(sx, sy, 250.0);
		if (hit == null) {
			return null;
		}
		double[] d = View.ray(sx, sy);
		double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
		Vec3 from = new Vec3(View.px, View.py, View.pz);
		Vec3 to = from.add(d[0] / len * 250.0, d[1] / len * 250.0, d[2] / len * 250.0);
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity) || e.getBoundingBox().contains(from)) {
				continue;
			}
			var o = e.getBoundingBox().clip(from, to);
			if (o.isPresent() && Math.abs(o.get().distanceTo(from) - hit[3]) < 1e-3) {
				return e;
			}
		}
		return null;
	}
}
