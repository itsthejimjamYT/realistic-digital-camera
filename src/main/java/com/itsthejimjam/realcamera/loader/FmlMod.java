//? if neoforge {
/*package com.itsthejimjam.realcamera.loader;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.Reg;
import com.itsthejimjam.realcamera.net.Wire;

import net.minecraft.core.Registry;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/^* NeoForge's entry point, on players' games and on servers (Fabric's is {@link PhotoMode}); the player's part is {@code client/Loader}. ^/
@Mod(PhotoMode.MOD_ID)
public final class FmlMod {

	public FmlMod(IEventBus modBus) {
		//? if >=1.21.10 {
		boolean client = FMLEnvironment.getDist().isClient();
		//?} else
		/^boolean client = FMLEnvironment.dist.isClient();^/
		modBus.addListener(RegisterEvent.class, e -> {   // every registry is open from the first of these events on
			PhotoMode.load();
			if (client) {
				com.itsthejimjam.realcamera.client.Loader.registering();
			}
			Reg.flush(e.getRegistryKey(), (id, value) -> put(e.getRegistry(), id, value));
		});
		modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(PhotoMode::start));
		modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
			if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
				PhotoMode.tabItems(e::accept);
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
			if (PhotoMode.useCamera(e.getEntity(), e.getLevel(), e.getHand())) {
				e.setCanceled(true);
				e.setCancellationResult(InteractionResult.SUCCESS);
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class,
				e -> com.itsthejimjam.realcamera.print.PrintPayloads.forget(e.getEntity().getUUID()));
		Wire.register(modBus);
		if (client) {
			com.itsthejimjam.realcamera.client.Loader.start(modBus);
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void put(Registry registry, net.minecraft.resources.Identifier id, Object value) {
		Registry.register(registry, id, value);
	}
}
*///?}
