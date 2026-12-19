package com.itsthejimjam.realcamera.recipe;

import com.mojang.serialization.MapCodec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

/** A recipe serializer from its two codecs: a class from 26.1, an interface before. */
final class Recipes {

	private Recipes() {
	}

	static <T extends Recipe<?>> RecipeSerializer<T> serializer(MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> stream) {
		//? if >=26.1 {
		return new RecipeSerializer<>(codec, stream);
		//?} else {
		/*return new RecipeSerializer<>() {
			@Override
			public MapCodec<T> codec() {
				return codec;
			}

			@Override
			public StreamCodec<RegistryFriendlyByteBuf, T> streamCodec() {
				return stream;
			}
		};
		*///?}
	}
}
