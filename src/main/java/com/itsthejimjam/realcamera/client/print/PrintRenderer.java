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
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?} else
/*import net.minecraft.client.renderer.RenderType;*/
//? if >=1.21.9
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
//? if >=26.2
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/** A print on the wall: a thin sheet in the photo's own shape, with a border in its dye's colour or a frame of its block around the picture. */
//? if >=1.21.2 {
public class PrintRenderer extends EntityRenderer<PrintEntity, PrintRenderState> {
//?} else
/*public class PrintRenderer extends EntityRenderer<PrintEntity> {*/

	private static final Identifier PAPER = PhotoMode.id("textures/entity/print_paper.png");
	private static final float Z = PrintEntity.DEPTH / 2;
	/** White edge around the picture, in blocks. */
	private static final float EDGE = 0.03f;

	public PrintRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	//? if >=1.21.2 {
	@Override
	public PrintRenderState createRenderState() {
		return new PrintRenderState();
	}

	@Override
	//? if >=26.3 {
	/*protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(PrintEntity entity, float partialTicks) {
	*///?} else
	protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(PrintEntity entity) {
		return entity.seenBox();
	}

	@Override
	public void extractRenderState(PrintEntity entity, PrintRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		extract(entity, state);
	}
	//?} else {
	/*// before 1.21.2 there are no render states: the entity is read as it is drawn
	private final PrintRenderState scratch = new PrintRenderState();

	@Override
	public Identifier getTextureLocation(PrintEntity entity) {
		return PAPER;
	}
	*///?}

	static void extract(PrintEntity entity, PrintRenderState state) {
		Print print = entity.print();
		state.direction = entity.getDirection();
		state.print = print;
		state.stand = entity.stand();
		if (print == null) {
			return;
		}
		state.photo = PrintPhotos.texture(print.photo());
		state.frame = PrintFrame.of(print.frame());
		int w = print.blocksWide();
		int h = print.blocksHigh();
		if (state.light.length != w * h) {
			state.light = new int[w * h];
		}
		for (int j = 0; j < h; j++) {
			for (int i = 0; i < w; i++) {
				// the model's x runs to the viewer's left
				float yaw = (state.stand == null ? state.direction.get2DDataValue() * 90.0f : state.stand.yaw()) * Mth.DEG_TO_RAD;
				float along = i - w / 2.0f + 0.5f;
				BlockPos at = new BlockPos(Mth.floor(entity.getX() - Mth.cos(yaw) * along),
						Mth.floor(entity.getY() + j - h / 2.0f + 0.5f),
						Mth.floor(entity.getZ() - Mth.sin(yaw) * along));
				//? if >=26.2 {
				state.light[i + j * w] = LightCoordsUtil.getLightCoords(com.itsthejimjam.realcamera.Worlds.of(entity), at);
				//?} else if >=26.1 {
				/*state.light[i + j * w] = net.minecraft.client.renderer.LevelRenderer.getLightCoords(com.itsthejimjam.realcamera.Worlds.of(entity), at);
				*///?} else
				/*state.light[i + j * w] = net.minecraft.client.renderer.LevelRenderer.getLightColor(com.itsthejimjam.realcamera.Worlds.of(entity), at);*/
			}
		}
	}

	@Override
	//? if >=1.21.9 {
	public void submit(PrintRenderState state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		draw(state, pose, out);
		super.submit(state, pose, out, camera);
	}
	//?} else if >=1.21.2 {
	/*public void render(PrintRenderState state, PoseStack pose, MultiBufferSource out, int light) {
		draw(state, pose, out);
		super.render(state, pose, out, light);
	}
	*///?} else {
	/*public void render(PrintEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource out, int light) {
		extract(entity, scratch);
		draw(scratch, pose, out);
		super.render(entity, yaw, partialTick, pose, out, light);
	}
	*///?}

