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
		//?} else if <1.20.2 {
		/*return new Base<>() {
			@Override
			public T fromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
				T recipe = codec.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, json).result()
						.orElseThrow(() -> new com.google.gson.JsonParseException("realcamera: cannot read recipe " + id));
				return named(recipe, id);
			}

			@Override
			public T fromNetwork(net.minecraft.resources.ResourceLocation id, net.minecraft.network.FriendlyByteBuf buf) {
				return named(stream.decode(new RegistryFriendlyByteBuf(buf, null)), id);
			}

			@Override
			public void toNetwork(net.minecraft.network.FriendlyByteBuf buf, T recipe) {
				stream.encode(new RegistryFriendlyByteBuf(buf, null), recipe);
			}
		};
		*///?} else if <1.20.5 {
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

	//? if forge && <1.19 {
	/*// Forge 40's registry entries carry their own names: its base class does that
	abstract static class Base<T extends Recipe<?>> extends net.minecraftforge.registries.ForgeRegistryEntry<RecipeSerializer<?>> implements RecipeSerializer<T> {
	}
	*///?} else if <1.20.2 {
	/*abstract static class Base<T extends Recipe<?>> implements RecipeSerializer<T> {
	}
	*///?}

	//? if <1.20.2 {
	/*/^* Before 1.20.2 a recipe carries its own name: set once it is read. ^/
	interface Named {
		void realcamera$name(net.minecraft.resources.ResourceLocation id);
	}

	private static <T> T named(T recipe, net.minecraft.resources.ResourceLocation id) {
		if (recipe instanceof Named n) {
			n.realcamera$name(id);
		}
		return recipe;
	}
	*///?}

	//? if >=1.20.2 && <1.20.5 {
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
