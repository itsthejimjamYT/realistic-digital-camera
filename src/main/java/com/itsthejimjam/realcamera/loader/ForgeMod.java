//? if forge {
/*package com.itsthejimjam.realcamera.loader;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.Reg;
import com.itsthejimjam.realcamera.net.Wire;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
//? if >=1.20 {
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
//?}
//? if <1.21.8
/^import net.minecraftforge.common.MinecraftForge;^/
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
//? if >=1.19
import net.minecraftforge.registries.RegisterEvent;

/^* Forge's entry point, on players' games and on servers (Fabric's is {@link PhotoMode}); the player's part is {@code client/Loader}. ^/
@Mod(PhotoMode.MOD_ID)
public final class ForgeMod {

	private static final boolean CLIENT = FMLEnvironment.dist.isClient();

	//? if >=1.21.8 {
	public ForgeMod(FMLJavaModLoadingContext context) {
		var mod = context.getModBusGroup();
		RegisterEvent.getBus(mod).addListener(ForgeMod::register);
		FMLCommonSetupEvent.getBus(mod).addListener(ForgeMod::setup);
		PlayerInteractEvent.RightClickItem.BUS.addListener(e -> {
			boolean used = PhotoMode.useCamera(e.getEntity(), e.getLevel(), e.getHand());
			if (used) {
				e.setCancellationResult(InteractionResult.SUCCESS);
			}
			return used;   // true = no further use of the item
		});
		PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(e -> com.itsthejimjam.realcamera.print.PrintPayloads.forget(e.getEntity().getUUID()));
	//?} else {
	/^public ForgeMod() {
		var context = FMLJavaModLoadingContext.get();
		var mod = context.getModEventBus();
		listen(mod);
		mod.addListener(ForgeMod::setup);
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
			if (PhotoMode.useCamera(who(e), where(e), e.getHand())) {
				e.setCanceled(true);
				e.setCancellationResult(InteractionResult.SUCCESS);
			}
		});
		MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> com.itsthejimjam.realcamera.print.PrintPayloads.forget(e.getEntity().getUUID()));
	^///?}
		//? if >=1.21.10 {
		BuildCreativeModeTabContentsEvent.BUS.addListener(ForgeMod::tab);
		//?} else if >=1.21.8 {
		/^BuildCreativeModeTabContentsEvent.getBus(mod).addListener(ForgeMod::tab);
		^///?} else if >=1.20 {
		/^mod.addListener(ForgeMod::tab);
		^///?}
		Wire.register();
		if (CLIENT) {
			com.itsthejimjam.realcamera.client.Loader.start(context);
		}
	}

	private static void setup(FMLCommonSetupEvent e) {
		e.enqueueWork(PhotoMode::start);
	}

	//? if >=1.20 {
	private static void tab(BuildCreativeModeTabContentsEvent e) {
		if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
			PhotoMode.tabItems(e::accept);
		}
	}
	//?}

	private static void load() {
		PhotoMode.load();
		if (CLIENT) {
			com.itsthejimjam.realcamera.client.Loader.registering();
		}
	}

	//? if >=1.19 {
	/^* One event per registry; only the event itself may put things in it (GameData.postRegisterEvents read). ^/
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void register(RegisterEvent e) {
		load();
		Reg.flush(e.getRegistryKey(), (id, value) -> e.register((ResourceKey) e.getRegistryKey(), id, () -> value));
	}
	//?} else {
	/^// Forge 40 (1.18.2, 40.3.12 read): one event per kind of thing, blocks first, then items; an entry carries its own name. The
	// recipe type is in a registry only the game has, open during all of these.
	private static void listen(net.minecraftforge.eventbus.api.IEventBus mod) {
		listen(mod, net.minecraft.world.level.block.Block.class, Registry.BLOCK_REGISTRY);
		listen(mod, net.minecraft.world.item.Item.class, Registry.ITEM_REGISTRY);
		listen(mod, net.minecraft.world.level.block.entity.BlockEntityType.class, Registry.BLOCK_ENTITY_TYPE_REGISTRY);
		listen(mod, net.minecraft.world.entity.EntityType.class, Registry.ENTITY_TYPE_REGISTRY);
		listen(mod, net.minecraft.world.inventory.MenuType.class, Registry.MENU_REGISTRY);
		listen(mod, net.minecraft.world.item.crafting.RecipeSerializer.class, Registry.RECIPE_SERIALIZER_REGISTRY);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void listen(net.minecraftforge.eventbus.api.IEventBus mod, Class kind, ResourceKey<?> registry) {
		mod.addGenericListener(kind, net.minecraftforge.eventbus.api.EventPriority.NORMAL, false, net.minecraftforge.event.RegistryEvent.Register.class, e -> {
			load();
			Reg.flush(registry, (id, value) -> {
				var entry = (net.minecraftforge.registries.IForgeRegistryEntry) value;
				entry.setRegistryName(id);
				((net.minecraftforge.event.RegistryEvent.Register) e).getRegistry().register(entry);
			});
			if (registry == Registry.RECIPE_SERIALIZER_REGISTRY) {
				Reg.flush(Registry.RECIPE_TYPE_REGISTRY, (id, value) -> Registry.register((Registry) Registry.RECIPE_TYPE, id, value));
			}
		});
	}
	^///?}

	//? if >=1.19 && <1.21.8 {
	/^private static void listen(net.minecraftforge.eventbus.api.IEventBus mod) {
		mod.addListener(ForgeMod::register);
	}
	^///?}

	//? if >=1.19 {
	public static net.minecraft.world.entity.player.Player who(PlayerInteractEvent e) {
		return e.getEntity();
	}

	public static net.minecraft.world.level.Level where(PlayerInteractEvent e) {
		return e.getLevel();
	}
	//?} else {
	/^public static net.minecraft.world.entity.player.Player who(PlayerInteractEvent e) {
		return e.getPlayer();
	}

	public static net.minecraft.world.level.Level where(PlayerInteractEvent e) {
		return e.getWorld();
	}
	^///?}
}
*///?}
