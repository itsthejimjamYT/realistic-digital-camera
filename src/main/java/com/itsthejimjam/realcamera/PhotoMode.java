package com.itsthejimjam.realcamera;

import java.util.LinkedHashMap;
import java.util.Map;

import com.itsthejimjam.realcamera.block.CameraWorkbenchBlock;
import com.itsthejimjam.realcamera.block.TripodBlock;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;
import com.itsthejimjam.realcamera.menu.CameraBodyMenu;
import com.itsthejimjam.realcamera.menu.WorkbenchMenu;
import com.itsthejimjam.realcamera.recipe.WorkbenchRecipe;

//? if fabric {
import net.fabricmc.api.ModInitializer;
//? if >=1.19.3
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
//?}
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.core.Registry;
import net.minecraft.world.entity.EntityType;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
//? if >=1.19.3
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
//? if >=1.19.3
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//? if >=1.20.5
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//? if fabric {
public class PhotoMode implements ModInitializer {
//?} else
/*public class PhotoMode {*/
	public static final String MOD_ID = "realcamera";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final Map<Item, LensSpec> LENS_SPECS = new LinkedHashMap<>();
	private static final Map<Item, FilterSpec> FILTER_SPECS = new LinkedHashMap<>();

	// --- data component: the camera body's installed lens (slot 0), filter (slot 1) and memory card (slot 2) ---
	//? if >=1.20.5 {
	public static final DataComponentType<ItemContainerContents> LOADOUT = Reg.add(
			BuiltInRegistries.DATA_COMPONENT_TYPE, id("loadout"),
			DataComponentType.<ItemContainerContents>builder()
					.persistent(ItemContainerContents.CODEC)
					.networkSynchronized(ItemContainerContents.STREAM_CODEC)
					.build());
	//?} else
	/*private static final String LOADOUT_KEY = "Loadout";*/
	// (before 1.20.5 the loadout is NBT under the 1.0.2 port's key, so its items keep their gear)