	static void draw(PrintRenderState state, PoseStack pose, SubmitNodeCollector out) {
		Print print = state.print;
		if (print == null) {
			return;
		}
		float x = print.paperWidth() / 2;
		float y = print.paperHeight() / 2;
		TextureAtlasSprite sprite = state.frame.sprite();
		float edge = sprite == null ? EDGE : PrintFrame.BLOCK_EDGE;
		float px = x - edge;
		float py = y - edge;
		boolean shown = state.photo != null;
		int color = PrintFrame.mul(state.tint, state.frame.color());
		pose.pushPose();
		if (state.stand == null) {
			pose.mulPose(Axis.YP.rotationDegrees(180 - state.direction.get2DDataValue() * 90));
		} else {
			// from the middle of its box to its foot, turned, leaning back; the model's middle half a sheet up the lean
			pose.translate(0.0, -state.stand.height(print) / 2, 0.0);
			pose.mulPose(Axis.YP.rotationDegrees(180 - state.stand.yaw()));
			leg(state, sprite, color, pose, out);
			pose.translate(0.0, Z * Mth.sin(LEAN), 0.0);
			pose.mulPose(Axis.XP.rotationDegrees(com.itsthejimjam.realcamera.print.Stand.LEAN));
			pose.translate(0.0, y, 0.0);
			back(state, sprite, color, x, y, pose, out);
		}
		out.submitCustomGeometry(pose, type(state, sprite == null ? PAPER : sprite.atlasLocation()), (p, b) -> {
			if (shown) {
				front(p, b, state, sprite, color, -x, -y, x, -py);
				front(p, b, state, sprite, color, -x, py, x, y);
				front(p, b, state, sprite, color, -x, -py, -px, py);
				front(p, b, state, sprite, color, px, -py, x, py);
			} else {
				front(p, b, state, sprite, color, -x, -y, x, y);
			}
			rim(p, b, state, sprite, color, x, y);
		});
		if (shown) {
			out.submitCustomGeometry(pose, type(state, state.photo),
					(p, b) -> front(p, b, state, null, state.tint, -px, -py, px, py));
		}
		pose.popPose();
	}

	private static final float LEAN = com.itsthejimjam.realcamera.print.Stand.LEAN * Mth.DEG_TO_RAD;
	/** The leg of a standing print: how far up the back it begins, half its width, and its angle to the ground's normal. */
	private static final float LEG_FROM = 0.7f, LEG_HALF = 0.05f, LEG_ANGLE = 20.0f;

