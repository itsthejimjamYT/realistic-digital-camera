package com.itsthejimjam.realcamera.menu;

import java.util.UUID;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.card.MemoryCard;
import com.itsthejimjam.realcamera.print.PhotoStore;
import com.itsthejimjam.realcamera.print.Print;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The editing station: a memory card with photos (or the camera or drone it is in), paper and a dye or a block for the frame go in, the photo picked on the screen comes out as a print. */
public class EditingStationMenu extends AbstractContainerMenu {

	public static final int PAPER = 0;
	/** The frame: a dye or a block. */
	public static final int FRAME = 1;
	public static final int OUT = 2;
	public static final int CARD = 3;
	private static final int SLOTS = 4;

	/** Layout shared with {@code EditingStationScreen}. */
	public static final int W = 300;
	public static final int H = 240;
	public static final int SIDE_X = 186;
	public static final int INV_X = 8;
	public static final int INV_Y = 152;
	public static final int[] SLOT_X = {SIDE_X + 2, SIDE_X + 44, SIDE_X + 86, SIDE_X + 4};
	public static final int[] SLOT_Y = {INV_Y, INV_Y, INV_Y, INV_Y + 36};

	private final SimpleContainer items = new SimpleContainer(SLOTS);
	private final ContainerLevelAccess access;

	public EditingStationMenu(int id, Inventory inv) {
		this(id, inv, ContainerLevelAccess.NULL);
	}

	public EditingStationMenu(int id, Inventory inv, ContainerLevelAccess access) {
		super(PhotoMode.EDITING_STATION_MENU, id);
		this.access = access;
		addSlot(slot(PAPER, stack -> stack.is(Items.PAPER)));
		addSlot(slot(FRAME, Print::isFrame));
		addSlot(slot(OUT, stack -> false));
		addSlot(slot(CARD, stack -> !MemoryCard.in(stack).isEmpty()));
		addStandardInventorySlots(inv, INV_X, INV_Y);
	}

	private Slot slot(int index, java.util.function.Predicate<ItemStack> accepts) {
		//? if >=26.4 {
		/*return new Slot(items, index, SLOT_X[index], SLOT_Y[index], Slot.Section.INPUT) {
		*///?} else
		return new Slot(items, index, SLOT_X[index], SLOT_Y[index]) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return accepts.test(stack);
			}
		};
	}

	// read through the slots: those are what the server keeps in step on the player's side

	public int paper() {
		return this.slots.get(PAPER).getItem().getCount();
	}

	public int frame() {
		return this.slots.get(FRAME).getItem().getCount();
	}

	/** The memory card in the station, also when it is inside a camera or drone (then a copy: to read only), or empty. */
	public ItemStack card() {
		return MemoryCard.in(holder());
	}

	/** What lies in the card slot: a memory card, or a camera or drone with one in it. */
	public ItemStack holder() {
		return this.slots.get(CARD).getItem();
	}

	/** Server: free one place on the card, or all of them (empty name = format). The player's game deletes the files. */
	public void removePhoto(String name) {
		if (MemoryCard.change(holder(), card -> MemoryCard.erase(card, name))) {
			this.slots.get(CARD).setChanged();
			broadcastChanges();
		}
	}

	public boolean outputFree() {
		return !this.slots.get(OUT).hasItem();
	}

	/** Server: take the paper and the dye or blocks, keep the picture with the world, put the print in the output. */
	public void print(ServerPlayer player, int size, byte[] jpeg) {
		int[] px = PhotoStore.checkedSize(jpeg);
		if (px == null || size < 1 || size > Print.MAX_SIZE || !outputFree()) {
			return;
		}
		int paper = Print.paperFor(px[0], px[1], size);
		int frame = Print.frameFor(px[0], px[1], size);
		boolean free = player.hasInfiniteMaterials();
		if (!free && (paper() < paper || frame() < frame)) {
			return;
		}
		UUID id = PhotoStore.idOf(jpeg);
		try {
			PhotoStore.save(com.itsthejimjam.realcamera.Worlds.of(player).getServer(), id, jpeg);
		} catch (Exception e) {
			PhotoMode.LOGGER.error("[Photo Mode] could not store the printed photo", e);
			return;   // nothing taken
		}
		ItemStack made = this.slots.get(FRAME).getItem();
		String frameOf = made.isEmpty() ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(made.getItem()).toString();
		if (!free) {
			items.removeItem(PAPER, paper);
			items.removeItem(FRAME, frame);
		}
		ItemStack out = new ItemStack(PhotoMode.PRINT_ITEM);
		//? if >=1.21.9 {
		String by = player.getGameProfile().name();
		//?} else
		/*String by = player.getGameProfile().getName();*/
		com.itsthejimjam.realcamera.Comp.set(out, PhotoMode.PRINT, new Print(id, px[0], px[1], size, by,
				com.itsthejimjam.realcamera.Worlds.of(player).getServer().overworld().getGameTime() / 24000L + 1, frameOf));
		items.setItem(OUT, out);
		access.execute((level, pos) -> level.playSound(null, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
				SoundSource.BLOCKS, 1.0f, 1.0f));
		broadcastChanges();
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		access.execute((level, pos) -> clearContainer(player, items));
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, PhotoMode.EDITING_STATION);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = this.slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack in = slot.getItem();
		ItemStack before = in.copy();
		boolean moved;
		if (index < SLOTS) {
			moved = moveItemStackTo(in, SLOTS, this.slots.size(), true);
		} else if (in.is(Items.PAPER)) {
			moved = moveItemStackTo(in, PAPER, PAPER + 1, false);
		} else if (!MemoryCard.in(in).isEmpty()) {
			moved = moveItemStackTo(in, CARD, CARD + 1, false);
		} else {
			moved = Print.isFrame(in) && moveItemStackTo(in, FRAME, FRAME + 1, false);
		}
		if (!moved) {
			return ItemStack.EMPTY;
		}
		if (in.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return before;
	}
}
