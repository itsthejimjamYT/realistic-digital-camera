package com.itsthejimjam.realcamera.client;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A detached, free-flying camera used during photo mode. It is never added to the world;
 * {@link PhotoModeSession} drives it by hand once per client tick. Subclassing
 * {@link AbstractClientPlayer} gives it a body the vanilla camera code already knows how
 * to follow, so the real player can be left untouched while it flies.
 */
public class FreeCameraEntity extends AbstractClientPlayer {
	private static final double DIAGONAL = Mth.sin((float) Math.toRadians(45.0));

	/** Reads the real keyboard so WASD / space / shift move the camera. */
	public net.minecraft.client.player.ClientInput input;

	/** Fixed negative id so it never collides with real (positive) entity ids. */
	private static final int CAMERA_ENTITY_ID = -8266;

	public FreeCameraEntity(ClientLevel level) {
		// (1.19 - 1.19.2 take the player's chat key too: none here)
		//? if >=1.19.3 || <1.19 {
		super(level, new GameProfile(UUID.randomUUID(), "PhotoModeCamera"));
		//?} else
		/*super(level, new GameProfile(UUID.randomUUID(), "PhotoModeCamera"), null);*/
		this.setId(CAMERA_ENTITY_ID);
		this.input = new KeyboardInput(Minecraft.getInstance().options);
		// Collide with the world (the drone must not fly through terrain) but no gravity —
		// it hovers. The SWIMMING pose gives it a small ~0.6 box so it fits tight spots.
		this.noPhysics = false;
		this.setNoGravity(true);
		this.setInvisible(true);
		this.setSilent(true);
		this.getAbilities().flying = true;
		this.setPose(Pose.SWIMMING);
	}

	/** Place the camera where the player is looking from, as the starting shot. */
	public void copyFrom(Entity entity) {
		this.snapTo(entity.getX(), entity.getEyeY(), entity.getZ(), entity.getYRot(), entity.getXRot());
		this.setYRot(entity.getYRot());
		this.setXRot(entity.getXRot());
		syncOld();
	}

	/** Snap to an explicit position + rotation without an interpolation jump. */
	public void placeAt(double x, double y, double z, float yaw, float pitch) {
		this.snapTo(x, y, z, yaw, pitch);
		this.setYRot(yaw);
		this.setXRot(pitch);
		syncOld();
	}

	/** Called once per client tick while photo mode is active. Speeds are blocks/tick. */
	public void driveTick(double horizontalSpeed, double verticalSpeed) {
		//? if >=1.21.2 {
		this.input.tick();
		var keys = this.input.keyPresses;
		boolean sprintKey = keys.sprint(), forwardKey = keys.forward(), backwardKey = keys.backward(), rightKey = keys.right(),
				leftKey = keys.left(), jumpKey = keys.jump(), shiftKey = keys.shift();
		//?} else {
		/*//? if >=1.19 {
		/^this.input.tick(false, 0.0f);   // (not sneaking: no slow-down)
		^///?} else
		this.input.tick(false);
		boolean sprintKey = net.minecraft.client.Minecraft.getInstance().options.keySprint.isDown(), forwardKey = input.up,
				backwardKey = input.down, rightKey = input.right, leftKey = input.left, jumpKey = input.jumping,
				shiftKey = input.shiftKeyDown;
		*///?}
		syncOld();

		float yaw = this.getYRot();
		Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
		Vec3 side = Vec3.directionFromRotation(0.0F, yaw + 90.0F);

		double vx = 0.0, vy = 0.0, vz = 0.0;
		double h = horizontalSpeed * (sprintKey ? 2.0 : 1.0);
		boolean straight = false, strafing = false;

		if (forwardKey)  { vx += forward.x * h; vz += forward.z * h; straight = true; }
		if (backwardKey) { vx -= forward.x * h; vz -= forward.z * h; straight = true; }
		if (rightKey)    { vx += side.x * h;    vz += side.z * h;    strafing = true; }
		if (leftKey)     { vx -= side.x * h;    vz -= side.z * h;    strafing = true; }
		if (straight && strafing) { vx *= DIAGONAL; vz *= DIAGONAL; }
		if (jumpKey)  { vy += verticalSpeed; }
		if (shiftKey) { vy -= verticalSpeed; }

		// move() clips the motion against world block collision so the drone stops at
		// terrain instead of passing through it.
		this.driving = true;
		try {
			this.move(MoverType.SELF, new Vec3(vx, vy, vz));
		} finally {
			this.driving = false;
		}
		this.setDeltaMovement(Vec3.ZERO);
	}

	// The game asks which side may move an entity (26.3 on stops a development run over it). The drone is moved here, by its
	// pilot's own game; for everything else it stays what it was: another player as far as the game knows.
	private boolean driving;

	//? if >=1.21.5 {
	@Override
	protected boolean isLocalClientAuthoritative() {
		return driving || super.isLocalClientAuthoritative();
	}
	//?}

	private void syncOld() {
		this.xOld = this.xo = this.getX();
		this.yOld = this.yo = this.getY();
		this.zOld = this.zo = this.getZ();
		this.xRotO = this.getXRot();
		this.yRotO = this.getYRot();
	}

	@Override
	public float getViewXRot(float partialTick) {
		return this.getXRot();
	}

	@Override
	public float getViewYRot(float partialTick) {
		return this.getYRot();
	}

	@Override
	public boolean isInWater() {
		return false;
	}

	@Override
	public boolean onClimbable() {
		return false;
	}

	@Override
	//? if >=26.4 {
	/*protected void checkFallDamage(boolean onGround, BlockState landedState, BlockPos landedPos) {
	*///?} else
	protected void checkFallDamage(double heightDifference, boolean onGround, BlockState landedState, BlockPos landedPos) {
		// no-op: the camera never falls
	}
}
