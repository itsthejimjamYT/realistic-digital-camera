package com.itsthejimjam.realcamera.block;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.core.BlockPos;
//? if >=1.20.5
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.6 {
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//?}

/** Holds the camera body mounted on a tripod (its full item + components), synced to
 *  the client so photo mode can read the loadout when you climb behind it. */
public class TripodBlockEntity extends BlockEntity {

	private ItemStack camera = ItemStack.EMPTY;

	public TripodBlockEntity(BlockPos pos, BlockState state) {
		super(PhotoMode.TRIPOD_BE, pos, state);
	}

	//? if forge && <1.20 {
	/*// Forge's own box for a block without collision is infinite, and before 1.20 its view test fails on that at some camera
	// angles (GH-9321, handled in 1.20.1's Frustum.isVisible): the tripod vanished. The stand is two blocks tall; two more on
	// every side hold a long lens.
	@Override
	public net.minecraft.world.phys.AABB getRenderBoundingBox() {
		return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0, 1, 0).inflate(2);
	}
	*///?}

	public ItemStack getCamera() {
		return camera;
	}

	public void setCamera(ItemStack stack) {
		this.camera = stack;
		setChanged();
		if (level != null) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
		}
	}

	//? if >=1.21.5 {
	/** However the stand goes (a creeper, a command ...): its camera drops, as a chest's things do. Before 1.21.5: TripodBlock.onRemove. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level != null) {
			TripodBlock.popCamera(level, pos);
		}
		super.preRemoveSideEffects(pos, state);
	}
	//?}

	//? if >=1.21.6 {
	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		this.camera = input.read("Camera", ItemStack.CODEC).orElse(ItemStack.EMPTY);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!camera.isEmpty()) {
			output.store("Camera", ItemStack.CODEC, camera);
		}
	}
	//?} else if >=1.20.5 {
	/*// the same "Camera" entry as the 1.21.1 port of this mod
	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		this.camera = tag.contains("Camera") ? ItemStack.parseOptional(registries, tag.getCompound("Camera")) : ItemStack.EMPTY;
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (!camera.isEmpty()) {
			tag.put("Camera", camera.save(registries));
		}
	}
	*///?} else {
	/*@Override
	public void load(CompoundTag tag) {
		super.load(tag);
		this.camera = tag.contains("Camera") ? ItemStack.of(tag.getCompound("Camera")) : ItemStack.EMPTY;
	}

	@Override
	protected void saveAdditional(CompoundTag tag) {
		super.saveAdditional(tag);
		if (!camera.isEmpty()) {
			tag.put("Camera", camera.save(new CompoundTag()));
		}
	}
	*///?}

	@Override
	public ClientboundBlockEntityDataPacket getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	//? if >=26.4 {
	/*public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) {
	*///?} else if >=1.20.5 {
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
	//?} else
	/*public CompoundTag getUpdateTag() {*/
		//? if >=1.20.5 {
		return saveCustomOnly(registries);
		//?} else
		/*return saveWithoutMetadata();*/
	}
}
