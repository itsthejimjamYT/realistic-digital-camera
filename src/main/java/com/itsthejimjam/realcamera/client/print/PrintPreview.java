package com.itsthejimjam.realcamera.client.print;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.print.Print;
import com.itsthejimjam.realcamera.print.PrintEntity;
import com.itsthejimjam.realcamera.print.PrintItem;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** With a print in the hand: a see-through copy of it where a right-click would hang or stand it, red where there is no room. */
public final class PrintPreview {

	private static final int FITS = 0xB4FFFFFF, NO_ROOM = 0xB4FF5050;

	private static final PrintRenderState STATE = new PrintRenderState();
	/** The print as it would hang; never added to the world. */
	private static PrintEntity ghost;
	private static Print shown;
	private static BlockPos at;
	private static Direction facing;
	private static long checked;
	private static boolean fits;

	private PrintPreview() {
	}

	public static void draw(PoseStack pose, SubmitNodeCollector out, Vec3 eye) {
		if (!aim()) {
			ghost = null;
			return;
		}
		PrintRenderer.extract(ghost, STATE);
		STATE.tint = fits ? FITS : NO_ROOM;
		pose.pushPose();
		pose.translate(ghost.getX() - eye.x, ghost.getY() - eye.y, ghost.getZ() - eye.z);
		PrintRenderer.draw(STATE, pose, out);
		pose.popPose();
	}

	/** Bring the ghost to where the player points; false when there is nothing to show. */
	private static boolean aim() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null || mc.player.isSpectator() || FilterSession.isActive()
				|| !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
				|| hit.getDirection() == Direction.DOWN) {
			return false;
		}
		ItemStack held = mc.player.getMainHandItem();
		if (!(held.getItem() instanceof PrintItem)) {
			held = mc.player.getOffhandItem();
		}
		Print print = com.itsthejimjam.realcamera.Comp.get(held, PhotoMode.PRINT);
		if (print == null) {
			return false;
		}
		PrintEntity next = PrintEntity.at(mc.level, hit.getBlockPos(), hit.getDirection(), hit.getLocation(), mc.player.getYRot(),
				com.itsthejimjam.realcamera.Comp.one(held));
		BlockPos pos = next.getPos();
		long now = mc.level.getGameTime();
		if (ghost == null || com.itsthejimjam.realcamera.Worlds.of(ghost) != mc.level || !print.equals(shown) || !pos.equals(at) || hit.getDirection() != facing
				|| !java.util.Objects.equals(next.stand(), ghost.stand())) {
			ghost = next;
			shown = print;
			at = pos;
			facing = hit.getDirection();
			checked = now - 1;
		}
		if (checked != now) {   // the wall or the prints on it may have changed
			checked = now;
			fits = ghost.survives();
		}
		return true;
	}

	/** For the game test: null = none shown, else whether it fits. */
	public static Boolean testShown() {
		return ghost == null ? null : fits;
	}
}