	/** The side of a standing print that a wall hides: its frame's block, or bare paper in its border's colour. */
	private static void back(PrintRenderState state, TextureAtlasSprite sprite, int color, float x, float y, PoseStack pose, SubmitNodeCollector out) {
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(180));
		out.submitCustomGeometry(pose, type(state, sprite == null ? PAPER : sprite.atlasLocation()),
				(p, b) -> front(p, b, state, sprite, color, -x, -y, x, y));
		pose.popPose();
	}

	/** A thin bar from the back down to the ground behind it. */
	private static void leg(PrintRenderState state, TextureAtlasSprite sprite, int color, PoseStack pose, SubmitNodeCollector out) {
		float up = state.print.paperHeight() * LEG_FROM;
		float top = up * Mth.cos(LEAN), behind = up * Mth.sin(LEAN) + Z;
		float half = top / Mth.cos(LEG_ANGLE * Mth.DEG_TO_RAD) / 2;
		pose.pushPose();
		pose.translate(0.0, top / 2, behind + top * Mth.sin(LEG_ANGLE * Mth.DEG_TO_RAD) / Mth.cos(LEG_ANGLE * Mth.DEG_TO_RAD) / 2);
		pose.mulPose(Axis.XP.rotationDegrees(-LEG_ANGLE));
		for (int side = 0; side < 2; side++) {
			out.submitCustomGeometry(pose, type(state, sprite == null ? PAPER : sprite.atlasLocation()), (p, b) -> {
				front(p, b, state, sprite, color, -LEG_HALF, -half, LEG_HALF, half);
				rim(p, b, state, sprite, color, LEG_HALF, half);
			});
			pose.mulPose(Axis.YP.rotationDegrees(180));
		}
		pose.popPose();
	}

	private static RenderType type(PrintRenderState state, Identifier texture) {
		// (before 1.21.2 a painting's is entitySolid)
		//? if >=1.21.2 {
		return state.tint == -1 ? RenderTypes.entitySolidZOffsetForward(texture) : RenderTypes.entityTranslucent(texture);
		//?} else
		/*return state.tint == -1 ? RenderTypes.entitySolid(texture) : RenderTypes.entityTranslucent(texture);*/
	}

	/**
	 * A rectangle facing the viewer, cut along the blocks so each part gets its own block's light. With a {@code sprite} every
	 * block of wall shows that texture once, as the block itself would; without, the texture is spread over the rectangle.
	 */
	private static void front(PoseStack.Pose pose, VertexConsumer b, PrintRenderState s, TextureAtlasSprite sprite, int color,
			float x0, float y0, float x1, float y1) {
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
				if (sprite != null) {
					// the model's x runs to the viewer's left, a texture's u to the right
					float bx = i + 1 - w / 2.0f;
					float by = j + 1 - h / 2.0f;
					ul = PrintFrame.u(sprite, bx - l);
					ur = PrintFrame.u(sprite, bx - r);
					vLo = PrintFrame.v(sprite, by - lo);
					vHi = PrintFrame.v(sprite, by - hi);
				}
				vertex(pose, b, l, lo, -Z, ul, vLo, 0, 0, -1, light, color);
				vertex(pose, b, r, lo, -Z, ur, vLo, 0, 0, -1, light, color);
				vertex(pose, b, r, hi, -Z, ur, vHi, 0, 0, -1, light, color);
				vertex(pose, b, l, hi, -Z, ul, vHi, 0, 0, -1, light, color);
			}
		}
	}

	/** The four thin sides. The back lies on the wall and is never seen. */
	private static void rim(PoseStack.Pose pose, VertexConsumer b0, PrintRenderState s, TextureAtlasSprite sprite, int color, float x, float y) {
		int light = s.light[s.light.length / 2];
		// a block's frame: one texel of its texture deep, the texture once along each side (0..1 moved onto the sprite, v onto
		// its first texel row)
		Rim b = new Rim(b0, sprite);
		Tint t = new Tint(color);
		vertex(pose, b, x, y, -Z, 0, 0, 0, 1, 0, light, t.color);
		vertex(pose, b, -x, y, -Z, 1, 0, 0, 1, 0, light, t.color);
		vertex(pose, b, -x, y, Z, 1, 1, 0, 1, 0, light, t.color);
		vertex(pose, b, x, y, Z, 0, 1, 0, 1, 0, light, t.color);
		vertex(pose, b, x, -y, Z, 0, 0, 0, -1, 0, light, t.color);
		vertex(pose, b, -x, -y, Z, 1, 0, 0, -1, 0, light, t.color);
		vertex(pose, b, -x, -y, -Z, 1, 1, 0, -1, 0, light, t.color);
		vertex(pose, b, x, -y, -Z, 0, 1, 0, -1, 0, light, t.color);
		vertex(pose, b, x, y, Z, 1, 0, 1, 0, 0, light, t.color);
		vertex(pose, b, x, -y, Z, 1, 1, 1, 0, 0, light, t.color);
		vertex(pose, b, x, -y, -Z, 0, 1, 1, 0, 0, light, t.color);
		vertex(pose, b, x, y, -Z, 0, 0, 1, 0, 0, light, t.color);
		vertex(pose, b, -x, y, -Z, 1, 0, -1, 0, 0, light, t.color);
		vertex(pose, b, -x, -y, -Z, 1, 1, -1, 0, 0, light, t.color);
		vertex(pose, b, -x, -y, Z, 0, 1, -1, 0, 0, light, t.color);
		vertex(pose, b, -x, y, Z, 0, 0, -1, 0, 0, light, t.color);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer b, float x, float y, float z, float u, float v,
			int nx, int ny, int nz, int light, int tint) {
		Vtx.put(b, pose, x, y, z, tint, u, v, OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
	}

	private static void vertex(PoseStack.Pose pose, Rim b, float x, float y, float z, float u, float v,
			int nx, int ny, int nz, int light, int tint) {
		if (b.sprite != null) {
			u = PrintFrame.u(b.sprite, u);
			v = PrintFrame.v(b.sprite, v / 16.0f);
		}
		vertex(pose, b.to, x, y, z, u, v, nx, ny, nz, light, tint);
	}

	private record Tint(int color) {
	}

	/** The rim's vertices: with a sprite, their 0..1 texture coordinates moved onto it, v onto its first texel row. */
	private record Rim(VertexConsumer to, TextureAtlasSprite sprite) {
	}
}
