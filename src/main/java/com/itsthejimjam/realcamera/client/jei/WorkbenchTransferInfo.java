package com.itsthejimjam.realcamera.client.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.menu.WorkbenchMenu;
import com.itsthejimjam.realcamera.recipe.WorkbenchRecipe;

import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
//? if >=1.21.2 {
import mezz.jei.api.recipe.types.IRecipeType;
//?} else
/*import mezz.jei.api.recipe.RecipeType;*/

import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Powers the JEI "+" transfer button on the Camera Workbench category — one click lays a
 * recipe out in the live crafting grid from the player's inventory.
 *
 * <p>The category shows the whole 7×5 grid with the recipe in its middle, so the recipe's slots are the
 * menu's 35 grid slots in the same order.
 */
public final class WorkbenchTransferInfo
		implements IRecipeTransferInfo<WorkbenchMenu, RecipeHolder<WorkbenchRecipe>> {

	/** Menu slot 0 is the result; the 7×5 craft grid is slots 1..35; inventory follows. */
	private static final int CRAFT_START = 1;
	private static final int INV_START = CRAFT_START + WorkbenchMenu.GRID_W * WorkbenchMenu.GRID_H;

	@Override
	public Class<? extends WorkbenchMenu> getContainerClass() {
		return WorkbenchMenu.class;
	}

	@Override
	public Optional<MenuType<WorkbenchMenu>> getMenuType() {
		return Optional.of(PhotoMode.WORKBENCH_MENU);
	}

	@Override
	//? if >=1.21.2 {
	public IRecipeType<RecipeHolder<WorkbenchRecipe>> getRecipeType() {
	//?} else
	/*public RecipeType<RecipeHolder<WorkbenchRecipe>> getRecipeType() {*/
		return WorkbenchRecipeCategory.TYPE;
	}

	@Override
	public boolean canHandle(WorkbenchMenu menu, RecipeHolder<WorkbenchRecipe> holder) {
		WorkbenchRecipe r = holder.value();
		return r.gridWidth() <= WorkbenchMenu.GRID_W && r.gridHeight() <= WorkbenchMenu.GRID_H;
	}

	@Override
	public List<Slot> getRecipeSlots(WorkbenchMenu menu, RecipeHolder<WorkbenchRecipe> holder) {
		// every cell of the grid, in the order WorkbenchRecipeCategory shows them
		int cells = WorkbenchMenu.GRID_W * WorkbenchMenu.GRID_H;
		List<Slot> out = new ArrayList<>(cells);
		for (int i = 0; i < cells; i++) {
			out.add(menu.getSlot(CRAFT_START + i));
		}
		return out;
	}

	@Override
	public List<Slot> getInventorySlots(WorkbenchMenu menu, RecipeHolder<WorkbenchRecipe> holder) {
		List<Slot> out = new ArrayList<>(menu.slots.size() - INV_START);
		for (int i = INV_START; i < menu.slots.size(); i++) {
			out.add(menu.getSlot(i));
		}
		return out;
	}
}
