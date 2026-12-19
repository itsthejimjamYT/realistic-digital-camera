//? if <1.20.2 {
/*package com.itsthejimjam.realcamera.legacy;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;

/^* Minecraft before 1.20.2: a recipe and its name, as the game pairs them from 1.20.2 (the recipe knew its own name before). ^/
public record RecipeHolder<T extends Recipe<?>>(ResourceLocation id, T value) {
	public static <T extends Recipe<?>> RecipeHolder<T> of(T recipe) {
		return new RecipeHolder<>(recipe.getId(), recipe);
	}
}
*///?}
