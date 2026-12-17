package com.itsthejimjam.realcamera.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3fc;

/** The camera of the frame being drawn: world point to menu units and back, and ray casts. */
public final class View {
	private View() {
	}

	public static boolean ok;
	public static double px, py, pz;
	public static float fx, fy, fz;   // forward
	public static float ux, uy, uz;   // up
	public static float rx, ry, rz;   // right
	public static float tanX = 1.0f;
	public static float tanY = 1.0f;
	/** Off-centre projection (shift lens, a tile): the picture's centre in NDC of the centred one; 0 = centred. */
	public static float cx, cy;

	public static void update() {
		Minecraft mc = Minecraft.getInstance();
		Camera cam = Mc.camera();
		ok = false;
		if (cam == null || !cam.isInitialized() || mc.level == null) {
			return;
		}
		Matrix4f proj = Mc.projection();
		float tx = 1.0f / Math.abs(proj.m00());
		float ty = 1.0f / Math.abs(proj.m11());
		if (!Float.isFinite(tx) || !Float.isFinite(ty) || Math.abs(proj.m23() + 1.0f) > 1e-4f) {
			return;
		}
		tanX = tx;
		tanY = ty;
		// NDC x = m00 * (x / -z) - m20, so the ray through NDC n has tangent (n + m20) / m00
		cx = proj.m20();
		cy = proj.m21();
		Vec3 p = McWorld.camPos(cam);
		px = p.x;
		py = p.y;
		pz = p.z;
		Vector3fc f = McWorld.camForward(cam);
		Vector3fc u = McWorld.camUp(cam);
		Vector3fc l = McWorld.camLeft(cam);
		fx = f.x();
		fy = f.y();
		fz = f.z();
		ux = u.x();
		uy = u.y();
		uz = u.z();
		rx = -l.x();
		ry = -l.y();
		rz = -l.z();
		ok = true;
	}

	/** World point -> {x, y in menu units, distance ahead}; null when behind the camera. */
	public static float[] project(double x, double y, double z) {
		if (!ok) {
			return null;
		}
		float dx = (float) (x - px);
		float dy = (float) (y - py);
		float dz = (float) (z - pz);
		float vz = dx * fx + dy * fy + dz * fz;
		if (vz < 0.05f) {
			return null;
		}
		float vx = dx * rx + dy * ry + dz * rz;
		float vy = dx * ux + dy * uy + dz * uz;
		return new float[] {((vx / (vz * tanX) - cx) * 0.5f + 0.5f) * Ui.w(), (0.5f - (vy / (vz * tanY) - cy) * 0.5f) * Ui.h(),
				vz};
	}

	/** Direction (not normalised: 1 ahead) of the ray through a point of the picture. */
	public static double[] ray(float sx, float sy) {
		float nx = sx / Ui.w() * 2.0f - 1.0f;
		float ny = 1.0f - sy / Ui.h() * 2.0f;
		float a = (nx + cx) * tanX;
		float b = (ny + cy) * tanY;
		return new double[] {fx + rx * a + ux * b, fy + ry * a + uy * b, fz + rz * a + uz * b};
	}

	/** Where the ray through a picture point meets the plane facing the camera through a point. */
	public static double[] onPlane(float sx, float sy, double x, double y, double z) {
		double[] d = ray(sx, sy);
		double depth = (x - px) * fx + (y - py) * fy + (z - pz) * fz;
		return new double[] {px + d[0] * depth, py + d[1] * depth, pz + d[2] * depth};
	}

	/** Distance of a world point in front of the camera (not along the ray). */
	public static float depthOf(double x, double y, double z) {
		update();
		return ok ? (float) ((x - px) * fx + (y - py) * fy + (z - pz) * fz) : 0.0f;
	}

	/** First block or entity along the ray through a picture point: {x, y, z, distance}; null = nothing. */
	public static double[] hit(float sx, float sy, double reach) {
		Minecraft mc = Minecraft.getInstance();
		if (!ok || mc.level == null || mc.player == null) {
			return null;
		}
		double[] d = ray(sx, sy);
		double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
		Vec3 from = new Vec3(px, py, pz);
		Vec3 to = new Vec3(px + d[0] / len * reach, py + d[1] / len * reach, pz + d[2] / len * reach);
		double best = Double.MAX_VALUE;
		Vec3 bestP = null;
		HitResult hr = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
				mc.player));
		if (hr != null && hr.getType() != HitResult.Type.MISS) {
			bestP = hr.getLocation();
			best = bestP.distanceTo(from);
		}
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.getBoundingBox().contains(from)) {
				continue;   // whoever holds the camera
			}
			var o = e.getBoundingBox().clip(from, to);
			if (o.isPresent()) {
				double dd = o.get().distanceTo(from);
				if (dd < best && dd > 0.3) {
					best = dd;
					bestP = o.get();
				}
			}
		}
		return bestP == null ? null : new double[] {bestP.x, bestP.y, bestP.z, best};
	}
}
