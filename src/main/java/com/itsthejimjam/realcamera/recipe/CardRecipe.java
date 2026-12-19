package com.itsthejimjam.realcamera.recipe;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.card.MemoryCard;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * A memory card, made at the ordinary crafting table (James 2026-12-19; at the Camera Workbench before). The game's own
 * shaped recipe in every way but one: a card made from a smaller card keeps that card's photos and its name.
 * Written in the data files exactly like "minecraft:crafting_shaped".
 */
public class CardRecipe extends ShapedRecipe {

	private final CommonInfo common;
	private final CraftingBookInfo book;
	private final ShapedRecipePattern shape;
	private final ItemStackTemplate made;

	public CardRecipe(CommonInfo common, CraftingBookInfo book, ShapedRecipePattern shape, ItemStackTemplate made) {
		super(common, book, shape, made);
		this.common = common;
		this.book = book;
		this.shape = shape;
		this.made = made;
	}

	@Override
	public ItemStack assemble(CraftingInput input) {
		ItemStack out = super.assemble(input);
		if (MemoryCard.is(out)) {
			for (ItemStack in : input.items()) {
				if (MemoryCard.is(in)) {
					out.copyFrom(PhotoMode.CARD_PHOTOS, in);
					out.copyFrom(DataComponents.CUSTOM_NAME, in);
				}
			}
		}
		return out;
	}

	@Override
	public RecipeSerializer<ShapedRecipe> getSerializer() {
		return SERIALIZER;
	}

	// The same fields as the game's shaped recipe (ShapedRecipe.MAP_CODEC), which keeps its own private.
	private static final MapCodec<ShapedRecipe> CODEC = RecordCodecBuilder.<CardRecipe>mapCodec(i -> i.group(
			CommonInfo.MAP_CODEC.forGetter(r -> r.common),
			CraftingBookInfo.MAP_CODEC.forGetter(r -> r.book),
			ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.shape),
			ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> r.made)
	).apply(i, CardRecipe::new)).xmap(r -> r, r -> (CardRecipe) r);

	private static final StreamCodec<RegistryFriendlyByteBuf, ShapedRecipe> STREAM_CODEC = StreamCodec.composite(
			CommonInfo.STREAM_CODEC, r -> ((CardRecipe) r).common,
			CraftingBookInfo.STREAM_CODEC, r -> ((CardRecipe) r).book,
			ShapedRecipePattern.STREAM_CODEC, r -> ((CardRecipe) r).shape,
			ItemStackTemplate.STREAM_CODEC, r -> ((CardRecipe) r).made,
			CardRecipe::new);

	public static final RecipeSerializer<ShapedRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);
}
