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
		//?} else if <1.20.5 {
		/*return serializer(codec.codec(), stream);
		*///?} else {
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

	//? if <1.20.5 {
	/*// before 1.20.5: a whole codec for the file, and the packet buffer's own read / write
	static <T extends Recipe<?>> RecipeSerializer<T> serializer(com.mojang.serialization.Codec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> stream) {
		return new RecipeSerializer<>() {
			@Override
			public com.mojang.serialization.Codec<T> codec() {
				return codec;
			}

			@Override
			public T fromNetwork(net.minecraft.network.FriendlyByteBuf buf) {
				return stream.decode(new RegistryFriendlyByteBuf(buf, null));
			}

			@Override
			public void toNetwork(net.minecraft.network.FriendlyByteBuf buf, T recipe) {
				stream.encode(new RegistryFriendlyByteBuf(buf, null), recipe);
			}
		};
	}
	*///?}
}
