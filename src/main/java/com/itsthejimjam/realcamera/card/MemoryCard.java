package com.itsthejimjam.realcamera.card;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.5
import net.minecraft.world.item.component.TooltipDisplay;

/** A memory card: the names of the photos taken on it, up to its size. The pictures themselves are kept with the world. */
public class MemoryCard extends Item {

	/** Longest file name a card keeps. */
	public static final int MAX_NAME = 160;

	private final int capacity;

	public MemoryCard(Properties properties, int capacity) {
		super(properties);
		this.capacity = capacity;
	}

	public static boolean is(ItemStack stack) {
		return stack.getItem() instanceof MemoryCard;
	}

	/** The card itself, or a copy of the one inside a camera body or a drone; empty when there is none. */
	public static ItemStack in(ItemStack stack) {
		return is(stack) ? stack : PhotoMode.hasLoadout(stack) ? PhotoMode.loadoutCard(stack) : ItemStack.EMPTY;
	}

	/** Change this card, or the one inside this camera body or drone; false when there is none. */
	public static boolean change(ItemStack stack, java.util.function.Consumer<ItemStack> change) {
		if (is(stack)) {
			change.accept(stack);
			return true;
		}
		ItemStack card = in(stack).copy();
		if (card.isEmpty()) {
			return false;
		}
		change.accept(card);
		var gear = PhotoMode.loadoutContents(stack);
		gear.set(PhotoMode.SLOT_CARD, card);
		PhotoMode.setLoadout(stack, gear);
		return true;
	}

	/** How many photos this card holds (0 for anything that is not a card). */
	public static int capacity(ItemStack stack) {
		return stack.getItem() instanceof MemoryCard c ? c.capacity : 0;
	}

	/** File names of the photos on it, oldest first. */
	public static List<String> photos(ItemStack stack) {
		List<String> photos = com.itsthejimjam.realcamera.Comp.get(stack, PhotoMode.CARD_PHOTOS);
		return photos == null ? List.of() : photos;
	}

	public static int room(ItemStack stack) {
		return Math.max(0, capacity(stack) - photos(stack).size());
	}

	/** Put a photo on the card. The shutter checks the room beforehand, so a photo that was taken is never turned away here. */
	public static void add(ItemStack stack, String name) {
		List<String> now = new ArrayList<>(photos(stack));
		if (!now.contains(name)) {
			now.add(name);
			com.itsthejimjam.realcamera.Comp.set(stack, PhotoMode.CARD_PHOTOS, List.copyOf(now));
		}
	}

	public static void remove(ItemStack stack, String name) {
		List<String> now = new ArrayList<>(photos(stack));
		if (now.remove(name)) {
			if (now.isEmpty()) {
				com.itsthejimjam.realcamera.Comp.remove(stack, PhotoMode.CARD_PHOTOS);
			} else {
				com.itsthejimjam.realcamera.Comp.set(stack, PhotoMode.CARD_PHOTOS, List.copyOf(now));
			}
		}
	}

	/** Take one photo off the card, or with an empty name all of them (format). */
	public static void erase(ItemStack stack, String name) {
		if (name.isEmpty()) {
			com.itsthejimjam.realcamera.Comp.remove(stack, PhotoMode.CARD_PHOTOS);
		} else {
			remove(stack, name);
		}
	}

	/** A plain file name: no folders in it, a photo's ending. */
	public static boolean goodName(String name) {
		return !name.isEmpty() && name.length() <= MAX_NAME && name.chars().noneMatch(c -> c < 32 || "/\\:".indexOf(c) >= 0)
				&& (name.endsWith(".png") || name.endsWith(".jpg"));
	}

	/** A bigger card made from a smaller one keeps its photos and its name. */
	public static void copyContents(ItemStack from, ItemStack to) {
		if (com.itsthejimjam.realcamera.Comp.has(from, PhotoMode.CARD_PHOTOS)) {
			com.itsthejimjam.realcamera.Comp.set(to, PhotoMode.CARD_PHOTOS, com.itsthejimjam.realcamera.Comp.get(from, PhotoMode.CARD_PHOTOS));
		}
		//? if >=1.20.5 {
		if (from.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
			to.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, from.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME));
		}
		//?} else {
		/*if (from.hasCustomHoverName()) {
			to.setHoverName(from.getHoverName());
		}
		*///?}
	}

	@Override
	//? if >=1.21.5 {
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
			Consumer<Component> builder, TooltipFlag flag) {
	//?} else if >=1.20.5 {
	/*public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
		Consumer<Component> builder = tooltip::add;
	*///?} else {
	/*public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, java.util.List<Component> tooltip, TooltipFlag flag) {
		Consumer<Component> builder = tooltip::add;
	*///?}
		builder.accept(Component.translatable("item.realcamera.card.photos", photos(stack).size(), capacity)
				.withStyle(ChatFormatting.GRAY));
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return !photos(stack).isEmpty();
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.max(1, Math.min(13, Math.round(13.0f * photos(stack).size() / capacity)));
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return room(stack) == 0 ? 0xFFE0523C : 0xFF4DA3FF;
	}
}
