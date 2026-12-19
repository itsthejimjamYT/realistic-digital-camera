package com.itsthejimjam.realcamera.client.jei;

import java.util.List;
import java.util.Optional;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.recipe.WorkbenchRecipe;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

/** JEI category for {@link WorkbenchRecipe} — a wide 7×5 grid + result. */
public class WorkbenchRecipeCategory extends AbstractRecipeCategory<RecipeHolder<WorkbenchRecipe>> {

	public static final RecipeType<RecipeHolder<WorkbenchRecipe>> TYPE =
			RecipeType.createFromVanilla(PhotoMode.WORKBENCH_RECIPE_TYPE);

	private static final int CELL = 18;
	private static final int GRID_W = 7;
	private static final int GRID_H = 5;
	private static final int GRID_X = 1;
	private static final int GRID_Y = 1;
	private static final int OUT_X = GRID_X + GRID_W * CELL + 24;
	private static final int OUT_Y = GRID_Y + 2 * CELL;

	/** Where a recipe {@code w} wide starts in the 7 wide grid. */
	static int offsetX(int w) {
		return Math.max(0, (GRID_W - w) / 2);
	}

	static int offsetY(int h) {
		return Math.max(0, (GRID_H - h) / 2);
	}

	public WorkbenchRecipeCategory(IGuiHelper gui) {
		super(TYPE,
				Component.translatable("block.realcamera.camera_workbench"),
				gui.createDrawableItemStack(new ItemStack(PhotoMode.CAMERA_WORKBENCH)),
				OUT_X + CELL + 2, GRID_H * CELL + 2);
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<WorkbenchRecipe> holder, IFocusGroup focuses) {
		WorkbenchRecipe recipe = holder.value();
		int w = recipe.gridWidth();
		int h = recipe.gridHeight();
		List<Optional<Ingredient>> ing = recipe.ingredients();
		// The whole 7×5 grid as the workbench has it, the recipe in its middle (James 2026-12-19: a tripod showed as 5×5).
		// WorkbenchTransferInfo lists the menu's slots in this same order.
		int ox = offsetX(w);
		int oy = offsetY(h);
		for (int row = 0; row < GRID_H; row++) {
			for (int col = 0; col < GRID_W; col++) {
				IRecipeSlotBuilder slot = builder
						.addInputSlot(GRID_X + col * CELL, GRID_Y + row * CELL)
						.setStandardSlotBackground();
				int rx = col - ox;
				int ry = row - oy;
				if (rx >= 0 && ry >= 0 && rx < w && ry < h && ry * w + rx < ing.size()) {
					//? if >=1.21.2 {
					ing.get(ry * w + rx).ifPresent(slot::add);
					//?} else
					/*ing.get(ry * w + rx).ifPresent(slot::addIngredients);*/
				}
			}
		}
		builder.addOutputSlot(OUT_X, OUT_Y)
				.setOutputSlotBackground()
				//? if >=1.21.2 {
				.add(recipe.resultStack());
				//?} else
				/*.addItemStack(recipe.resultStack());*/
	}
}
