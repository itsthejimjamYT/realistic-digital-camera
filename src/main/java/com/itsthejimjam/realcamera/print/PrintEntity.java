package com.itsthejimjam.realcamera.print;

import com.itsthejimjam.realcamera.PhotoMode;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

/**
 * A print on a wall. It hangs, pops off and blocks other hangings the way a painting does, and carries its own item. Or it
 * stands on top of a block, leaning back on a leg ({@link Stand}), and falls when that block goes.
 */
public class PrintEntity extends HangingEntity {

	private static final EntityDataAccessor<ItemStack> DATA_ITEM =
			SynchedEntityData.defineId(PrintEntity.class, EntityDataSerializers.ITEM_STACK);
	/** Thickness, as a painting's. */
	public static final float DEPTH = 0.0625F;

	/** A {@link Stand} as a number; 0 = it hangs on a wall. */
	private static final EntityDataAccessor<Integer> DATA_STAND =
			SynchedEntityData.defineId(PrintEntity.class, EntityDataSerializers.INT);

	public PrintEntity(EntityType<? extends PrintEntity> type, Level level) {
		super(type, level);
	}

	public PrintEntity(Level level, BlockPos pos, Direction direction, ItemStack item) {
		super(PhotoMode.PRINT_ENTITY, level, pos);
		this.entityData.set(DATA_ITEM, item);
		setDirection(direction);
	}

	private PrintEntity(Level level, BlockPos pos, Stand stand, ItemStack item) {
		super(PhotoMode.PRINT_ENTITY, level, pos);
		this.entityData.set(DATA_ITEM, item);
		this.entityData.set(DATA_STAND, stand.pack());
		setDirection(stand.facing());
	}

	/**
	 * The print as a click on this side of a block would put it, not in the world yet: on the wall, or standing where the click
	 * was, its front to a player who looks along {@code yaw}. Null under a block.
	 */
	public static PrintEntity at(Level level, BlockPos clicked, Direction face, Vec3 click, float yaw, ItemStack item) {
		if (face == Direction.DOWN) {
			return null;
		}
		if (face != Direction.UP) {
			return new PrintEntity(level, clicked.relative(face), face, item);
		}
		int y = Math.round((float) (click.y - clicked.getY()) * 16.0F);   // a slab's top is within its block, a fence's above
		BlockPos in = clicked.above(Math.floorDiv(y, 16));
		return new PrintEntity(level, in, new Stand(Stand.snap(click.x - in.getX()), Math.floorMod(y, 16),
				Stand.snap(click.z - in.getZ()), Math.floorMod(Math.round((yaw + 180.0F) / Stand.STEP), 16)), item);
	}

	/** How it stands, or null when it hangs. */
	public Stand stand() {
		return Stand.unpack(this.entityData.get(DATA_STAND));
	}

	private void setStand(Stand stand) {
		this.entityData.set(DATA_STAND, stand.pack());
		setDirection(stand.facing());
	}

	/** Right-click turns a standing print by one step, with Shift the other way. */
	@Override
	//? if >=26.1 {
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 where) {
	//?} else
	/*public InteractionResult interact(Player player, InteractionHand hand) {*/
		Stand stand = stand();
		ItemStack held = player.getItemInHand(hand);
		if (stand == null || PhotoMode.isCamera(held) || PhotoMode.isDrone(held)) {
			return InteractionResult.PASS;
		}
		Level level = com.itsthejimjam.realcamera.Worlds.of(this);
		if (!player.mayUseItemAt(this.pos, Direction.UP, held)) {
			return InteractionResult.PASS;
		}
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		Stand next = stand;
		do {   // past the directions where it would stick in a wall
			next = next.turned(player.isSecondaryUseActive() ? -1 : 1);
			setStand(next);
		} while (!survives() && next.turn() != stand.turn());
		playSound(SoundEvents.PAINTING_PLACE, 0.6F, 1.2F);
		return InteractionResult.CONSUME;
	}

	static void tell(Player player, Component text) {
		//? if >=26.1 {
		player.sendOverlayMessage(text);
		//?} else
		/*player.displayClientMessage(text, true);*/
	}

	@Override
	public boolean survives() {
		Stand stand = stand();
		return stand == null ? super.survives() : stand.fits(this, print());
	}

	@Override
	public float rotate(net.minecraft.world.level.block.Rotation rotation) {
		Stand stand = stand();
		float yaw = super.rotate(rotation);
		if (stand != null) {   // (a structure block turns what it places)
			setStand(stand.rotated(rotation));
		}
		return yaw;
	}

	@Override
	public float mirror(net.minecraft.world.level.block.Mirror mirror) {
		Stand stand = stand();
		if (stand == null) {
			return super.mirror(mirror);
		}
		setStand(stand.mirrored(mirror));
		return getYRot();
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
		builder.define(DATA_STAND, 0);
	}
	//?} else {
	/*@Override
	protected void defineSynchedData() {
		this.entityData.define(DATA_ITEM, ItemStack.EMPTY);
		this.entityData.define(DATA_STAND, 0);
	}
	*///?}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (DATA_ITEM.equals(accessor)) {
			recalculateBoundingBox();
		} else if (DATA_STAND.equals(accessor)) {
			Stand stand = stand();
			if (stand != null) {
				setDirection(stand.facing());
			}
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
		if (stand() != null) {
			output.putInt("Stand", this.entityData.get(DATA_STAND));
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		Direction direction = input.read("facing", Direction.LEGACY_ID_CODEC_2D).orElse(Direction.SOUTH);
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_ITEM, input.read("Item", ItemStack.CODEC).orElse(ItemStack.EMPTY));
		this.entityData.set(DATA_STAND, input.getIntOr("Stand", 0));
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
		if (stand() != null) {
			tag.putInt("Stand", this.entityData.get(DATA_STAND));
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
		this.entityData.set(DATA_STAND, tag.contains("Stand") ? tag.getInt("Stand") : 0);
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
		Stand stand = stand();
		if (stand != null) {
			return stand.box(pos, print);
		}
		int w = print == null ? 1 : print.blocksWide();
		int h = print == null ? 1 : print.blocksHigh();
		// an even number of blocks cannot be centred on one: half a block over, as paintings do
		Vec3 centre = towards(towards(towards(Vec3.atCenterOf(pos), direction, -(0.5 - DEPTH / 2.0)),
				direction.getCounterClockWise(), w % 2 == 0 ? 0.5 : 0.0), Direction.UP, h % 2 == 0 ? 0.5 : 0.0);
		boolean alongX = direction.getAxis() == Direction.Axis.X;
		if (print != null && print.size() == 0) {   // it leaves most of its block free
			return AABB.ofSize(centre, alongX ? DEPTH : print.paperWidth(), print.paperHeight(), alongX ? print.paperWidth() : DEPTH);
		}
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
		Stand stand = stand();
		if (stand != null && !com.itsthejimjam.realcamera.Worlds.of(this).isClientSide()) {
			// a structure block gives the middle of the box: the block this is in is the one its foot is in
			setPos(x, y - stand.height(print()) / 2 + 0.001, z);
			return;
		}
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

	/** All of it, with its leg: the box alone is smaller when it stands. */
	public AABB seenBox() {
		AABB box = getBoundingBox();
		return stand() == null ? box : box.inflate(Math.max(box.getYsize(), print() == null ? 0 : print().paperWidth()) / 2);
	}

	//? if <1.21.2 {
	/*@Override
	public AABB getBoundingBoxForCulling() {
		return seenBox();
	}
	*///?}

	@Override
	public ItemStack getPickResult() {
		return getItem().copy();
	}
}
