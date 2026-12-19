package com.itsthejimjam.realcamera.client.print;

import java.util.function.Consumer;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.print.Print;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;

//? if >=26.1
import net.fabricmc.fabric.api.client.rendering.v1.ExtractItemDecorationsCallback;
import net.minecraft.client.renderer.SubmitNodeCollector;
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?} else
/*import net.minecraft.client.renderer.RenderType;*/
//? if >=1.21.4
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/** A print as an item: the photo itself on its paper, in its own shape, and its size in blocks in the slot's corner. */
//? if >=1.21.4 {
public class PrintItemRenderer implements SpecialModelRenderer<PrintItemRenderer.Shown> {
//?} else
/*public class PrintItemRenderer {*/

	private static final Identifier PAPER = PhotoMode.id("textures/entity/print_paper.png");
	private static final float EDGE = 0.035f, Z = 1.0f / 32.0f;

	/** Also what tells one picture in the interface's item cache from another. {@code photo} null = still on its way. */
	public record Shown(int w, int h, Identifier photo, String frame) {
	}

	//? if >=1.21.4 {
	//? if >=26.1 {
	public record Unbaked() implements SpecialModelRenderer.Unbaked<Shown> {
	//?} else
	/*public record Unbaked() implements SpecialModelRenderer.Unbaked {*/
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		//? if >=1.21.9 {
		public SpecialModelRenderer<Shown> bake(SpecialModelRenderer.BakingContext context) {
		//?} else
		/*public SpecialModelRenderer<Shown> bake(net.minecraft.client.model.geom.EntityModelSet models) {*/
			return new PrintItemRenderer();
		}

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}
	}
	//?}

	public static void init() {
		//? if <1.21.4 {
		/*// before 1.21.4: the print with a photo turns into models/item/print_photo (builtin/entity; the build adds the override)
		net.fabricmc.fabric.api.object.builder.v1.client.model.FabricModelPredicateProviderRegistry.register(PhotoMode.PRINT_ITEM,
				PhotoMode.id("printed"), (stack, level, entity, seed) -> com.itsthejimjam.realcamera.Comp.has(stack, PhotoMode.PRINT) ? 1.0f : 0.0f);
		PrintItemRenderer renderer = new PrintItemRenderer();
		net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry.INSTANCE.register(PhotoMode.PRINT_ITEM,
				(stack, context, pose, buffers, light, overlay) ->
						renderer.render(renderer.extractArgument(stack), context, pose, buffers, light, overlay, false));
		*///?} else if >=26.4 {
		/*net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE,
				PhotoMode.id("print"), Unbaked.MAP_CODEC);
		*///?} else
		com.itsthejimjam.realcamera.client.mixin.SpecialModelRenderersAccessor.realcamera$ids().put(PhotoMode.id("print"), Unbaked.MAP_CODEC);
		//? if >=26.1
		ExtractItemDecorationsCallback.EVENT.register(PrintItemRenderer::decorate);
	}

	/** The print's size in blocks in the slot's corner (before 26.1 from {@code ItemDecorationsMixin}). */
	public static void decorate(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, ItemStack stack, int x, int y) {
		Print print = com.itsthejimjam.realcamera.Comp.get(stack, PhotoMode.PRINT);
		if (print == null) {
			return;
		}
		String size = print.blocksWide() + "×" + print.blocksHigh();
		com.itsthejimjam.realcamera.client.Ui.push(g);
		com.itsthejimjam.realcamera.client.Ui.translate(g, x, y);
		com.itsthejimjam.realcamera.client.Ui.scale(g, 0.75f, 0.75f);
		g.text(font, size, 0, 0, -1, true);
		com.itsthejimjam.realcamera.client.Ui.pop(g);
	}

	//? if >=1.21.4
	@Override
	public Shown extractArgument(ItemStack stack) {
		Print print = com.itsthejimjam.realcamera.Comp.get(stack, PhotoMode.PRINT);
		return print == null ? null : new Shown(print.pixelW(), print.pixelH(), PrintPhotos.texture(print.photo()), print.frame());
	}

	//? if >=1.21.5
	@Override
	//? if >=1.21.11 {
	public void getExtents(Consumer<Vector3fc> output) {
		output.accept(new Vector3f(0, 0, 0.5f - Z));
		output.accept(new Vector3f(1, 1, 0.5f + Z));
	}
	//?} else {
	/*public void getExtents(java.util.Set<Vector3f> output) {
		output.add(new Vector3f(0, 0, 0.5f - Z));
		output.add(new Vector3f(1, 1, 0.5f + Z));
	}
	*///?}

	//? if >=1.21.4
	@Override
	//? if >=26.1 {
	public void submit(Shown print, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
	//?} else if >=1.21.9 {
	/*public void submit(Shown print, net.minecraft.world.item.ItemDisplayContext context, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
	*///?} else
	/*public void render(Shown print, net.minecraft.world.item.ItemDisplayContext context, PoseStack pose, MultiBufferSource out, int light, int overlay, boolean foil) {*/
		if (print == null) {
			return;
		}
		float longest = Math.max(print.w, print.h);
		float x = 0.5f * print.w / longest;
		float y = 0.5f * print.h / longest;
		boolean shown = print.photo != null;
		pose.pushPose();
		pose.translate(0.5f, 0.5f, 0.5f);
		PrintFrame.Look look = PrintFrame.of(print.frame);
		TextureAtlasSprite sprite = look.sprite();
		float edge = sprite == null ? EDGE : PrintFrame.BLOCK_EDGE;
		out.submitCustomGeometry(pose, RenderTypes.entitySolid(sprite == null ? PAPER : sprite.atlasLocation()), (p, b0) -> {
			// a block's frame: its texture once over the whole item, so the frame is the texture's own edge
			Paint b = new Paint(b0, sprite, look.color());
			if (shown) {
				float px = x - edge;
				float py = y - edge;
				front(p, b, -x, -y, x, -py, light, overlay);
				front(p, b, -x, py, x, y, light, overlay);
				front(p, b, -x, -py, -px, py, light, overlay);
				front(p, b, px, -py, x, py, light, overlay);
			} else {
				front(p, b, -x, -y, x, y, light, overlay);
			}
			quad(p, b, light, overlay, 0, 0, -1, x, -y, -Z, -x, -y, -Z, -x, y, -Z, x, y, -Z);
			quad(p, b, light, overlay, 0, 1, 0, -x, y, Z, x, y, Z, x, y, -Z, -x, y, -Z);
			quad(p, b, light, overlay, 0, -1, 0, -x, -y, -Z, x, -y, -Z, x, -y, Z, -x, -y, Z);
			quad(p, b, light, overlay, 1, 0, 0, x, -y, Z, x, -y, -Z, x, y, -Z, x, y, Z);
			quad(p, b, light, overlay, -1, 0, 0, -x, -y, -Z, -x, -y, Z, -x, y, Z, -x, y, -Z);
		});
		if (shown) {
			out.submitCustomGeometry(pose, RenderTypes.entitySolid(print.photo),
					(p, b) -> front(p, new Paint(b, null, -1), edge - x, edge - y, x - edge, y - edge, light, overlay));
		}
		pose.popPose();
	}

	private static void front(PoseStack.Pose p, Paint b, float x0, float y0, float x1, float y1, int light, int overlay) {
		quad(p, b, light, overlay, 0, 0, 1, x0, y0, Z, x1, y0, Z, x1, y1, Z, x0, y1, Z);
	}

	/** Corners from the bottom left, anticlockwise as seen from outside. */
	private static void quad(PoseStack.Pose p, Paint b, int light, int overlay, int nx, int ny, int nz, float... c) {
		for (int i = 0; i < 4; i++) {
			float u = i == 1 || i == 2 ? 1 : 0;
			float v = i < 2 ? 1 : 0;
			if (b.sprite != null) {   // the sprite at the corner's own place on the item instead of the corner of the texture
				u = PrintFrame.u(b.sprite, com.itsthejimjam.realcamera.client.Mc.clamp(c[i * 3] + 0.5f, 0.0f, 1.0f));
				v = PrintFrame.v(b.sprite, com.itsthejimjam.realcamera.client.Mc.clamp(0.5f - c[i * 3 + 1], 0.0f, 1.0f));
			}
			Vtx.put(b.to, p, c[i * 3], c[i * 3 + 1], c[i * 3 + 2], b.color, u, v, overlay, light, nx, ny, nz);
		}
	}

	/** Where the vertices go, in the frame's colour, and with a sprite: that sprite at each corner's place on the item. */
	private record Paint(VertexConsumer to, TextureAtlasSprite sprite, int color) {
	}
}
