package com.itsthejimjam.realcamera.print;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * What a printed photo is: which stored picture ({@link PhotoStore}), its shape, how many blocks its long edge takes,
 * who printed it and on which day of the world, and what its frame is made of: the id of a dye (a border in that colour) or
 * of a block (a frame that looks like it); empty = the white border of prints made before frames could be chosen.
 */
public record Print(UUID photo, int pixelW, int pixelH, int size, String by, long day, String frame) {

	/** Long edge in blocks of the largest print. */
	public static final int MAX_SIZE = 4;

	public static final Codec<Print> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("photo").forGetter(Print::photo),
			Codec.intRange(1, PhotoStore.MAX_EDGE).fieldOf("width").forGetter(Print::pixelW),
			Codec.intRange(1, PhotoStore.MAX_EDGE).fieldOf("height").forGetter(Print::pixelH),
			Codec.intRange(1, MAX_SIZE).fieldOf("size").forGetter(Print::size),
			Codec.STRING.optionalFieldOf("by", "").forGetter(Print::by),
			Codec.LONG.optionalFieldOf("day", 0L).forGetter(Print::day),
			Codec.STRING.optionalFieldOf("frame", "").forGetter(Print::frame)
	).apply(i, Print::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, Print> STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, Print::photo,
			ByteBufCodecs.VAR_INT, Print::pixelW,
			ByteBufCodecs.VAR_INT, Print::pixelH,
			ByteBufCodecs.VAR_INT, Print::size,
			ByteBufCodecs.STRING_UTF8, Print::by,
			ByteBufCodecs.VAR_LONG, Print::day,
			ByteBufCodecs.STRING_UTF8, Print::frame,
			Print::new);

	/** Whole blocks of wall the print takes. */
	public int blocksWide() {
		return blocksWide(pixelW, pixelH, size);
	}

	public int blocksHigh() {
		return blocksHigh(pixelW, pixelH, size);
	}

	public static int blocksWide(int w, int h, int size) {
		return w >= h ? size : shortEdge(h, w, size);
	}

	public static int blocksHigh(int w, int h, int size) {
		return w >= h ? shortEdge(w, h, size) : size;
	}

	private static int shortEdge(int longPx, int shortPx, int size) {
		return Math.max(1, Math.min(size, Math.round((float) size * shortPx / longPx)));
	}

	/** Paper a print costs: a sheet a block. */
	public static int paperFor(int w, int h, int size) {
		return blocksWide(w, h, size) * blocksHigh(w, h, size);
	}

	/** What can go in the station's frame slot: any dye, any block. */
	public static boolean isFrame(net.minecraft.world.item.ItemStack stack) {
		return dyeOf(stack) != null || stack.getItem() instanceof net.minecraft.world.item.BlockItem;
	}

	/** The colour of a dye, null for anything else. */
	public static net.minecraft.world.item.DyeColor dyeOf(net.minecraft.world.item.ItemStack stack) {
		//? if >=26.1 {
		return stack.get(net.minecraft.core.component.DataComponents.DYE);
		//?} else
		/*return stack.getItem() instanceof net.minecraft.world.item.DyeItem dye ? dye.getDyeColor() : null;*/
	}

	/** Dye or blocks a print costs: one for every four blocks of wall or part of them. */
	public static int frameFor(int w, int h, int size) {
		return (paperFor(w, h, size) + 3) / 4;
	}

	/** Size of the paper in blocks: the photo's own shape, fitted into its whole blocks. */
	public float paperWidth() {
		return pixelW * fit();
	}

	public float paperHeight() {
		return pixelH * fit();
	}

	private float fit() {
		return Math.min((float) blocksWide() / pixelW, (float) blocksHigh() / pixelH);
	}
}
