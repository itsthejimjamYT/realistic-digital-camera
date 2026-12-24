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
//? if >=1.21.4 {
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
//?}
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
	//? if >=1.21.4 {
	private final ItemModelResolver itemModels;
	private final ItemStackRenderState camera = new ItemStackRenderState();
	//?} else
	/^private final net.minecraft.client.renderer.entity.ItemRenderer itemRenderer;^/
	//? if <1.21.5
	/^private static final java.util.Map<net.minecraft.client.resources.model.BakedModel, AABB> BOUNDS = new java.util.WeakHashMap<>();^/

	public OldTripodRenderer(BlockEntityRendererProvider.Context ctx) {
		this.blockRenderer = ctx.getBlockRenderDispatcher();
		//? if >=1.21.4 {
		this.itemModels = ctx.getItemModelResolver();
		//?} else
		/^this.itemRenderer = net.minecraft.client.Minecraft.getInstance().getItemRenderer();^/
	}

	@Override
	//? if >=1.21.5 {
	public void render(TripodBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, int overlay,
			net.minecraft.world.phys.Vec3 cameraPos) {
	//?} else
	/^public void render(TripodBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {^/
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
		//? if >=1.21.5 {
		net.minecraft.client.renderer.block.ModelBlockRenderer.renderModel(pose.last(),
				buffer.getBuffer(ItemBlockRenderTypes.getRenderType(stand)), blockRenderer.getBlockModel(stand), 1.0f, 1.0f, 1.0f,
				light, overlay);
		//?} else if >=1.21.4 {
		/^blockRenderer.getModelRenderer().renderModel(pose.last(), buffer.getBuffer(ItemBlockRenderTypes.getRenderType(stand)), stand,
				blockRenderer.getBlockModel(stand), 1.0f, 1.0f, 1.0f, light, overlay);
		^///?} else {
		/^blockRenderer.getModelRenderer().renderModel(pose.last(), buffer.getBuffer(ItemBlockRenderTypes.getRenderType(stand, false)), stand,
				blockRenderer.getBlockModel(stand), 1.0f, 1.0f, 1.0f, light, overlay);
		^///?}
		pose.popPose();

		ItemStack cam = be.getCamera();
		if (!be.getBlockState().getValue(TripodBlock.MOUNTED) || cam.isEmpty() || level == null) {
			return;
		}
		boolean footLens = TripodBlock.barrelFor(cam) == TripodBlock.Barrel.WHITE;
		int seed = be.getBlockPos().hashCode();
		//? if >=1.21.5 {
		itemModels.updateForTopItem(camera, cam, ItemDisplayContext.NONE, level, null, seed);
		AABB bb = camera.getModelBoundingBox();
		//?} else if >=1.21.4 {
		/^itemModels.updateForTopItem(camera, cam, ItemDisplayContext.NONE, false, level, null, seed);
		AABB bb = bounds(firstModel(camera));
		^///?} else
		/^AABB bb = bounds(itemRenderer.getModel(cam, level, null, seed));^/

		pose.pushPose();
		pose.translate(0.5, PLATE_TOP, 0.5);
		pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
		pose.scale(CAM_SCALE, CAM_SCALE, CAM_SCALE);
		pose.translate(0.0, -bb.minY, 0.0);   // lowest point (body base, or the lens' own foot) on the plate
		if (footLens) {
			// the lens' tripod collar (about half way along the model) over the plate; the body hangs off the back
			pose.translate(0.0, 0.0, -(bb.minZ + (bb.maxZ - bb.minZ) * 0.5));
		}
		//? if >=1.21.4 {
		camera.render(pose, buffer, light, overlay);
		//?} else if >=1.19.4 {
		/^itemRenderer.renderStatic(cam, ItemDisplayContext.NONE, light, overlay, pose, buffer, level, seed);
		^///?} else
		/^itemRenderer.renderStatic(cam, ItemDisplayContext.NONE, light, overlay, pose, buffer, seed);^/
		pose.popPose();
	}

	//? if <1.21.5 {
	/^// The model's bounds in the space the item is drawn in for ItemDisplayContext.NONE: raw quad positions shifted by its
	// -0.5 centring (the 1.21.1 port's way; the game has getModelBoundingBox() from 1.21.5).
	private static AABB bounds(net.minecraft.client.resources.model.BakedModel model) {
		if (model == null) {
			return new AABB(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5);
		}
		return BOUNDS.computeIfAbsent(model, m -> {
			double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE;
			double x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
			net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(42L);
			Direction[] sides = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
			for (Direction side : sides) {
				for (net.minecraft.client.renderer.block.model.BakedQuad quad : m.getQuads(null, side, random)) {
					int[] v = quad.getVertices();
					int stride = v.length / 4;
					for (int i = 0; i < 4; i++) {
						float x = Float.intBitsToFloat(v[i * stride]);
						float y = Float.intBitsToFloat(v[i * stride + 1]);
						float z = Float.intBitsToFloat(v[i * stride + 2]);
						x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
						x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
					}
				}
			}
			if (x0 > x1) {
				return new AABB(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5);
			}
			return new AABB(x0 - 0.5, y0 - 0.5, z0 - 0.5, x1 - 0.5, y1 - 0.5, z1 - 0.5);
		});
	}
	^///?}

	//? if >=1.21.4 && <1.21.5 {
	/^// 1.21.4: the first layer's baked model of an item's render state
	private static net.minecraft.client.resources.model.BakedModel firstModel(net.minecraft.client.renderer.item.ItemStackRenderState state) {
		var a = (com.itsthejimjam.realcamera.client.mixin.ItemLayersAccessor) state;
		return a.realcamera$count() > 0 ? ((com.itsthejimjam.realcamera.client.mixin.ItemLayerAccessor) a.realcamera$layers()[0]).realcamera$model() : null;
	}
	^///?}
}
*///?}
