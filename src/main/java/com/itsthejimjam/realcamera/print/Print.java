package com.itsthejimjam.realcamera.print;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

//? if >=1.20.5
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;

/**
 * What a printed photo is: which stored picture ({@link PhotoStore}), its shape, how many blocks its long edge takes,
 * who printed it and on which day of the world, and what its frame is made of: the id of a dye (a border in that colour) or
 * of a block (a frame that looks like it); empty = the white border of prints made before frames could be chosen.
 */
public record Print(UUID photo, int pixelW, int pixelH, int size, String by, long day, String frame) {

	/** Long edge in blocks of the largest print. The smallest is 0: half a block, for tables and shelves. */
	public static final int MAX_SIZE = 4;

	/** A UUID written as text (the game's UUIDUtil.STRING_CODEC, which 1.19.2 lacks). */
	private static final Codec<java.util.UUID> UUID_TEXT = Codec.STRING.xmap(Print::uuid, java.util.UUID::toString);

	/** An id that is none (a made-up item) is that of a photo nobody has. */
	private static UUID uuid(String text) {
		try {
			return UUID.fromString(text);
		} catch (IllegalArgumentException e) {
			return new UUID(0L, 0L);
		}
	}

	public static final Codec<Print> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUID_TEXT.fieldOf("photo").forGetter(Print::photo),
			Codec.intRange(1, PhotoStore.MAX_EDGE).fieldOf("width").forGetter(Print::pixelW),
			Codec.intRange(1, PhotoStore.MAX_EDGE).fieldOf("height").forGetter(Print::pixelH),
			Codec.intRange(0, MAX_SIZE).fieldOf("size").forGetter(Print::size),
			Codec.STRING.optionalFieldOf("by", "").forGetter(Print::by),
			Codec.LONG.optionalFieldOf("day", 0L).forGetter(Print::day),
			Codec.STRING.optionalFieldOf("frame", "").forGetter(Print::frame)
	).apply(i, Print::new));

	// written out by hand: seven fields are more than StreamCodec.composite takes before 1.21.2 (six)
	public static final StreamCodec<RegistryFriendlyByteBuf, Print> STREAM_CODEC = StreamCodec.of((buf, p) -> {
		UUIDUtil.STREAM_CODEC.encode(buf, p.photo());
		ByteBufCodecs.VAR_INT.encode(buf, p.pixelW());
		ByteBufCodecs.VAR_INT.encode(buf, p.pixelH());
		ByteBufCodecs.VAR_INT.encode(buf, p.size());
		ByteBufCodecs.STRING_UTF8.encode(buf, p.by());
		ByteBufCodecs.VAR_LONG.encode(buf, p.day());
		ByteBufCodecs.STRING_UTF8.encode(buf, p.frame());
	}, buf -> new Print(UUIDUtil.STREAM_CODEC.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
			ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.VAR_LONG.decode(buf),
			ByteBufCodecs.STRING_UTF8.decode(buf)));

	/** Whole blocks of wall the print takes. */
	public int blocksWide() {
		return blocksWide(pixelW, pixelH, size);
	}

	public int blocksHigh() {
		return blocksHigh(pixelW, pixelH, size);
	}

	public static int blocksWide(int w, int h, int size) {
		return w >= h ? Math.max(1, size) : shortEdge(h, w, size);
	}

	public static int blocksHigh(int w, int h, int size) {
		return w >= h ? shortEdge(w, h, size) : Math.max(1, size);
	}

	private static int shortEdge(int longPx, int shortPx, int size) {
		return Math.max(1, Math.min(size, Math.round((float) size * shortPx / longPx)));
	}

	/** "2 x 1 blocks", "half a block". */
	public static Component sizeText(int w, int h, int size) {
		return size == 0 ? Component.translatable("item.realcamera.print.size_half")
				: Component.translatable("item.realcamera.print.size", blocksWide(w, h, size), blocksHigh(w, h, size));
	}

	/** Paper a print costs: a sheet a block. */
	public static int paperFor(int w, int h, int size) {
		return blocksWide(w, h, size) * blocksHigh(w, h, size);
	}

	/** What can go in the station's frame slot: any dye, any block. */
	public static boolean isFrame(net.minecraft.world.item.ItemStack stack) {
		return dyeOf(stack) != null || stack.getItem() instanceof net.minecraft.world.item.BlockItem
				&& stack.getItem().canFitInsideContainerItems();   // not a shulker box: it would go with everything in it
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
		return Math.min((float) blocksWide() / pixelW, (float) blocksHigh() / pixelH) * (size == 0 ? 0.5f : 1.0f);
	}
}
