package com.itsthejimjam.realcamera.legacy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A Studio item before 1.19.4, which has no display entities: an item entity of the client's world only (never sent to
 * the server, never ticked: no bobbing, spinning, falling or pickup), drawn by PropItemMixin the way 1.19.4 .. 1.20.1's
 * DisplayRenderer draws an item display with Studio's transformation: turn (yaw, pitch, roll), size, a half turn about
 * up, then the item's own "none" transform. Like a display it has no shadow (invisible: the game draws shadows only of
 * visible entities), is not frustum-culled and is drawn up to 64 blocks away (Display.shouldRenderAtSqrDistance with
 * its default view range 1). Built only before 1.19.4 (excluded in the four build files).
 */
public final class PropItem extends ItemEntity {
	private float yaw, pitch, roll, size = 1.0f;

	public PropItem(Level level, ItemStack stack) {
		super(EntityType.ITEM, level);
		setItem(stack);
		setInvisible(true);
		setNoGravity(true);
		noCulling = true;
	}

	public void pose(float yaw, float pitch, float roll, float size) {
		this.yaw = yaw;
		this.pitch = pitch;
		this.roll = roll;
		this.size = size;
	}

	@Override
	public void tick() {
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double d) {
		double r = 64.0 * getViewScale();
		return d < r * r;
	}

	/** From ItemEntityRenderer.render, with the pose stack at the entity's place. */
	public void draw(PoseStack pose, MultiBufferSource buffers, int light) {
		pose.pushPose();
		pose.mulPose(Vector3f.YP.rotationDegrees(180.0f - yaw));
		pose.mulPose(Vector3f.XP.rotationDegrees(pitch));
		pose.mulPose(Vector3f.ZP.rotationDegrees(roll));
		pose.scale(size, size, size);
		pose.mulPose(Vector3f.YP.rotationDegrees(180.0f));
		Minecraft.getInstance().getItemRenderer().renderStatic(getItem(), ItemTransforms.TransformType.NONE, light,
				OverlayTexture.NO_OVERLAY, pose, buffers, getId());
		pose.popPose();
	}
}
