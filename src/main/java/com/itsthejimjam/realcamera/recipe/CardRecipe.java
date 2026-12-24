package com.itsthejimjam.realcamera.recipe;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.card.MemoryCard;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
//? if >=26.1
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
//? if >=1.20.2
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * A memory card, made at the ordinary crafting table (James 2026-12-19; at the Camera Workbench before). The game's own
 * shaped recipe in every way but one: a card made from a smaller card keeps that card's photos and its name.
 * Written in the data files exactly like "minecraft:crafting_shaped".
 */
public class CardRecipe extends ShapedRecipe {

	//? if >=26.1 {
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
	//?} else if <1.20.2 {
	/*/^* The same recipe as the game's own one read from the same file. ^/
	CardRecipe(ShapedRecipe r) {
		//? if >=1.19.4 {
		super(r.getId(), r.getGroup(), r.category(), r.getWidth(), r.getHeight(), r.getIngredients(), r.getResultItem(null),
				r.showNotification());
		//?} else
		/^super(r.getId(), r.getGroup(), r.getWidth(), r.getHeight(), r.getIngredients(), r.getResultItem());^/
	}
	*///?} else {
	/*/^* The same recipe as the game's own one read from the same file. ^/
	CardRecipe(ShapedRecipe r) {
		super(group(r), r.category(), ((com.itsthejimjam.realcamera.mixin.ShapedRecipeAccessor) r).realcamera$pattern(),
				((com.itsthejimjam.realcamera.mixin.ShapedRecipeAccessor) r).realcamera$result(), r.showNotification());
	}

	private static String group(ShapedRecipe r) {
		//? if >=1.21.2 {
		return r.group();
		//?} else
		/^return r.getGroup();^/
	}
	*///?}

	@Override
	//? if >=26.1 {
	public ItemStack assemble(CraftingInput input) {
		ItemStack out = super.assemble(input);
	//?} else if >=1.19.4 {
	/*public ItemStack assemble(CraftingInput input, net.minecraft.core.HolderLookup.Provider registries) {
		ItemStack out = super.assemble(input, registries);
	*///?} else {
	/*public ItemStack assemble(CraftingInput input) {
		ItemStack out = super.assemble(input);
	*///?}
		if (MemoryCard.is(out)) {
			for (int n = 0; n < input.size(); n++) {   // (by index: a crafting grid before 1.20 gives no list)
				ItemStack in = input.getItem(n);
				if (MemoryCard.is(in)) {
					MemoryCard.copyContents(in, out);
				}
			}
		}
		return out;
	}

	@Override
	public RecipeSerializer<ShapedRecipe> getSerializer() {
		return SERIALIZER;
	}

	//? if >=26.1 {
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
	//?} else if >=1.20.5 {
	/*// The game's own shaped recipe codecs, the result turned into a card recipe.
	private static final MapCodec<ShapedRecipe> CODEC = RecipeSerializer.SHAPED_RECIPE.codec().xmap(CardRecipe::new, r -> r);
	private static final StreamCodec<RegistryFriendlyByteBuf, ShapedRecipe> STREAM_CODEC =
			RecipeSerializer.SHAPED_RECIPE.streamCodec().map(CardRecipe::new, r -> r);
	*///?} else if >=1.20.2 {
	/*// The game's own shaped recipe codec and packet calls (a whole codec, not a map codec, before 1.20.5). It must stay a map
	// codec's whole codec: the game reads any other kind from a "value" field, so a plain xmap here loaded no card recipe at all.
	private static final com.mojang.serialization.Codec<ShapedRecipe> CODEC =
			((MapCodec.MapCodecCodec<ShapedRecipe>) RecipeSerializer.SHAPED_RECIPE.codec()).codec().<ShapedRecipe>xmap(CardRecipe::new, r -> r).codec();
	private static final StreamCodec<RegistryFriendlyByteBuf, ShapedRecipe> STREAM_CODEC = StreamCodec.of(
			(buf, r) -> RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, r), buf -> new CardRecipe(RecipeSerializer.SHAPED_RECIPE.fromNetwork(buf)));
	*///?}

	//? if >=1.20.2 {
	public static final RecipeSerializer<ShapedRecipe> SERIALIZER = Recipes.serializer(CODEC, STREAM_CODEC);
	//?} else {
	/*// before 1.20.2: the game's shaped recipe reader, which reads JSON with the recipe's name
	public static final RecipeSerializer<ShapedRecipe> SERIALIZER = new Recipes.Base<>() {
		@Override
		public ShapedRecipe fromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
			return new CardRecipe(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json));
		}

		@Override
		public ShapedRecipe fromNetwork(net.minecraft.resources.ResourceLocation id, net.minecraft.network.FriendlyByteBuf buf) {
			return new CardRecipe(RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buf));
		}

		@Override
		public void toNetwork(net.minecraft.network.FriendlyByteBuf buf, ShapedRecipe recipe) {
			RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, recipe);
		}
	};
	*///?}
}
