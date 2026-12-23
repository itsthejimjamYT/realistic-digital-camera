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
		mod.addListener(ForgeMod::register);
		mod.addListener(ForgeMod::setup);
		MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
			if (PhotoMode.useCamera(e.getEntity(), e.getLevel(), e.getHand())) {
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

	/^* One event per registry; only the event itself may put things in it (GameData.postRegisterEvents read). ^/
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void register(RegisterEvent e) {
		PhotoMode.load();
		if (CLIENT) {
			com.itsthejimjam.realcamera.client.Loader.registering();
		}
		Reg.flush(e.getRegistryKey(), (id, value) -> e.register((ResourceKey) e.getRegistryKey(), id, () -> value));
	}
}
*///?}
