package com.itsthejimjam.realcamera.print;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.Comp;
import com.itsthejimjam.realcamera.PhotoMode;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.5
import net.minecraft.world.item.component.TooltipDisplay;

/** A photo album: prints glued in one after the other, each with a line of writing under it. Read by {@code AlbumScreen}. */
public class Album extends Item {

	/** Photos in a full album and letters under one of them (this mod's choice; a shulker box full of full albums must still fit in a message). */
	public static final int MAX_PAGES = 64, MAX_NOTE = 48;

	public record Page(Print print, String note) {
		public static final Codec<Page> CODEC = RecordCodecBuilder.create(i -> i.group(
				Print.CODEC.fieldOf("print").forGetter(Page::print),
				Codec.STRING.optionalFieldOf("note", "").forGetter(Page::note)
		).apply(i, Page::new));

		//? if >=1.20.5 {
		public static final StreamCodec<RegistryFriendlyByteBuf, Page> STREAM_CODEC = StreamCodec.composite(
				Print.STREAM_CODEC, Page::print, ByteBufCodecs.STRING_UTF8, Page::note, Page::new);
		//?}
	}

	public Album(Properties properties) {
		super(properties);
	}

	public static boolean is(ItemStack stack) {
		return stack.getItem() instanceof Album;
	}

	public static List<Page> pages(ItemStack stack) {
		List<Page> pages = Comp.get(stack, PhotoMode.ALBUM_PAGES);
		return pages == null ? List.of() : pages;
	}

	private static void set(ItemStack stack, List<Page> pages) {
		if (pages.isEmpty()) {
			Comp.remove(stack, PhotoMode.ALBUM_PAGES);
		} else {
			Comp.set(stack, PhotoMode.ALBUM_PAGES, List.copyOf(pages));
		}
	}

	public static final int ADD = 0, TAKE = 1, NOTE = 2, MOVE = 3;

	/**
	 * Player to world: a change to the album in the hand. ADD: glue in a print from inventory slot {@code to}. TAKE: page
	 * {@code index} comes out. NOTE: write under it. MOVE: it goes to place {@code to}. {@code seen}: {@link #mark} of the pages the
	 * player saw; with others by now the change could be for another page, and is dropped.
	 */
	public record Edit(boolean offhand, int seen, int what, int index, int to, String note) implements CustomPacketPayload {
		public static final Type<Edit> TYPE = new Type<>(PhotoMode.id("album_edit"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.composite(
				ByteBufCodecs.BOOL, Edit::offhand,
				ByteBufCodecs.VAR_INT, Edit::seen,
				ByteBufCodecs.VAR_INT, Edit::what,
				ByteBufCodecs.VAR_INT, Edit::index,
				ByteBufCodecs.VAR_INT, Edit::to,
				ByteBufCodecs.stringUtf8(MAX_NOTE), Edit::note,
				Edit::new);

		@Override
		public Type<Edit> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Edit.TYPE, Edit.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Edit.TYPE, (payload, context) -> edit(context.player(), payload));
	}

	private static void edit(ServerPlayer player, Edit edit) {
		ItemStack album = player.getItemInHand(edit.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		if (!is(album) || player.isSpectator()) {
			return;
		}
		List<Page> pages = new ArrayList<>(pages(album));
		if (mark(pages) != edit.seen()) {
			return;
		}
		if (edit.what() == ADD) {
			Inventory inv = player.getInventory();
			if (edit.to() < 0 || edit.to() >= Inventory.INVENTORY_SIZE || pages.size() >= MAX_PAGES) {
				return;
			}
			ItemStack stack = inv.getItem(edit.to());
			Print print = stack.getItem() instanceof PrintItem ? Comp.get(stack, PhotoMode.PRINT) : null;
			if (print == null) {
				return;
			}
			pages.add(page(stack));
			set(album, pages);
			stack.shrink(1);
			return;
		}
		List<Page> changed = changed(pages, edit.what(), edit.index(), edit.to(), edit.note());
		if (changed == null) {
			return;
		}
		set(album, changed);
		if (edit.what() == TAKE) {
			ItemStack print = print(pages.get(edit.index()));
			Inventory inv = player.getInventory();
			// (asked first: in creative a full inventory "takes" things and they are gone)
			if (inv.getFreeSlot() < 0 && inv.getSlotWithRemainingSpace(print) < 0 || !inv.add(print)) {
				//? if >=26.3 {
				/*player.drop(print, false, net.minecraft.util.Prediction.SERVER_ONLY);
				*///?} else
				player.drop(print, false);
			}
		}
	}

	/** The pages after a TAKE, NOTE or MOVE; null when there is no such page. */
	public static List<Page> changed(List<Page> before, int what, int index, int to, String note) {
		List<Page> pages = new ArrayList<>(before);
		if (index < 0 || index >= pages.size()) {
			return null;
		}
		if (what == TAKE) {
			pages.remove(index);
		} else if (what == NOTE) {
			pages.set(index, new Page(pages.get(index).print(), clean(note)));
		} else if (what == MOVE && to >= 0 && to < pages.size()) {
			pages.add(to, pages.remove(index));
		} else {
			return null;
		}
		return pages;
	}

	/** A number that is another one when a page is another, or elsewhere, or has something else written under it. */
	public static int mark(List<Page> pages) {
		int mark = pages.size();
		for (Page p : pages) {
			mark = mark * 31 + p.print().photo().hashCode();
			mark = mark * 31 + p.note().hashCode();
		}
		return mark;
	}

	/** The page this print makes. */
	public static Page page(ItemStack print) {
		return new Page(Comp.get(print, PhotoMode.PRINT), name(print));
	}

	private static String clean(String note) {
		StringBuilder out = new StringBuilder();
		note.strip().chars().filter(c -> c >= 32 && c != 127 && c != '\u00a7').forEach(c -> out.append((char) c));
		return out.length() > MAX_NOTE ? out.substring(0, MAX_NOTE) : out.toString();
	}

	/** A print named on an anvil has its name written under it; taken out again, what is under it is its name. */
	private static String name(ItemStack print) {
		//? if >=1.20.5 {
		Component name = print.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
		return name == null ? "" : clean(name.getString());
		//?} else
		/*return print.hasCustomHoverName() ? clean(print.getHoverName().getString()) : "";*/
	}

	private static ItemStack print(Page page) {
		ItemStack print = new ItemStack(PhotoMode.PRINT_ITEM);
		Comp.set(print, PhotoMode.PRINT, page.print());
		if (!page.note().isEmpty()) {
			Component name = Component.literal(page.note());
			//? if >=1.20.5 {
			print.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
			//?} else
			/*print.setHoverName(name);*/
		}
		return print;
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
		builder.accept(Component.translatable("item.realcamera.card.photos", pages(stack).size(), MAX_PAGES)
				.withStyle(ChatFormatting.GRAY));
	}
}
