package com.itsthejimjam.realcamera.client.print;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.print.Print;
import com.itsthejimjam.realcamera.print.PrintEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/** A print on the wall: a thin sheet of paper in the photo's own shape, with a white edge around the picture. */
public class PrintRenderer extends EntityRenderer<PrintEntity, PrintRenderState> {

	private static final Identifier PAPER = PhotoMode.id("textures/entity/print_paper.png");
	private static final float Z = PrintEntity.DEPTH / 2;
	/** White edge around the picture, in blocks. */
	private static final float EDGE = 0.03f;

	public PrintRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public PrintRenderState createRenderState() {
		return new PrintRenderState();
	}

	@Override
	public void extractRenderState(PrintEntity entity, PrintRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		extract(entity, state);
	}

	static void extract(PrintEntity entity, PrintRenderState state) {
		Print print = entity.print();
		state.direction = entity.getDirection();
		state.print = print;
		if (print == null) {
			return;
		}
		state.photo = PrintPhotos.texture(print.photo());
		int w = print.blocksWide();
		int h = print.blocksHigh();
		if (state.light.length != w * h) {
			state.light = new int[w * h];
		}
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				// the model's x runs to the viewer's left
				Direction left = state.direction.getClockWise();
				float along = i - w / 2.0f + 0.5f;
				BlockPos at = new BlockPos(Mth.floor(entity.getX() + left.getStepX() * along),
						Mth.floor(entity.getY() + j - h / 2.0f + 0.5f),
						Mth.floor(entity.getZ() + left.getStepZ() * along));
				state.light[i + j * w] = LightCoordsUtil.getLightCoords(entity.level(), at);
			}
		}
	}

	@Override
	public void submit(PrintRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		draw(state, pose, out);
		super.submit(state, pose, out, camera);
	}

	static void draw(PrintRenderState state, PoseStack pose, SubmitNodeCollector out) {
		Print print = state.print;
		if (print == null) {
			return;
		}
		float x = print.paperWidth() / 2;
		float y = print.paperHeight() / 2;
		float px = x - EDGE;
		float py = y - EDGE;
		boolean shown = state.photo != null;
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(180 - state.direction.get2DDataValue() * 90));
		out.submitCustomGeometry(pose, type(state, PAPER), (p, b) -> {
			if (shown) {
				front(p, b, state, -x, -y, x, -py);
				front(p, b, state, -x, py, x, y);
				front(p, b, state, -x, -py, -px, py);
				front(p, b, state, px, -py, x, py);
			} else {
				front(p, b, state, -x, -y, x, y);
			}
			rim(p, b, state, x, y);
		});
		if (shown) {
			out.submitCustomGeometry(pose, type(state, state.photo),
					(p, b) -> front(p, b, state, -px, -py, px, py));
		}
		pose.popPose();
	}

	private static RenderType type(PrintRenderState state, Identifier texture) {
		return state.tint == -1 ? RenderTypes.entitySolidZOffsetForward(texture) : RenderTypes.entityTranslucent(texture);
	}

	/** A rectangle facing the viewer, cut along the blocks so each part gets its own block's light. */
	private static void front(PoseStack.Pose pose, VertexConsumer b, PrintRenderState s, float x0, float y0, float x1, float y1) {
		int w = s.print.blocksWide();
		int h = s.print.blocksHigh();
		for (int j = 0; j < h; j++) {
			float lo = Math.max(y0, j - h / 2.0f);
			float hi = Math.min(y1, j + 1 - h / 2.0f);
			for (int i = 0; i < w && hi > lo; i++) {
				float r = Math.max(x0, i - w / 2.0f);
				float l = Math.min(x1, i + 1 - w / 2.0f);
				if (l <= r) {
					continue;
				}
				int light = s.light[i + j * w];
				float ul = (x1 - l) / (x1 - x0);
				float ur = (x1 - r) / (x1 - x0);
				float vLo = (y1 - lo) / (y1 - y0);
				float vHi = (y1 - hi) / (y1 - y0);
				vertex(pose, b, l, lo, -Z, ul, vLo, 0, 0, -1, light, s.tint);
				vertex(pose, b, r, lo, -Z, ur, vLo, 0, 0, -1, light, s.tint);
				vertex(pose, b, r, hi, -Z, ur, vHi, 0, 0, -1, light, s.tint);
				vertex(pose, b, l, hi, -Z, ul, vHi, 0, 0, -1, light, s.tint);
			}
		}
	}

	/** The four thin sides. The back lies on the wall and is never seen. */
	private static void rim(PoseStack.Pose pose, VertexConsumer b, PrintRenderState s, float x, float y) {
		int light = s.light[s.light.length / 2];
		vertex(pose, b, x, y, -Z, 0, 0, 0, 1, 0, light, s.tint);
		vertex(pose, b, -x, y, -Z, 1, 0, 0, 1, 0, light, s.tint);
		vertex(pose, b, -x, y, Z, 1, 1, 0, 1, 0, light, s.tint);
		vertex(pose, b, x, y, Z, 0, 1, 0, 1, 0, light, s.tint);
		vertex(pose, b, x, -y, Z, 0, 0, 0, -1, 0, light, s.tint);
		vertex(pose, b, -x, -y, Z, 1, 0, 0, -1, 0, light, s.tint);
		vertex(pose, b, -x, -y, -Z, 1, 1, 0, -1, 0, light, s.tint);
		vertex(pose, b, x, -y, -Z, 0, 1, 0, -1, 0, light, s.tint);
		vertex(pose, b, x, y, Z, 1, 0, 1, 0, 0, light, s.tint);
		vertex(pose, b, x, -y, Z, 1, 1, 1, 0, 0, light, s.tint);
		vertex(pose, b, x, -y, -Z, 0, 1, 1, 0, 0, light, s.tint);
		vertex(pose, b, x, y, -Z, 0, 0, 1, 0, 0, light, s.tint);
		vertex(pose, b, -x, y, -Z, 1, 0, -1, 0, 0, light, s.tint);
		vertex(pose, b, -x, -y, -Z, 1, 1, -1, 0, 0, light, s.tint);
		vertex(pose, b, -x, -y, Z, 0, 1, -1, 0, 0, light, s.tint);
		vertex(pose, b, -x, y, Z, 0, 0, -1, 0, 0, light, s.tint);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer b, float x, float y, float z, float u, float v,
			int nx, int ny, int nz, int light, int tint) {
		b.addVertex(pose, x, y, z).setColor(tint).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
				.setNormal(pose, nx, ny, nz);
	}
}
