package com.itsthejimjam.realcamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
//? if <26.1 {
/*import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
*///?}
import net.minecraft.world.item.crafting.ShapedRecipe;

/** The game's shaped recipe keeps its pattern and result to itself before 26.1; the card recipe copies them (skipped from 26.1). */
@Mixin(ShapedRecipe.class)
public interface ShapedRecipeAccessor {
	//? if <26.1 {
	/*@Accessor("pattern")
	ShapedRecipePattern realcamera$pattern();

	@Accessor("result")
	ItemStack realcamera$result();
	*///?}
}
