package com.itsthejimjam.realcamera.print;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
//? if >=1.21.11 {
import net.minecraft.world.level.gamerules.GameRules;
//?} else
/*import net.minecraft.world.level.GameRules;*/
//? if >=1.21.6
import net.minecraft.world.level.storage.ValueInput;
//? if >=1.21.6
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A print on a wall. It hangs, pops off and blocks other hangings the way a painting does, and carries its own item. */
public class PrintEntity extends HangingEntity {

	private static final EntityDataAccessor<ItemStack> DATA_ITEM =
			SynchedEntityData.defineId(PrintEntity.class, EntityDataSerializers.ITEM_STACK);
	/** Thickness, as a painting's. */
	public static final float DEPTH = 0.0625F;

	public PrintEntity(EntityType<? extends PrintEntity> type, Level level) {
		super(type, level);
	}

	public PrintEntity(Level level, BlockPos pos, Direction direction, ItemStack item) {
		super(PhotoMode.PRINT_ENTITY, level, pos);
		this.entityData.set(DATA_ITEM, item);
		setDirection(direction);
	}

	public ItemStack getItem() {
		return this.entityData.get(DATA_ITEM);
	}

	/** The print, or null until its item has arrived. */
	public Print print() {
		return com.itsthejimjam.realcamera.Comp.get(getItem(), PhotoMode.PRINT);
	}

	//? if >=1.20.5 {
	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		//? if >=1.21.5
		super.defineSynchedData(builder);
		builder.define(DATA_ITEM, ItemStack.EMPTY);
	}
	//?} else {
	/*@Override
	protected void defineSynchedData() {
		this.entityData.define(DATA_ITEM, ItemStack.EMPTY);
	}
	*///?}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_ITEM.equals(accessor)) {
			recalculateBoundingBox();
		}
	}

	//? if >=1.21.6 {
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.store("facing", Direction.LEGACY_ID_CODEC_2D, getDirection());
		super.addAdditionalSaveData(output);
		if (!getItem().isEmpty()) {
			output.store("Item", ItemStack.CODEC, getItem());
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		Direction direction = input.read("facing", Direction.LEGACY_ID_CODEC_2D).orElse(Direction.SOUTH);
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_ITEM, input.read("Item", ItemStack.CODEC).orElse(ItemStack.EMPTY));
		setDirection(direction);
	}
	//?} else {
	/*// "facing" as the game's own painting writes it before 1.21.6
	@Override
	public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
		tag.putByte("facing", (byte) getDirection().get2DDataValue());
		super.addAdditionalSaveData(tag);
		if (!getItem().isEmpty()) {
			//? if >=1.20.5 {
			tag.put("Item", getItem().save(registryAccess()));
			//?} else
			/^tag.put("Item", getItem().save(new net.minecraft.nbt.CompoundTag()));^/
		}
	}

	@Override
	public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
		Direction direction = Direction.from2DDataValue(tag.getByte("facing"));
		super.readAdditionalSaveData(tag);
		//? if >=1.20.5 {
		this.entityData.set(DATA_ITEM, tag.contains("Item")
				? ItemStack.parseOptional(registryAccess(), tag.getCompound("Item")) : ItemStack.EMPTY);
		//?} else
		/^this.entityData.set(DATA_ITEM, tag.contains("Item") ? ItemStack.of(tag.getCompound("Item")) : ItemStack.EMPTY);^/
		setDirection(direction);
	}
	*///?}

	//? if <1.21 {
	/*// before 1.21 the hanging entity's own box comes from getWidth / getHeight in pixels; the print sets it as 1.21 does
	// (BlockAttachedEntity.recalculateBoundingBox), and the pixel sizes still serve survives()
	@Override
	protected void recalculateBoundingBox() {
		if (this.direction == null) {
			return;
		}
		AABB box = calculateBoundingBox(this.pos, this.direction);
		Vec3 centre = box.getCenter();
		setPosRaw(centre.x, centre.y, centre.z);
		setBoundingBox(box);
	}

	@Override
	public int getWidth() {
		Print print = print();
		return 16 * (print == null ? 1 : print.blocksWide());
	}

	@Override
	public int getHeight() {
		Print print = print();
		return 16 * (print == null ? 1 : print.blocksHigh());
	}
	*///?}

	/** (Vec3.relative, which 1.18.2 lacks.) */
	private static Vec3 towards(Vec3 from, Direction direction, double by) {
		return from.add(direction.getStepX() * by, direction.getStepY() * by, direction.getStepZ() * by);
	}

	//? if >=1.21
	@Override
	protected AABB calculateBoundingBox(BlockPos pos, Direction direction) {
		Print print = print();
		int w = print == null ? 1 : print.blocksWide();
		int h = print == null ? 1 : print.blocksHigh();
		// an even number of blocks cannot be centred on one: half a block over, as paintings do
		Vec3 centre = towards(towards(towards(Vec3.atCenterOf(pos), direction, -(0.5 - DEPTH / 2.0)),
				direction.getCounterClockWise(), w % 2 == 0 ? 0.5 : 0.0), Direction.UP, h % 2 == 0 ? 0.5 : 0.0);
		boolean alongX = direction.getAxis() == Direction.Axis.X;
		return AABB.ofSize(centre, alongX ? DEPTH : w, h, alongX ? w : DEPTH);
	}

	@Override
	//? if >=1.21.2 {
	public void dropItem(ServerLevel level, Entity causedBy) {
	//?} else {
	/*public void dropItem(Entity causedBy) {
		if (!(com.itsthejimjam.realcamera.Worlds.of(this) instanceof ServerLevel level)) {
			return;
		}
	*///?}
		//? if >=1.21.11 {
		if (level.getGameRules().get(GameRules.ENTITY_DROPS)) {
		//?} else
		/*if (level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {*/
			playSound(SoundEvents.PAINTING_BREAK, 1.0F, 1.0F);
			if (!(causedBy instanceof Player player && player.hasInfiniteMaterials()) && !getItem().isEmpty()) {
				//? if >=1.21.2 {
				spawnAtLocation(level, getItem().copy());
				//?} else
				/*spawnAtLocation(getItem().copy());*/
			}
		}
	}

	@Override
	public void playPlacementSound() {
		playSound(SoundEvents.PAINTING_PLACE, 1.0F, 1.0F);
	}

	@Override
	public void snapTo(double x, double y, double z, float yRot, float xRot) {
		setPos(x, y, z);
	}

	//? if >=1.19
	@Override
	public Vec3 trackingPosition() {
		return Vec3.atLowerCornerOf(this.pos);
	}

	@Override
	//? if >=1.21 {
	public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity serverEntity) {
	//?} else
	/*public Packet<ClientGamePacketListener> getAddEntityPacket() {*/
		//? if >=1.19 {
		return new ClientboundAddEntityPacket(this, getDirection().get3DDataValue(), getPos());
		//?} else
		/*return new ClientboundAddEntityPacket(this, getType(), getDirection().get3DDataValue(), getPos());*/
	}

	@Override
	public void recreateFromPacket(ClientboundAddEntityPacket packet) {
		super.recreateFromPacket(packet);
		setDirection(Direction.from3DDataValue(packet.getData()));
	}

	@Override
	public ItemStack getPickResult() {
		return getItem().copy();
	}
}
