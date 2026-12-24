package com.itsthejimjam.realcamera.print;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * How a print stands on top of a block: its foot within the block it is in (sixteenths), its turn (sixteenths of a circle,
 * 0 = the front to the south). It is as big as it was printed. The angles are this mod's own.
 */
public record Stand(int x, int y, int z, int turn) {

	/** Degrees of one turn, a standing sign's. */
	public static final float STEP = 22.5F;
	/** Degrees it leans back. */
	public static final float LEAN = 15.0F;

	int pack() {
		return 1 << 16 | turn << 12 | y << 8 | z << 4 | x;
	}

	static Stand unpack(int v) {
		return v == 0 ? null : new Stand(v & 15, v >> 8 & 15, v >> 4 & 15, v >> 12 & 15);
	}

	/** A place across the block in sixteenths; near the middle it is the middle. */
	static int snap(double in) {
		int s = Math.max(0, Math.min(15, (int) Math.round(in * 16.0)));
		return Math.abs(s - 8) <= 2 ? 8 : s;
	}

	/** Which way the front looks, in the game's degrees. */
	public float yaw() {
		return turn * STEP;
	}

	/** The nearest of the four directions (what the game knows a hanging thing by). */
	Direction facing() {
		return Direction.from2DDataValue((turn + 2) / 4 & 3);
	}

	Stand turned(int by) {
		return new Stand(x, y, z, turn + by & 15);
	}

	Stand rotated(Rotation by) {
		Stand s = this;
		for (int i = 0; i < by.ordinal(); i++) {   // NONE, CLOCKWISE_90, CLOCKWISE_180, COUNTERCLOCKWISE_90
			s = new Stand(Math.min(15, 16 - s.z), s.y, s.x, s.turn + 4 & 15);
		}
		return s;
	}

	private Vec3 foot(BlockPos pos) {
		return new Vec3(pos.getX() + x / 16.0, pos.getY() + y / 16.0, pos.getZ() + z / 16.0);
	}

	/** Height above its foot, leaning. */
	public float height(Print print) {
		double lean = Math.toRadians(LEAN);
		return (float) (((print == null ? 1.0F : print.paperHeight()) * Math.cos(lean) + PrintEntity.DEPTH * Math.sin(lean)));
	}

	/** Around the foot, as tall as the print. */
	AABB box(BlockPos pos, Print print) {
		Vec3 foot = foot(pos);
		double high = height(print);
		double wide = (print == null ? 1.0F : print.paperWidth()) / 2;
		double deep = high * Math.tan(Math.toRadians(LEAN)) + PrintEntity.DEPTH;
		double cos = Math.abs(Math.cos(Math.toRadians(yaw()))), sin = Math.abs(Math.sin(Math.toRadians(yaw())));
		double hx = cos * wide + sin * deep, hz = sin * wide + cos * deep;
		return new AABB(foot.x - hx, foot.y, foot.z - hz, foot.x + hx, foot.y + high, foot.z + hz);
	}

	/** Something under its foot, no block in the way of the sheet, no other print standing in the same place. */
	boolean fits(PrintEntity entity, Print print) {
		Level level = com.itsthejimjam.realcamera.Worlds.of(entity);
		Vec3 foot = foot(entity.getPos());
		if (!solid(level, foot.x, foot.y - 1 / 32.0, foot.z, true)) {
			return false;
		}
		double lean = Math.toRadians(LEAN), turned = Math.toRadians(yaw());
		double w = (print == null ? 1.0F : print.paperWidth()) - 0.0625, h = print == null ? 1.0F : print.paperHeight();
		int across = Math.max(1, (int) Math.ceil(w * 4)), up = Math.max(1, (int) Math.ceil(h * 4));
		for (int j = 0; j <= up; j++) {
			double along = 0.03125 + (h - 0.0625) * j / up;
			double back = along * Math.sin(lean);
			for (int i = 0; i <= across; i++) {
				double side = w * ((double) i / across - 0.5);
				if (solid(level, foot.x + Math.cos(turned) * side + Math.sin(turned) * back, foot.y + along * Math.cos(lean),
						foot.z + Math.sin(turned) * side - Math.cos(turned) * back, false)) {
					return false;
				}
			}
		}
		return level.getEntitiesOfClass(PrintEntity.class, new AABB(foot.x, foot.y, foot.z, foot.x, foot.y, foot.z).inflate(0.1),
				other -> other != entity && other.stand() != null && other.stand().foot(other.getPos()).distanceTo(foot) < 0.09).isEmpty();
	}

	/** Is this point in a block that things bump into (or, to stand on, in the outline of one)? */
	private static boolean solid(Level level, double x, double y, double z, boolean outline) {
		BlockPos at = new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
		return in(level, at, x, y, z, outline) || in(level, at.below(), x, y, z, outline);   // (a fence reaches into the block above)
	}

	private static boolean in(Level level, BlockPos at, double x, double y, double z, boolean outline) {
		BlockState state = level.getBlockState(at);
		VoxelShape shape = state.getCollisionShape(level, at);
		if (shape.isEmpty()) {
			return false;
		}
		return holds(shape, at, x, y, z) || outline && holds(state.getShape(level, at, CollisionContext.empty()), at, x, y, z);
	}

	private static boolean holds(VoxelShape shape, BlockPos at, double x, double y, double z) {
		for (AABB box : shape.toAabbs()) {
			if (box.contains(x - at.getX(), y - at.getY(), z - at.getZ())) {
				return true;
			}
		}
		return false;
	}
}