	/** On a memory card: the file names of its photos, oldest first. */
	//? if >=1.20.5 {
	public static final DataComponentType<java.util.List<String>> CARD_PHOTOS = Reg.add(
			BuiltInRegistries.DATA_COMPONENT_TYPE, id("card_photos"),
			DataComponentType.<java.util.List<String>>builder()
					.persistent(com.mojang.serialization.Codec.STRING.listOf())
					.networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8
							.<net.minecraft.network.RegistryFriendlyByteBuf>cast().apply(net.minecraft.network.codec.ByteBufCodecs.list()))
					.build());
	//?} else
	/*public static final DataComponentType<java.util.List<String>> CARD_PHOTOS = new DataComponentType<>("realcamera:card_photos", com.mojang.serialization.Codec.STRING.listOf());*/

	/** On a print: which photo, its shape and its size on the wall. */
	//? if >=1.20.5 {
	public static final DataComponentType<com.itsthejimjam.realcamera.print.Print> PRINT = Reg.add(
			BuiltInRegistries.DATA_COMPONENT_TYPE, id("print"),
			DataComponentType.<com.itsthejimjam.realcamera.print.Print>builder()
					.persistent(com.itsthejimjam.realcamera.print.Print.CODEC)
					.networkSynchronized(com.itsthejimjam.realcamera.print.Print.STREAM_CODEC)
					.build());
	//?} else
	/*public static final DataComponentType<com.itsthejimjam.realcamera.print.Print> PRINT = new DataComponentType<>("realcamera:print", com.itsthejimjam.realcamera.print.Print.CODEC);*/

	/** In a photo album: its prints and what is written under them. */
	//? if >=1.20.5 {
	public static final DataComponentType<java.util.List<com.itsthejimjam.realcamera.print.Album.Page>> ALBUM_PAGES = Reg.add(
			BuiltInRegistries.DATA_COMPONENT_TYPE, id("album_pages"),
			DataComponentType.<java.util.List<com.itsthejimjam.realcamera.print.Album.Page>>builder()
					.persistent(com.itsthejimjam.realcamera.print.Album.Page.CODEC.listOf())
					.networkSynchronized(com.itsthejimjam.realcamera.print.Album.Page.STREAM_CODEC
							.apply(net.minecraft.network.codec.ByteBufCodecs.list()))
					.build());
	//?} else
	/*public static final DataComponentType<java.util.List<com.itsthejimjam.realcamera.print.Album.Page>> ALBUM_PAGES = new DataComponentType<>("realcamera:album_pages", com.itsthejimjam.realcamera.print.Album.Page.CODEC.listOf());*/

	// --- cameras ---
	/** Everything built in: walk + flight, continuous zoom, filters as panel toggles. */
	public static final Item CREATIVE_CAMERA = register("creative_camera", new Item.Properties().stacksTo(1));
	/** Survival body: takes one lens + one filter (Shift+right-click to load). */
	//? if >=1.20.5 {
	public static final Item CAMERA_BODY = register("camera_body",
			new Item.Properties().stacksTo(1).component(LOADOUT, ItemContainerContents.EMPTY));
	//?} else
	/*public static final Item CAMERA_BODY = register("camera_body", new Item.Properties().stacksTo(1));*/
	/** Same photo interface, flight movement — for aerial shots. */
	// (only the card slot is used)
	//? if >=1.20.5 {
	public static final Item DRONE = register("drone",
			new Item.Properties().stacksTo(1).component(LOADOUT, ItemContainerContents.EMPTY));
	//?} else
	/*public static final Item DRONE = register("drone", new Item.Properties().stacksTo(1));*/

	// --- lenses (primes) ---
	public static final Item LENS_14MM = lens("lens_14mm", 14, 14, "f/1.8");
	public static final Item LENS_24MM = lens("lens_24mm", 24, 24, "f/1.4");
	public static final Item LENS_35MM = lens("lens_35mm", 35, 35, "f/1.4");
	public static final Item LENS_50MM = lens("lens_50mm", 50, 50, "f/1.4");
	public static final Item LENS_85MM = lens("lens_85mm", 85, 85, "f/1.4");
	public static final Item LENS_135MM = lens("lens_135mm", 135, 135, "f/1.8");
	// --- lenses (zooms) ---
	public static final Item LENS_16_35MM = lens("lens_16_35mm", 16, 35, "f/2.8");
	public static final Item LENS_24_70MM = lens("lens_24_70mm", 24, 70, "f/2.8");
	public static final Item LENS_70_200MM = lens("lens_70_200mm", 70, 200, "f/2.8");
	// Variable-aperture zooms: the widest f-stop shifts with focal length (see
	// LensSpec.widestApertureAt / PhotoModeSession.refreshApertureFloor).
	public static final Item LENS_100_400MM = lens("lens_100_400mm", 100, 400, "f/4.5-5.6");
	public static final Item LENS_200_600MM = lens("lens_200_600mm", 200, 600, "f/5.6-6.3");

	// --- filters ---
	/** A ~6-stop ND — enough to force slow shutters (and the auto long exposure) in daylight. */
	public static final Item FILTER_ND8 = filter("filter_nd8", new FilterSpec(6, 0, 0));
	/** Circular polarizer — deepens sky, cuts glare and reflections. */
	public static final Item FILTER_POLARIZER = filter("filter_polarizer", new FilterSpec(0, 1, 0));
	public static final Item FILTER_MIST = filter("filter_mist", new FilterSpec(0, 0, 0.6f));

	// --- memory cards (each is made from the one before and keeps its photos) ---
	public static final Item CARD_BASIC = card("memory_card_basic", 12);
	public static final Item CARD_STANDARD = card("memory_card_standard", 36);
	public static final Item CARD_LARGE = card("memory_card_large", 100);
	public static final Item CARD_PRO = card("memory_card_pro", 250);

	// --- camera workbench (5x5 crafting) ---
	public static final Block CAMERA_WORKBENCH = registerBlock("camera_workbench",
			blockProps(true).strength(2.5f).sound(SoundType.WOOD).noOcclusion());

	/** Survival camera stand. Mount a camera body on it (right-click) to shoot from a
	 *  dead-steady, movement-locked position; left-click a mounted stand to take it apart. */
	public static final Block TRIPOD = registerBlock("tripod",
			blockProps(false).strength(1.0f).sound(SoundType.METAL)
					.noOcclusion().noCollision(),
			TripodBlock::new);

	/** Prints photos. */
	public static final Block EDITING_STATION = registerBlock("editing_station",
			blockProps(true).strength(2.5f).sound(SoundType.WOOD),
			com.itsthejimjam.realcamera.block.EditingStationBlock::new);

	/** A printed photo, made at the editing station. */
	public static final Item PRINT_ITEM = register("print", new Item.Properties().stacksTo(16),
			com.itsthejimjam.realcamera.print.PrintItem::new);

	/** Holds prints. */
	public static final Item PHOTO_ALBUM = register("photo_album", new Item.Properties().stacksTo(1),
			com.itsthejimjam.realcamera.print.Album::new);

	/** A print on a wall (tracked like a painting) or standing on a block. */
	public static final net.minecraft.world.entity.EntityType<com.itsthejimjam.realcamera.print.PrintEntity> PRINT_ENTITY =
			registerPrintEntity();

	public static final BlockEntityType<TripodBlockEntity> TRIPOD_BE = Reg.add(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, id("tripod"),
			tripodType());

	public static final RecipeType<WorkbenchRecipe> WORKBENCH_RECIPE_TYPE = Reg.add(
			BuiltInRegistries.RECIPE_TYPE, id("camera_workbench"),
			new RecipeType<>() {
				@Override
				public String toString() {
					return "realcamera:camera_workbench";
				}
			});

	public static final RecipeSerializer<WorkbenchRecipe> WORKBENCH_SERIALIZER = Reg.add(
			BuiltInRegistries.RECIPE_SERIALIZER, id("camera_workbench"), WorkbenchRecipe.SERIALIZER);

	public static final RecipeSerializer<net.minecraft.world.item.crafting.ShapedRecipe> CARD_SERIALIZER = Reg.add(
			BuiltInRegistries.RECIPE_SERIALIZER, id("memory_card"), com.itsthejimjam.realcamera.recipe.CardRecipe.SERIALIZER);

	// --- menus ---
	public static final MenuType<CameraBodyMenu> CAMERA_BODY_MENU = Reg.add(
			BuiltInRegistries.MENU, id("camera_body"),
			menuType(CameraBodyMenu::new));

	public static final MenuType<WorkbenchMenu> WORKBENCH_MENU = Reg.add(
			BuiltInRegistries.MENU, id("camera_workbench"),
			menuType(WorkbenchMenu::new));

	public static final MenuType<com.itsthejimjam.realcamera.menu.EditingStationMenu> EDITING_STATION_MENU = Reg.add(
			BuiltInRegistries.MENU, id("editing_station"),
			menuType(com.itsthejimjam.realcamera.menu.EditingStationMenu::new));

	// --- classification ---

	public static boolean isCreativeCamera(ItemStack stack) {
		return stack.is(CREATIVE_CAMERA);
	}

	public static boolean isCameraBody(ItemStack stack) {
		return stack.is(CAMERA_BODY);
	}

	/** Any handheld photo camera (creative or the survival body). */
	public static boolean isCamera(ItemStack stack) {
		return isCreativeCamera(stack) || isCameraBody(stack);
	}

	public static boolean isDrone(ItemStack stack) {
		return stack.is(DRONE);
	}

	/** What carries a loadout: the camera body (lens, filter, card) and the drone (card only). */
	public static boolean hasLoadout(ItemStack stack) {
		return isCameraBody(stack) || isDrone(stack);
	}

	public static boolean isLens(ItemStack stack) {
		return LENS_SPECS.containsKey(stack.getItem());
	}

	public static boolean isFilter(ItemStack stack) {
		return FILTER_SPECS.containsKey(stack.getItem());
	}

	public static boolean isTripod(ItemStack stack) {
		return stack.is(TRIPOD.asItem());
	}

	/** Lens spec for an item, or {@code null} if it isn't a lens. */
	public static LensSpec lensSpec(Item item) {
		return LENS_SPECS.get(item);
	}

	/** Filter spec for an item, or {@link FilterSpec#NONE}. */
	public static FilterSpec filterSpec(Item item) {
		return FILTER_SPECS.getOrDefault(item, FilterSpec.NONE);
	}

	public static final int SLOT_LENS = 0, SLOT_FILTER = 1, SLOT_CARD = 2, LOADOUT_SLOTS = 3;

	/** Contents of a camera body's loadout as a fixed list: [0] lens, [1] filter, [2] memory card. */
	public static NonNullList<ItemStack> loadoutContents(ItemStack cameraBody) {
		NonNullList<ItemStack> gear = NonNullList.withSize(LOADOUT_SLOTS, ItemStack.EMPTY);
		//? if >=1.20.5 {
		cameraBody.getOrDefault(LOADOUT, ItemContainerContents.EMPTY).copyInto(gear);
		//?} else {
		/*if (cameraBody.getTag() != null && cameraBody.getTag().contains(LOADOUT_KEY)) {
			net.minecraft.world.ContainerHelper.loadAllItems(cameraBody.getTag().getCompound(LOADOUT_KEY), gear);
		}
		*///?}
		return gear;
	}

	/** Put a whole loadout (as from {@link #loadoutContents}) into a camera body, and show its lens on the model. */
	public static void setLoadout(ItemStack cameraBody, java.util.List<ItemStack> gear) {
		//? if >=1.20.5 {
		cameraBody.set(LOADOUT, ItemContainerContents.fromItems(gear));
		//?} else {
		/*NonNullList<ItemStack> all = NonNullList.withSize(LOADOUT_SLOTS, ItemStack.EMPTY);
		for (int i = 0; i < Math.min(LOADOUT_SLOTS, gear.size()); i++) {
			all.set(i, gear.get(i));
		}
		net.minecraft.nbt.CompoundTag loadout = new net.minecraft.nbt.CompoundTag();
		net.minecraft.world.ContainerHelper.saveAllItems(loadout, all);
		cameraBody.getOrCreateTag().put(LOADOUT_KEY, loadout);
		*///?}
		setLensModel(cameraBody, gear.get(SLOT_LENS));
	}

	/** Which loadout slot an item goes in, or -1. */
	public static int loadoutSlot(ItemStack stack) {
		return isLens(stack) ? SLOT_LENS : isFilter(stack) ? SLOT_FILTER
				: com.itsthejimjam.realcamera.card.MemoryCard.is(stack) ? SLOT_CARD : -1;
	}

	public static ItemStack loadoutCard(ItemStack cameraBody) {
		return loadoutContents(cameraBody).get(SLOT_CARD);
	}

	public static ItemStack loadoutLens(ItemStack cameraBody) {
		return loadoutContents(cameraBody).get(0);
	}

	public static ItemStack loadoutFilter(ItemStack cameraBody) {
		return loadoutContents(cameraBody).get(1);
	}

	/** NeoForge and Forge call this at their first register event: loading the class makes everything above. */
	public static void load() {
	}

	//? if fabric {
	@Override
	public void onInitialize() {
		// The Camera Workbench recipe type is custom, so its serializer must be opted in
		// or the server never syncs those recipes to clients (JEI / recipe book see none).
		//? if >=1.21.9 {
		net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization
				.synchronizeRecipeSerializer(WORKBENCH_SERIALIZER);
		net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization
				.synchronizeRecipeSerializer(CARD_SERIALIZER);
		//?}

		// (before 1.19.3 the items are put in the Tools tab by their properties: tabbed())
		//? if >=1.19.3 {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> tabItems(output::accept));
		//?}

		UseItemCallback.EVENT.register((player, level, hand) -> {
			boolean open = useCamera(player, level, hand);
			//? if >=1.21.2 {
			return open ? InteractionResult.SUCCESS : InteractionResult.PASS;
			//?} else {
			/*ItemStack held = player.getItemInHand(hand);
			return open ? net.minecraft.world.InteractionResultHolder.success(held) : net.minecraft.world.InteractionResultHolder.pass(held);
			*///?}
		});
		start();
	}
	//?}

	/** What the Tools tab of the creative inventory gets. */
	public static void tabItems(java.util.function.Consumer<net.minecraft.world.level.ItemLike> output) {
		output.accept(CREATIVE_CAMERA);
		output.accept(CAMERA_BODY);
		output.accept(DRONE);
		output.accept(CAMERA_WORKBENCH.asItem());
		output.accept(EDITING_STATION.asItem());
		output.accept(TRIPOD.asItem());
		output.accept(PHOTO_ALBUM);
		for (Item c : new Item[] {CARD_BASIC, CARD_STANDARD, CARD_LARGE, CARD_PRO}) {
			output.accept(c);
		}
		for (Item lens : LENS_SPECS.keySet()) {
			output.accept(lens);
		}
		for (Item flt : FILTER_SPECS.keySet()) {
			output.accept(flt);
		}
	}

	/** Server side: Shift+right-click a camera body (or drone) opens its loadout menu; true when it did. */
	public static boolean useCamera(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.Level level,
			net.minecraft.world.InteractionHand hand) {
		boolean open = !level.isClientSide() && hand == net.minecraft.world.InteractionHand.MAIN_HAND && hasLoadout(player.getItemInHand(hand)) && player.isShiftKeyDown();
		if (open) {
			openLoadout(player);
		}
		return open;
	}

	/** The messages between the player's game and the world, on every loader. */
	public static void start() {
		// the client asks for the loadout menu from the "ATTACH A LENS" prompt / the E key.
		PayloadTypeRegistry.serverboundPlay().register(OpenLoadoutPayload.TYPE, OpenLoadoutPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(OpenLoadoutPayload.TYPE, (payload, context) -> {
			net.minecraft.server.level.ServerPlayer p = context.player();
			if (payload.tripod().isPresent()) {
				net.minecraft.core.BlockPos pos = payload.tripod().get();
				if (p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) >= 96.0) {
					return;
				}
				net.minecraft.world.level.block.state.BlockState st = com.itsthejimjam.realcamera.Worlds.of(p).getBlockState(pos);
				if (st.is(TRIPOD) && st.getValue(TripodBlock.MOUNTED)) {
					p.openMenu(new SimpleMenuProvider(
							(id, inv, pl) -> new CameraBodyMenu(id, inv, pos),
							Component.translatable("container.realcamera.camera_body")));
				}
			} else if (hasLoadout(p.getMainHandItem())) {
				openLoadout(p);
			}
		});

		com.itsthejimjam.realcamera.print.PrintPayloads.register();
		com.itsthejimjam.realcamera.card.CardPayloads.register();
		com.itsthejimjam.realcamera.print.Album.register();

		LOGGER.info("[Photo Mode] registered {} lenses, {} filters, cameras + drone",
				LENS_SPECS.size(), FILTER_SPECS.size());
	}

	private static void openLoadout(net.minecraft.world.entity.player.Player player) {
		player.openMenu(new SimpleMenuProvider(
				(id, inv, p) -> new CameraBodyMenu(id, inv, p.getMainHandItem()),
				Component.translatable(isDrone(player.getMainHandItem()) ? "container.realcamera.drone"
						: "container.realcamera.camera_body")));
	}

	/** Point a camera body's item model at the installed lens (or clear it). Shared by
	 *  the loadout menu and the tripod's hold-a-lens-and-right-click path. */
	public static void setLensModel(ItemStack cameraBody, ItemStack lens) {
		if (lens.isEmpty()) {
			//? if >=1.20.5 {
			cameraBody.remove(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA);
			//?} else
			/*cameraBody.removeTagKey("CustomModelData");*/
		} else {
			String lensId = BuiltInRegistries.ITEM.getKey(lens.getItem()).getPath();
			//? if >=1.21.4 {
			cameraBody.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
					new net.minecraft.world.item.component.CustomModelData(
							java.util.List.of(), java.util.List.of(), java.util.List.of(lensId), java.util.List.of()));
			//?} else {
			/*// before 1.21.4 a number: the place of the lens's case in items/camera_body.json, counted from 1, which the
			// build turns into the old model's overrides (gradle/resources.gradle.kts)
			int index = LENS_MODELS.indexOf(lensId);
			//? if >=1.20.5 {
			if (index < 0) {
				cameraBody.remove(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA);
			} else {
				cameraBody.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
						new net.minecraft.world.item.component.CustomModelData(index + 1));
			}
			//?} else {
			/^if (index < 0) {
				cameraBody.removeTagKey("CustomModelData");
			} else {
				cameraBody.getOrCreateTag().putInt("CustomModelData", index + 1);
			}
			^///?}
			*///?}
		}
	}

	/** The camera body's lens models, in the order of items/camera_body.json's cases (the numbers before 1.21.4). */
	public static final java.util.List<String> LENS_MODELS = java.util.List.of("lens_14mm", "lens_24mm", "lens_35mm",
			"lens_50mm", "lens_85mm", "lens_135mm", "lens_16_35mm", "lens_24_70mm", "lens_70_200mm", "lens_100_400mm",
			"lens_200_600mm");

	// --- registration helpers ---

	/** Block properties: before 1.20 every block has a material (wood or metal for these). */
	private static BlockBehaviour.Properties blockProps(boolean wood) {
		//? if >=1.20 {
		return BlockBehaviour.Properties.of();
		//?} else
		/*return BlockBehaviour.Properties.of(wood ? net.minecraft.world.level.material.Material.WOOD : net.minecraft.world.level.material.Material.METAL);*/
	}

	/** A menu type (before 1.19.3 without feature flags; Fabric API opens the constructor there). */
	private static <T extends net.minecraft.world.inventory.AbstractContainerMenu> MenuType<T> menuType(MenuType.MenuSupplier<T> make) {
		//? if >=1.19.3 {
		return new MenuType<>(make, FeatureFlags.VANILLA_SET);
		//?} else
		/*return new MenuType<>(make);*/
	}

	/** Before 1.19.3 an item names its creative tab itself: all of realcamera's are in Tools. */
	private static Item.Properties tabbed(Item.Properties properties) {
		//? if >=1.19.3 {
		return properties;
		//?} else
		/*return properties.tab(net.minecraft.world.item.CreativeModeTab.TAB_TOOLS);*/
	}

	private static BlockEntityType<TripodBlockEntity> tripodType() {
		//? if fabric {
		return net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(TripodBlockEntity::new, TRIPOD).build();
		//?} else if >=1.21.2 {
		/*return new BlockEntityType<>(TripodBlockEntity::new, java.util.Set.of(TRIPOD));
		*///?} else
		/*return BlockEntityType.Builder.of(TripodBlockEntity::new, TRIPOD).build(null);*/
	}

	private static Item lens(String path, int min, int max, String aperture) {
		Item item = register(path, new Item.Properties().stacksTo(1));
		LENS_SPECS.put(item, new LensSpec(min, max, aperture));
		return item;
	}

	private static Item card(String path, int capacity) {
		return register(path, new Item.Properties().stacksTo(1),
				p -> new com.itsthejimjam.realcamera.card.MemoryCard(p, capacity));
	}

	private static Item filter(String path, FilterSpec spec) {
		Item item = register(path, new Item.Properties().stacksTo(16));
		FILTER_SPECS.put(item, spec);
		return item;
	}

	private static Item register(String path, Item.Properties properties) {
		return register(path, properties, Item::new);
	}

	private static Item register(String path, Item.Properties properties,
			java.util.function.Function<Item.Properties, Item> factory) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(path));
		//? if >=1.21.2 {
		return Reg.add(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
		//?} else
		/*return Reg.add(BuiltInRegistries.ITEM, key, factory.apply(tabbed(properties)));*/
	}

	private static net.minecraft.world.entity.EntityType<com.itsthejimjam.realcamera.print.PrintEntity> registerPrintEntity() {
		// (EntityType imported: the name "world.entity.EntityType." is Stonecutter's key for EntityTypes' constants)
		EntityType.Builder<com.itsthejimjam.realcamera.print.PrintEntity> builder =
				EntityType.Builder.of(
						com.itsthejimjam.realcamera.print.PrintEntity::new, net.minecraft.world.entity.MobCategory.MISC);
		ResourceKey<net.minecraft.world.entity.EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id("print"));
		//? if >=1.21.2 {
		return Reg.add(BuiltInRegistries.ENTITY_TYPE, key, builder.noLootTable().sized(0.5f, 0.5f)
				.clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build(key));
		//?} else
		/*return Reg.add(BuiltInRegistries.ENTITY_TYPE, key, builder.sized(0.5f, 0.5f)
				.clientTrackingRange(10).updateInterval(Integer.MAX_VALUE).build(key.location().toString()));*/
	}

	private static Block registerBlock(String path, BlockBehaviour.Properties props) {
		return registerBlock(path, props, CameraWorkbenchBlock::new);
	}

	private static Block registerBlock(String path, BlockBehaviour.Properties props,
			java.util.function.Function<BlockBehaviour.Properties, Block> factory) {
		ResourceKey<Block> bkey = ResourceKey.create(Registries.BLOCK, id(path));
		ResourceKey<Item> ikey = ResourceKey.create(Registries.ITEM, id(path));
		//? if >=1.21.2 {
		Block block = Reg.add(BuiltInRegistries.BLOCK, bkey, factory.apply(props.setId(bkey)));
		Reg.add(BuiltInRegistries.ITEM, ikey,
				new BlockItem(block, new Item.Properties().setId(ikey)));
		//?} else {
		/*Block block = Reg.add(BuiltInRegistries.BLOCK, bkey, factory.apply(props));
		Reg.add(BuiltInRegistries.ITEM, ikey, new BlockItem(block, tabbed(new Item.Properties())));
		*///?}
		return block;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
