package com.itsthejimjam.realcamera.client;

//? if <1.21.9 {
/*import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.block.TripodBlock;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/^*
 * The tripod before 1.21.9, when block entities draw straight into the buffer source each frame (no render states or submit
 * queue): the same stand and camera as {@link TripodBlockEntityRenderer}, from the 1.21.1 port of this mod. The tripod is
 * {@code RenderShape.INVISIBLE} to the chunk mesher, so this draws it every frame, and nothing while shooting from it.
 ^/
public class OldTripodRenderer implements BlockEntityRenderer<TripodBlockEntity> {

	/^* Top of the stand's mount plate, in blocks (matches the generated model: y23.6 / 16). ^/
	private static final float PLATE_TOP = 23.6f / 16.0f;
	private static final float CAM_SCALE = 0.5f;

	private final BlockRenderDispatcher blockRenderer;
	private final ItemModelResolver itemModels;
	private final ItemStackRenderState camera = new ItemStackRenderState();

	public OldTripodRenderer(BlockEntityRendererProvider.Context ctx) {
		this.blockRenderer = ctx.getBlockRenderDispatcher();
		this.itemModels = ctx.getItemModelResolver();
	}

	@Override
	public void render(TripodBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, int overlay,
			net.minecraft.world.phys.Vec3 cameraPos) {
		if (PhotoModeSession.shootingFromTripod()) {
			return;
		}
		Direction facing = be.getBlockState().getValue(TripodBlock.FACING);
		Level level = be.getLevel();

		// Turn the stand 45deg about its centre so the three legs splay toward the block's corners.
		pose.pushPose();
		pose.translate(0.5, 0.0, 0.5);
		pose.mulPose(Axis.YP.rotationDegrees(45.0f));
		pose.translate(-0.5, 0.0, -0.5);
		// straight to the model renderer: renderSingleBlock() skips RenderShape.INVISIBLE blocks, which the tripod is
		BlockState stand = PhotoMode.TRIPOD.defaultBlockState();
		net.minecraft.client.renderer.block.ModelBlockRenderer.renderModel(pose.last(),
				buffer.getBuffer(ItemBlockRenderTypes.getRenderType(stand)), blockRenderer.getBlockModel(stand), 1.0f, 1.0f, 1.0f,
				light, overlay);
		pose.popPose();

		ItemStack cam = be.getCamera();
		if (!be.getBlockState().getValue(TripodBlock.MOUNTED) || cam.isEmpty() || level == null) {
			return;
		}
		boolean footLens = TripodBlock.barrelFor(cam) == TripodBlock.Barrel.WHITE;
		itemModels.updateForTopItem(camera, cam, ItemDisplayContext.NONE, level, null, be.getBlockPos().hashCode());

		pose.pushPose();
		pose.translate(0.5, PLATE_TOP, 0.5);
		pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
		pose.scale(CAM_SCALE, CAM_SCALE, CAM_SCALE);
		AABB bb = camera.getModelBoundingBox();
		pose.translate(0.0, -bb.minY, 0.0);   // lowest point (body base, or the lens' own foot) on the plate
		if (footLens) {
			// the lens' tripod collar (about half way along the model) over the plate; the body hangs off the back
			pose.translate(0.0, 0.0, -(bb.minZ + (bb.maxZ - bb.minZ) * 0.5));
		}
		camera.render(pose, buffer, light, overlay);
		pose.popPose();
	}
}
*///?}
