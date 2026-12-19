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
 * {@link PhotoMode#LOADOUT} component. Contents write straight back to the item whenever
 * a slot changes and again when the screen closes, so the loadout survives a crash. The
 * tripod is a placeable block, not a loadout item. A drone opens the same menu with only its card slot.
 */
public class CameraBodyMenu extends AbstractContainerMenu {

	private static final int GEAR_SLOTS = PhotoMode.LOADOUT_SLOTS;

	/** Slot x positions, shared with {@code CameraBodyScreen}. */
	public static final int[] SLOT_X = {35, 80, 125};
	public static final int SLOT_Y = 35;

	private final SimpleContainer gear = new SimpleContainer(GEAR_SLOTS);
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
				return used && PhotoMode.loadoutSlot(stack) == idx;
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

	@Override
	public void slotsChanged(Container container) {
		super.slotsChanged(container);
		saveToBody();
	}

	@Override
	public void removed(Player p) {
		super.removed(p);
		saveToBody();
	}

	private void saveToBody() {
		if (player == null || com.itsthejimjam.realcamera.Worlds.of(player).isClientSide()) {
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

		ItemStack body = player.getMainHandItem();
		if (drone ? PhotoMode.isDrone(body) : PhotoMode.isCameraBody(body)) {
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
		return drone ? PhotoMode.isDrone(p.getMainHandItem()) : PhotoMode.isCameraBody(p.getMainHandItem());
	}

	@Override
	public ItemStack quickMoveStack(Player p, int index) {
		ItemStack moved = ItemStack.EMPTY;
		Slot slot = this.slots.get(index);
		if (slot == null || !slot.hasItem()) {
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
			if (dest < 0 || drone && dest != PhotoMode.SLOT_CARD || !moveItemStackTo(inSlot, dest, dest + 1, false)) {
				return ItemStack.EMPTY;
			}
		}

		if (inSlot.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return moved;
	}
}
