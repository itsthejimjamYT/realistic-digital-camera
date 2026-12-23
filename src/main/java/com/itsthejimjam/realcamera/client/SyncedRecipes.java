package com.itsthejimjam.realcamera.client;

import java.util.Collection;
import java.util.List;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.recipe.WorkbenchRecipe;

//? if fabric && >=1.21.9 {
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.recipe.v1.sync.SynchronizedRecipes;
//?}

import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Holds the recipe set the server synced to this client (via fabric-recipe-api-v1), so
 * the JEI plugin has a reliable source for {@code realcamera:camera_workbench} recipes
 * regardless of JEI's own internal recipe cache/timing. Before 1.21.2 the game sends every recipe to the client itself;
 * from 1.21.2 to 1.21.8 it sends none and Fabric API cannot either, so the list is empty there (and on NeoForge and Forge
 * from 1.21.2 on, where nothing asks for it yet: no JEI there).
 */
public final class SyncedRecipes {

	//? if fabric && >=1.21.9
	private static volatile SynchronizedRecipes synced;

	private SyncedRecipes() {
	}

	public static void init() {
		//? if fabric && >=1.21.9 {
		ClientRecipeSynchronizedEvent.EVENT.register((mc, recipes) -> {
			synced = recipes;
			PhotoMode.LOGGER.info("[Photo Mode] client synced {} lens-workbench recipes",
					workbenchRecipes().size());
		});
		//?}
	}

	public static List<RecipeHolder<WorkbenchRecipe>> workbenchRecipes() {
		//? if fabric && >=1.21.9 {
		SynchronizedRecipes s = synced;
		if (s == null) {
			return List.of();
		}
		Collection<RecipeHolder<WorkbenchRecipe>> c = s.getAllOfType(PhotoMode.WORKBENCH_RECIPE_TYPE);
		return List.copyOf(c);
		//?} else if >=1.21.2 {
		/*return List.of();
		*///?} else {
		/*var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
		if (connection == null) {
			return List.of();
		}
		//? if >=1.20.2 {
		return List.copyOf(connection.getRecipeManager().getAllRecipesFor(PhotoMode.WORKBENCH_RECIPE_TYPE));
		//?} else
		/^return connection.getRecipeManager().getAllRecipesFor(PhotoMode.WORKBENCH_RECIPE_TYPE).stream().map(RecipeHolder::of).toList();^/
		*///?}
	}
}
