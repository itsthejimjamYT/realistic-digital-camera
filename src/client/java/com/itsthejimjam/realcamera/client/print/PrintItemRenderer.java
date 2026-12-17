package com.itsthejimjam.realcamera.client.print;

import java.util.function.Consumer;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.mixin.SpecialModelRenderersAccessor;
import com.itsthejimjam.realcamera.print.Print;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.client.rendering.v1.ExtractItemDecorationsCallback;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/** A print as an item: the photo itself on its paper, in its own shape, and its size in blocks in the slot's corner. */
public class PrintItemRenderer implements SpecialModelRenderer<PrintItemRenderer.Shown> {

	private static final Identifier PAPER = PhotoMode.id("textures/entity/print_paper.png");
	private static final float EDGE = 0.035f, Z = 1.0f / 32.0f;

	/** Also what tells one picture in the interface's item cache from another. {@code photo} null = still on its way. */
	public record Shown(int w, int h, Identifier photo) {
	}

	public record Unbaked() implements SpecialModelRenderer.Unbaked<Shown> {
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

		@Override
		public SpecialModelRenderer<Shown> bake(SpecialModelRenderer.BakingContext context) {
			return new PrintItemRenderer();
		}

		@Override
		public MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}
	}

	public static void init() {
		SpecialModelRenderersAccessor.realcamera$ids().put(PhotoMode.id("print"), Unbaked.MAP_CODEC);
		ExtractItemDecorationsCallback.EVENT.register((g, font, stack, x, y) -> {
			Print print = stack.get(PhotoMode.PRINT);
			if (print == null) {
				return;
			}
			String size = print.blocksWide() + "×" + print.blocksHigh();
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().scale(0.75f, 0.75f);
			g.text(font, size, 0, 0, -1, true);
			g.pose().popMatrix();
		});
	}

	@Override
	public Shown extractArgument(ItemStack stack) {
		Print print = stack.get(PhotoMode.PRINT);
		return print == null ? null : new Shown(print.pixelW(), print.pixelH(), PrintPhotos.texture(print.photo()));
	}

	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		output.accept(new Vector3f(0, 0, 0.5f - Z));
		output.accept(new Vector3f(1, 1, 0.5f + Z));
	}

	@Override
	public void submit(Shown print, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
		if (print == null) {
			return;
		}
		float longest = Math.max(print.w, print.h);
		float x = 0.5f * print.w / longest;
		float y = 0.5f * print.h / longest;
		boolean shown = print.photo != null;
		pose.pushPose();
		pose.translate(0.5f, 0.5f, 0.5f);
		out.submitCustomGeometry(pose, RenderTypes.entitySolid(PAPER), (p, b) -> {
			if (shown) {
				float px = x - EDGE;
				float py = y - EDGE;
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
					(p, b) -> front(p, b, EDGE - x, EDGE - y, x - EDGE, y - EDGE, light, overlay));
		}
		pose.popPose();
	}

	private static void front(PoseStack.Pose p, VertexConsumer b, float x0, float y0, float x1, float y1, int light, int overlay) {
		quad(p, b, light, overlay, 0, 0, 1, x0, y0, Z, x1, y0, Z, x1, y1, Z, x0, y1, Z);
	}

	/** Corners from the bottom left, anticlockwise as seen from outside. */
	private static void quad(PoseStack.Pose p, VertexConsumer b, int light, int overlay, int nx, int ny, int nz, float... c) {
		for (int i = 0; i < 4; i++) {
			b.addVertex(p, c[i * 3], c[i * 3 + 1], c[i * 3 + 2]).setColor(-1).setUv(i == 1 || i == 2 ? 1 : 0, i < 2 ? 1 : 0)
					.setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
		}
	}
}
