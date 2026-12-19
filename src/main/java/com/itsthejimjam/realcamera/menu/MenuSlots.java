package com.itsthejimjam.realcamera.menu;

import java.util.function.Consumer;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The player's inventory and hotbar slots, as the game's addStandardInventorySlots lays them out from 1.21.2. */
public final class MenuSlots {

	private MenuSlots() {
	}

	public static void inventory(Consumer<Slot> add, Inventory inv, int x, int y) {
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				add.accept(new Slot(inv, col + row * 9 + 9, x + col * 18, y + row * 18));
			}
		}
		for (int col = 0; col < 9; col++) {
			add.accept(new Slot(inv, col, x + col * 18, y + 58));
		}
	}
}
