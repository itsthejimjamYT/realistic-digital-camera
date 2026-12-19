package com.itsthejimjam.realcamera.client.print;

import net.minecraft.client.Minecraft;
//? if >=26.1
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What a print's frame looks like, from the item it was made with ({@code Print.frame}). */
public final class PrintFrame {

	/** {@code sprite} null: the paper's own white border in {@code color}; else a frame cut from that block texture. */
	record Look(TextureAtlasSprite sprite, int color) {
	}

	static final Look PAPER = new Look(null, -1);
	/** Width of a block's frame in blocks: one texel, as a painting's. The paper's border is thinner. */
	static final float BLOCK_EDGE = 1.0f / 16.0f;

	private PrintFrame() {
	}

	/** Looked up each time: a resource reload moves the sprites. */
	static Look of(String frame) {
		Identifier id = frame.isEmpty() ? null : Identifier.tryParse(frame);
		if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
			return PAPER;
		}
		Item item = BuiltInRegistries.ITEM.getValue(id);
		DyeColor dye = com.itsthejimjam.realcamera.print.Print.dyeOf(new ItemStack(item));
		if (dye != null) {
			//? if >=26.4 {
			/*return new Look(null, 0xFF000000 | com.itsthejimjam.realcamera.client.mixin.DyedItemColorAccessor.realcamera$dyeColors().pick(dye));
			*///?} else
			//? if >=1.21 {
			return new Look(null, 0xFF000000 | dye.getTextureDiffuseColor());
			//?} else {
			/*// before 1.21 the same colour as 0..1 floats (made from it: each byte / 255)
			float[] c = dye.getTextureDiffuseColors();
			return new Look(null, 0xFF000000 | Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255));
			*///?}
		}
		if (!(item instanceof BlockItem block)) {
			return PAPER;
		}
		Minecraft mc = Minecraft.getInstance();
		BlockState state = block.getBlock().defaultBlockState();
		// the texture the block's break particles use: its most telling one (bark for a log, planks for planks)
		//? if >=26.1 {
		TextureAtlasSprite sprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite();
		//?} else
		/*TextureAtlasSprite sprite = mc.getModelManager().getBlockModelShaper().getParticleIcon(state);*/
		int color = -1;
		// grey textures that the game colours (leaves, grass plants) get their colour away from any biome; the grass block's
		// particle texture is dirt, which the game leaves alone too
		//? if >=26.1 {
		BlockTintSource tint = state.is(Blocks.GRASS_BLOCK) ? null : mc.getBlockColors().getTintSource(state, 0);
		if (tint != null) {
			color = 0xFF000000 | tint.color(state);
		}
		//?} else {
		/*int tint = state.is(Blocks.GRASS_BLOCK) ? -1 : mc.getBlockColors().getColor(state, null, null, 0);
		if (tint != -1) {
			color = 0xFF000000 | tint;
		}
		*///?}
		return new Look(sprite, color);
	}

	/** Two colours multiplied, alpha too. */
	static int mul(int a, int b) {
		if (a == -1) {
			return b;
		}
		if (b == -1) {
			return a;
		}
		int out = 0;
		for (int s = 0; s < 32; s += 8) {
			out |= ((a >>> s & 255) * (b >>> s & 255) + 127) / 255 << s;
		}
		return out;
	}

	/** A place on the sprite, 0..1 across it. Before 1.20.2 the game's getU / getV take texture pixels, 0..16 (1.20.1 read: x / 16;
	 * 1.20.4: 0..1): given 0..1 there, every frame showed one pixel of the block, a plain colour (James 2026-12-19, 1.19.2). */
	public static float u(TextureAtlasSprite s, float f) {
		//? if <1.20.2 {
		/*return s.getU(f * 16.0f);
		*///?} else
		return s.getU(f);
	}

	public static float v(TextureAtlasSprite s, float f) {
		//? if <1.20.2 {
		/*return s.getV(f * 16.0f);
		*///?} else
		return s.getV(f);
	}

	/** For the game test: a block frame's texture across the whole sprite? {u(0), u(1), sprite's u0, u1, v(0), v(1), v0, v1}. */
	public static float[] testSpan(String frame) {
		TextureAtlasSprite s = of(frame).sprite();
		return s == null ? null : new float[] {u(s, 0), u(s, 1), s.getU0(), s.getU1(), v(s, 0), v(s, 1), s.getV0(), s.getV1()};
	}
}
