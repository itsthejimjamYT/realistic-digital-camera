package com.itsthejimjam.realcamera.menu;

import java.util.List;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.block.TripodBlock;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The camera-body loadout: a lens, a filter and a memory card slot, backed by the held body's
 * {@link PhotoMode#LOADOUT} component. The camera is the one truth: every change is written to it at once, and what
 * changes in it meanwhile (a photo that lands on its card, another player at the same stand) is read back every tick.
 * (Up to 1.1.1 it was written only as the menu closed, to whatever camera was in the hand by then: gear doubled or gone.) The
 * tripod is a placeable block, not a loadout item. A drone opens the same menu with only its card slot.
 */
public class CameraBodyMenu extends AbstractContainerMenu {

	private static final int GEAR_SLOTS = PhotoMode.LOADOUT_SLOTS;

	/** Slot x positions, shared with {@code CameraBodyScreen}. */
	public static final int[] SLOT_X = {35, 80, 125};
	public static final int SLOT_Y = 35;

	private final SimpleContainer gear = new SimpleContainer(GEAR_SLOTS) {
		@Override
		public void setChanged() {
			super.setChanged();
			saveToBody();
		}
	};
	/** World side: the very stack in the hand this menu was opened on; empty on the player's side and for a stand. */
	private final ItemStack body;
	/** The slots are being filled from the camera: nothing to write back. */
	private boolean filling = true;
	private final Player player;
	/** Non-null: edit the camera body mounted on this tripod instead of the held one. */
	private final BlockPos tripodPos;
	/** A drone: only the card slot is there. */
	private final boolean drone;

	public boolean drone() {
		return drone;
	}

	/** Client factory (empty; slots sync from the server). */
	public CameraBodyMenu(int id, Inventory playerInv) {
		this(id, playerInv, ItemStack.EMPTY, null);
	}

	/** Server factory — the held camera body. */
	public CameraBodyMenu(int id, Inventory playerInv, ItemStack cameraBody) {
		this(id, playerInv, cameraBody, null);
	}

	/** Server factory — the camera body on a placed tripod. */
	public CameraBodyMenu(int id, Inventory playerInv, BlockPos tripodPos) {
		this(id, playerInv, cameraOn(playerInv.player, tripodPos), tripodPos);
	}

	private CameraBodyMenu(int id, Inventory playerInv, ItemStack cameraBody, BlockPos tripodPos) {
		super(PhotoMode.CAMERA_BODY_MENU, id);
		this.player = playerInv.player;
		this.tripodPos = tripodPos;
		this.body = tripodPos == null ? cameraBody : ItemStack.EMPTY;
		// the player's side is handed no camera: it goes by what is in the hand
		this.drone = tripodPos == null && PhotoMode.isDrone(cameraBody.isEmpty() ? playerInv.player.getMainHandItem() : cameraBody);
		if (!cameraBody.isEmpty()) {
			var contents = PhotoMode.loadoutContents(cameraBody);
			for (int i = 0; i < GEAR_SLOTS; i++) {
				gear.setItem(i, contents.get(i));
			}
		}

		for (int i = 0; i < GEAR_SLOTS; i++) {
			addSlot(gearSlot(i));
		}

		addStandardInventorySlots(playerInv, 8, 84);
		filling = false;
	}

	private boolean playersSide() {
		return player == null || com.itsthejimjam.realcamera.Worlds.of(player).isClientSide();
	}

	/** World side: the camera as it is now, or empty when it is no longer where the menu was opened on it. */
	private ItemStack camera() {
		if (tripodPos != null) {
			ItemStack on = cameraOn(player, tripodPos);
			return PhotoMode.isCameraBody(on) ? on : ItemStack.EMPTY;
		}
		return !body.isEmpty() && player.getMainHandItem() == body ? body : ItemStack.EMPTY;
	}

	/** May gear go in or out? Not once the camera has left the hand or the stand (the menu closes at the next tick). */
	private boolean live() {
		if (playersSide()) {
			return true;
		}
		ItemStack camera = camera();
		if (camera.isEmpty()) {
			return false;
		}
		var now = PhotoMode.loadoutContents(camera);
		filling = true;
		for (int i = 0; i < GEAR_SLOTS; i++) {
			if (!ItemStack.matches(gear.getItem(i), now.get(i))) {
				gear.setItem(i, now.get(i));
			}
		}
		filling = false;
		return true;
	}

	@Override
	//? if >=26.1 {
	public void clicked(int slot, int button, net.minecraft.world.inventory.ContainerInput how, Player p) {
	//?} else
	/*public void clicked(int slot, int button, net.minecraft.world.inventory.ClickType how, Player p) {*/
		live();   // on what is in the camera now, not at the last tick
		super.clicked(slot, button, how, p);
	}

	@Override
	public void broadcastChanges() {
		live();
		super.broadcastChanges();
	}

	private static ItemStack cameraOn(Player p, BlockPos pos) {
		return com.itsthejimjam.realcamera.Worlds.of(p).getBlockEntity(pos) instanceof TripodBlockEntity be ? be.getCamera() : ItemStack.EMPTY;
	}

	private Slot gearSlot(int idx) {
		boolean used = !drone || idx == PhotoMode.SLOT_CARD;
		//? if >=26.4 {
		/*return new Slot(gear, idx, drone ? SLOT_X[1] : SLOT_X[idx], SLOT_Y, Slot.Section.CONTAINER) {
		*///?} else
		return new Slot(gear, idx, drone ? SLOT_X[1] : SLOT_X[idx], SLOT_Y) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return used && PhotoMode.loadoutSlot(stack) == idx && live();
			}

			@Override
			public boolean mayPickup(Player p) {
				return live();
			}

			@Override
			public boolean isActive() {
				return used;
			}

			@Override
			public int getMaxStackSize() {
				return 1;
			}
		};
	}

	private void saveToBody() {
		if (filling || playersSide()) {
			return;
		}
		List<ItemStack> load = List.of(gear.getItem(0), gear.getItem(1), gear.getItem(2));

		if (tripodPos != null) {
			if (com.itsthejimjam.realcamera.Worlds.of(player).getBlockEntity(tripodPos) instanceof TripodBlockEntity be
					&& PhotoMode.isCameraBody(be.getCamera())) {
				ItemStack cam = be.getCamera().copy();
				PhotoMode.setLoadout(cam, load);
				be.setCamera(cam);
				BlockState st = com.itsthejimjam.realcamera.Worlds.of(player).getBlockState(tripodPos);
				if (st.is(PhotoMode.TRIPOD)) {
					com.itsthejimjam.realcamera.Worlds.of(player).setBlock(tripodPos, st.setValue(TripodBlock.BARREL, TripodBlock.barrelFor(cam)), 3);
				}
			}
			return;
		}

		if (!camera().isEmpty()) {
			PhotoMode.setLoadout(body, load);
		}
	}

	@Override
	public boolean stillValid(Player p) {
		if (tripodPos != null) {
			BlockState st = com.itsthejimjam.realcamera.Worlds.of(p).getBlockState(tripodPos);
			return st.is(PhotoMode.TRIPOD) && st.getValue(TripodBlock.MOUNTED)
					&& p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(tripodPos)) < 96.0;
		}
		return playersSide() ? PhotoMode.hasLoadout(p.getMainHandItem()) : !camera().isEmpty();
	}

	@Override
	public ItemStack quickMoveStack(Player p, int index) {
		ItemStack moved = ItemStack.EMPTY;
		Slot slot = this.slots.get(index);
		if (slot == null || !live() || !slot.hasItem()) {
			return moved;
		}
		ItemStack inSlot = slot.getItem();
		moved = inSlot.copy();

		int invStart = GEAR_SLOTS;
		int invEnd = this.slots.size();
		if (index < GEAR_SLOTS) {
			if (!moveItemStackTo(inSlot, invStart, invEnd, true)) {
				return ItemStack.EMPTY;
			}
		} else {
			int dest = PhotoMode.loadoutSlot(inSlot);
			if (dest < 0 || this.slots.get(dest).hasItem() || !this.slots.get(dest).mayPlace(inSlot)) {
				return ItemStack.EMPTY;
			}
			this.slots.get(dest).set(inSlot.split(1));   // (before 1.20.5 moveItemStackTo piles up a whole stack of filters)
		}

		if (inSlot.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return moved;
	}
}
