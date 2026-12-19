package com.itsthejimjam.realcamera;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.ItemStack;

/**
 * realcamera's data on an item: the game's data components from 1.20.5; before them the same values, by the same codecs, in
 * the item's NBT under the component's name (legacy/DataComponentType).
 */
public final class Comp {

	private Comp() {
	}

	public static <T> T get(ItemStack stack, DataComponentType<T> type) {
		//? if >=1.20.5 {
		return stack.get(type);
		//?} else {
		/*net.minecraft.nbt.CompoundTag tag = stack.getTag();
		if (tag == null || !tag.contains(type.key())) {
			return null;
		}
		return type.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get(type.key())).result().orElse(null);
		*///?}
	}

	public static boolean has(ItemStack stack, DataComponentType<?> type) {
		//? if >=1.20.5 {
		return stack.has(type);
		//?} else
		/*return stack.getTag() != null && stack.getTag().contains(type.key());*/
	}

	public static <T> void set(ItemStack stack, DataComponentType<T> type, T value) {
		//? if >=1.20.5 {
		stack.set(type, value);
		//?} else {
		/*if (value == null) {
			remove(stack, type);
			return;
		}
		type.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, value).result()
				.ifPresent(tag -> stack.getOrCreateTag().put(type.key(), tag));
		*///?}
	}

	/** One of the stack (copyWithCount(1), which older versions lack). */
	public static ItemStack one(ItemStack stack) {
		ItemStack copy = stack.copy();
		copy.setCount(1);
		return copy;
	}

	public static void remove(ItemStack stack, DataComponentType<?> type) {
		//? if >=1.20.5 {
		stack.remove(type);
		//?} else
		/*stack.removeTagKey(type.key());*/
	}
}
