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
				Direction left = state.direction.getClockWise();
				float along = i - w / 2.0f + 0.5f;
				BlockPos at = new BlockPos(Mth.floor(entity.getX() + left.getStepX() * along),
						Mth.floor(entity.getY() + j - h / 2.0f + 0.5f),
						Mth.floor(entity.getZ() + left.getStepZ() * along));
				//? if >=26.2 {
				state.light[i + j * w] = LightCoordsUtil.getLightCoords(entity.level(), at);
				//?} else if >=26.1 {
				/*state.light[i + j * w] = net.minecraft.client.renderer.LevelRenderer.getLightCoords(entity.level(), at);
				*///?} else
				/*state.light[i + j * w] = net.minecraft.client.renderer.LevelRenderer.getLightColor(entity.level(), at);*/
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
		pose.mulPose(Axis.YP.rotationDegrees(180 - state.direction.get2DDataValue() * 90));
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
					ul = sprite.getU(bx - l);
					ur = sprite.getU(bx - r);
					vLo = sprite.getV(by - lo);
					vHi = sprite.getV(by - hi);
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
		// a block's frame: one texel of its texture deep, the texture once along each side
		VertexConsumer b = sprite == null ? b0 : new Mapped(b0, sprite);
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
		b.addVertex(pose, x, y, z).setColor(tint).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
				.setNormal(pose, nx, ny, nz);
	}

	private record Tint(int color) {
	}

	/** Passes vertices on with their 0..1 texture coordinates moved onto a sprite: v onto its first texel row. */
	private record Mapped(VertexConsumer to, TextureAtlasSprite sprite) implements VertexConsumer {
		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			to.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int r, int g, int b, int a) {
			to.setColor(r, g, b, a);
			return this;
		}

		@Override
		public VertexConsumer setColor(int color) {
			to.setColor(color);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			to.setUv(sprite.getU(u), sprite.getV(v / 16.0f));
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			to.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			to.setUv2(u, v);
			return this;
		}

		//? if >=26.3 {
		/*@Override
		public VertexConsumer setUv3(float u3, float v3) {
			to.setUv3(u3, v3);
			return this;
		}
		*///?}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			to.setNormal(x, y, z);
			return this;
		}

		//? if >=1.21.11 {
		@Override
		public VertexConsumer setLineWidth(float width) {
			to.setLineWidth(width);
			return this;
		}
		//?}
	}
}
