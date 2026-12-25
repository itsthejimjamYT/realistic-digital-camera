package com.itsthejimjam.realcamera.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

//? if fabric {
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//? if >=1.21.6 {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
//?} else
/*import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;*/
import net.fabricmc.loader.api.FabricLoader;
//?} else if neoforge {
/*import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
//? if >=1.20.5 {
import net.neoforged.neoforge.client.event.ClientTickEvent;
//?}
//? if >=26.4 {
/^import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
^///?} else if >=1.20.5 {
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
//?} else {
/^import net.neoforged.neoforge.client.event.RegisterGuiOverlaysEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiOverlayEvent;
import net.neoforged.neoforge.client.gui.overlay.VanillaGuiOverlay;
import net.neoforged.neoforge.event.TickEvent;
^///?}
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//? if >=1.21.11 {
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
//?}
import net.neoforged.neoforge.common.NeoForge;
*///?} else {
/*import java.util.function.BooleanSupplier;

//? if >=1.20.2 {
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
//?} else if >=1.19 {
/^import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.MinecraftForge;
^///?} else {
/^import net.minecraftforge.client.ClientRegistry;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.gui.ForgeIngameGui;
import net.minecraftforge.client.gui.IIngameOverlay;
import net.minecraftforge.client.gui.OverlayRegistry;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
^///?}
//? if >=1.19
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
*///?}

/**
 * Everything the mod takes from its mod loader, in one place: the client tick, the client stopping, key
 * mappings, HUD layers, the config folder and "is this mod there". One variant per loader (Fabric, NeoForge, Forge),
 * chosen by Stonecutter; the rest of the mod calls only these.
 */
//? if fabric {
public final class Loader {
	private Loader() {
	}

	/** A key mapping of this mod (listed in the game's Controls screen). */
	static KeyMapping key(KeyMapping mapping) {
		KeyMappingHelper.registerKeyMapping(mapping);
		return mapping;
	}

	/** Drawn over the game's HUD each frame, after the game's own layers (in the order added). */
	static void hud(Identifier id, Consumer<GuiGraphicsExtractor> draw) {
		//? if >=26.4 {
		/*HudElementRegistry.addLast(id, draw::accept);
		*///?} else if >=1.21.6 {
		HudElementRegistry.addLast(id, (gr, delta) -> draw.accept(gr));
		//?} else if >=1.20 {
		/*/^ the callback runs inside Gui.render, which before 1.21.6 runs even with the HUD hidden (F1, the test's
		   screenshots): hideGui is checked in each of the game's layers, so it is checked here too (1.21.4 read) ^/
		HudRenderCallback.EVENT.register((gr, delta) -> {
			if (!Minecraft.getInstance().options.hideGui) {
				draw.accept(gr);
			}
		});
		*///?} else {
		/*HudRenderCallback.EVENT.register((pose, delta) -> {
			if (!Minecraft.getInstance().options.hideGui) {
				draw.accept(new GuiGraphicsExtractor(pose));
			}
		});
		*///?}
	}

	/** At the start of every client tick. */
	public static void tickStart(Consumer<Minecraft> run) {
		ClientTickEvents.START_CLIENT_TICK.register(run::accept);
	}

	/** At the end of every client tick. */
	public static void tickEnd(Consumer<Minecraft> run) {
		ClientTickEvents.END_CLIENT_TICK.register(run::accept);
	}

	/** When the player leaves a world or server, always on the game's own thread. */
	public static void disconnected(Runnable run) {
		// Fabric sends this from the network thread when the connection closes before the game looks (1.21.8, seen: photo
		// mode's buffer was closed there, and a graphics call off the game's thread ends the whole game)
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			if (mc.isSameThread()) {
				run.run();
			} else {
				mc.execute(run);
			}
		});
	}

	/** When the game begins to close. */
	static void stopping(Runnable run) {
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> run.run());
	}

	public static Path configDir() {
		return FabricLoader.getInstance().getConfigDir();
	}

	public static boolean isModLoaded(String id) {
		return FabricLoader.getInstance().isModLoaded(id);
	}
}
//?} else if neoforge {
/*public final class Loader {   // made by loader/FmlMod, on a player's game only
	private static final List<KeyMapping> KEYS = new ArrayList<>();
	private static final List<Identifier> HUD_IDS = new ArrayList<>();
	private static final List<Consumer<GuiGraphicsExtractor>> HUDS = new ArrayList<>();

	// The mod is made before the game (Minecraft.getInstance() is still null), so the start waits for the game's
	// key mappings: that event comes from the game's constructor on its own thread, as Fabric's start does.
	public static void start(IEventBus modBus) {
		modBus.addListener(RegisterKeyMappingsEvent.class, e -> {
			PhotoModeClient.start();
			//? if >=1.21.9 {
			e.registerCategory(PhotoControls.CATEGORY);   // before 1.21.9 the category is a name inside each key mapping
			//?}
			KEYS.forEach(e::register);
		});
		//? if <26.4 {
		modBus.addListener(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent.class, e -> {
			e.register(com.itsthejimjam.realcamera.PhotoMode.CAMERA_BODY_MENU, com.itsthejimjam.realcamera.client.menu.CameraBodyScreen::new);
			e.register(com.itsthejimjam.realcamera.PhotoMode.WORKBENCH_MENU, com.itsthejimjam.realcamera.client.menu.CameraWorkbenchScreen::new);
			e.register(com.itsthejimjam.realcamera.PhotoMode.EDITING_STATION_MENU, com.itsthejimjam.realcamera.client.menu.EditingStationScreen::new);
		});
		modBus.addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class, e -> {
			//? if >=1.21.9 {
			e.registerBlockEntityRenderer(com.itsthejimjam.realcamera.PhotoMode.TRIPOD_BE, TripodBlockEntityRenderer::new);
			//?} else
			/^e.registerBlockEntityRenderer(com.itsthejimjam.realcamera.PhotoMode.TRIPOD_BE, OldTripodRenderer::new);^/
			e.registerEntityRenderer(com.itsthejimjam.realcamera.PhotoMode.PRINT_ENTITY, com.itsthejimjam.realcamera.client.print.PrintRenderer::new);
		});
		//?}
		modBus.addListener(net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent.class, e ->
				e.register(com.itsthejimjam.realcamera.print.PrintItem.Picture.class,
						picture -> new com.itsthejimjam.realcamera.client.print.PrintTooltip(picture.print())));
		//? if <1.21.4 {
		/^modBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class, e ->
				e.enqueueWork(com.itsthejimjam.realcamera.client.print.PrintStackRenderer::property));
		^///?}
		//? if >=1.21 && <1.21.4 {
		/^modBus.addListener(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent.class, e ->
				e.registerItem(com.itsthejimjam.realcamera.client.print.PrintStackRenderer.LOOK, com.itsthejimjam.realcamera.PhotoMode.PRINT_ITEM));
		^///?}
		//? if <1.21.2 {
		/^// the print in the hand before it is hung, as Fabric's event after the entities (PhotoModeClient.events)
		NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, e -> {
			if (e.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
				com.itsthejimjam.realcamera.client.print.PrintPreview.draw(e.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(),
						e.getCamera().getPosition());
			}
		});
		^///?}
		//? if >=26.1 {
		modBus.addListener(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent.class, e ->
				e.register(com.itsthejimjam.realcamera.PhotoMode.PRINT_ITEM, (gr, font, stack, x, y) -> {
					com.itsthejimjam.realcamera.client.print.PrintItemRenderer.decorate(gr, font, stack, x, y);
					//? if <26.4
					return false;
				}));
		//?}
		// the game sends the click to the world too, as with Fabric's events (MultiPlayerGameMode read)
		NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem.class, e -> {
			if (PhotoModeClient.useItem(e.getEntity(), e.getLevel(), e.getHand()) == net.minecraft.world.InteractionResult.SUCCESS) {
				e.setCanceled(true);
				e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
			}
		});
		NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock.class, e -> {
			if (PhotoModeClient.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec()) == net.minecraft.world.InteractionResult.SUCCESS) {
				e.setCanceled(true);
				e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
			}
		});
		//? if >=26.4 {
		/^modBus.addListener(RegisterHudLayersEvent.class, e -> {   // 26.4: HudLayer.render(graphics), no delta
			for (int i = 0; i < HUDS.size(); i++) e.registerAboveAll(HUD_IDS.get(i), HUDS.get(i)::accept);
		});
		^///?} else if >=1.20.5 {
		modBus.addListener(RegisterGuiLayersEvent.class, e -> {
			for (int i = 0; i < HUDS.size(); i++) {
				Consumer<GuiGraphicsExtractor> draw = HUDS.get(i);
				e.registerAboveAll(HUD_IDS.get(i), (gr, delta) -> draw.accept(gr));
			}
		});
		//?} else {
		/^// NeoForge 20.4 has Forge 47's overlays (20.4 read): one overlay draws whatever the list holds by then, and as
		// its ExtendedGui draws them one at a time (Gui.render, where HudSuppressMixin hides the HUD on Fabric, is not
		// called), the whole HUD goes during a big photo and the parts Fabric's list hides go by name
		modBus.addListener(RegisterGuiOverlaysEvent.class, e -> e.registerAboveAll(PhotoControls.id("hud"),
				(gui, gr, delta, w, h) -> HUDS.forEach(d -> d.accept(gr))));
		NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Pre.class, e -> {
			if (FilterSession.isActive() && PhotoCapture.wantsBigFrame() && !PhotoCapture.showProgressThisFrame()) {
				e.setCanceled(true);
			}
		});
		List<Identifier> parts = List.of(VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.JUMP_BAR.id(),
				VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
				VanillaGuiOverlay.FOOD_LEVEL.id(), VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.MOUNT_HEALTH.id(),
				VanillaGuiOverlay.ITEM_NAME.id(), VanillaGuiOverlay.POTION_ICONS.id());
		NeoForge.EVENT_BUS.addListener(RenderGuiOverlayEvent.Pre.class, e -> {
			if (parts.contains(e.getOverlay().id()) && FilterSession.isActive()
					&& (!FilterSession.gameHudShown() || PhotoCapture.wantsBigFrame())) {
				e.setCanceled(true);
			}
		});
		^///?}
	}

	static KeyMapping key(KeyMapping mapping) {
		KEYS.add(mapping);
		return mapping;
	}

	static void hud(Identifier id, Consumer<GuiGraphicsExtractor> draw) {
		HUD_IDS.add(id);
		HUDS.add(draw);
	}

	public static void tickStart(Consumer<Minecraft> run) {
		//? if >=1.20.5 {
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, e -> run.accept(Minecraft.getInstance()));
		//?} else {
		/^NeoForge.EVENT_BUS.addListener(TickEvent.ClientTickEvent.class, e -> {
			if (e.phase == TickEvent.Phase.START) {
				run.accept(Minecraft.getInstance());
			}
		});
		^///?}
	}

	public static void tickEnd(Consumer<Minecraft> run) {
		//? if >=1.20.5 {
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> run.accept(Minecraft.getInstance()));
		//?} else {
		/^NeoForge.EVENT_BUS.addListener(TickEvent.ClientTickEvent.class, e -> {
			if (e.phase == TickEvent.Phase.END) {
				run.accept(Minecraft.getInstance());
			}
		});
		^///?}
	}

	private static boolean registered;

	/^* At the first register event: 26.4 keeps screens and renderers in registries too. ^/
	public static void registering() {
		if (!registered) {
			registered = true;
			PhotoModeClient.registerRenderers();
		}
	}

	public static void disconnected(Runnable run) {
		NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> run.run());
	}

	private static final List<Runnable> STOPPING = new ArrayList<>();

	// NeoForge 21.1 (Minecraft 1.21.1) has no client-stopping event (21.11 has): ForgeStopMixin calls stoppingNow().
	static void stopping(Runnable run) {
		//? if >=1.21.11 {
		NeoForge.EVENT_BUS.addListener(ClientStoppingEvent.class, e -> run.run());
		//?} else
		/^STOPPING.add(run);^/
	}

	public static void stoppingNow() {
		STOPPING.forEach(Runnable::run);
	}

	public static Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	public static boolean isModLoaded(String id) {
		return ModList.get().isLoaded(id);
	}
}
*///?} else {
/*public final class Loader {   // made by loader/ForgeMod, on a player's game only
	private static final List<KeyMapping> KEYS = new ArrayList<>();
	private static final List<Consumer<GuiGraphicsExtractor>> HUDS = new ArrayList<>();
	private static final List<Runnable> STOPPING = new ArrayList<>();
	private static final List<Consumer<Minecraft>> TICK_START = new ArrayList<>();
	private static final List<Consumer<Minecraft>> TICK_END = new ArrayList<>();

	// As on NeoForge the start waits for the game's key mappings (Forge makes the mods on worker threads); the game's
	// constructor fires that event on its own thread, as Fabric's start runs. Forge 26.2 has no client-stopping
	// event: ForgeStopMixin calls stoppingNow() where Fabric and NeoForge fire theirs (Minecraft.exitWorldAndClose).
	public static void start(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext context) {
		parts(context);
		//? if >=1.21.10 {
		RegisterKeyMappingsEvent.BUS.addListener(e -> {
			PhotoModeClient.start();
			KeyMapping.Category.register(PhotoControls.CATEGORY.id());   // the game sorts the Controls screen by these
			KEYS.forEach(e::register);
		});
		// The game posts this from the Hud's constructor, before the key mappings event where PhotoModeClient.start() adds its
		// HUDs: so one layer, last as on Fabric, draws whatever the list holds by then.
		AddGuiOverlayLayersEvent.BUS.addListener(e -> {
			e.getLayeredDraw().add(PhotoControls.id("hud"), (gr, delta) -> HUDS.forEach(h -> h.accept(gr)));
			// Forge draws the hotbar and its decorations as layers of their own, not through the Hud method
			// HudSuppressMixin cancels on Fabric (the crosshair and effects layers do call the methods it cancels)
			BooleanSupplier shown = () -> !(FilterSession.isActive() && (!FilterSession.gameHudShown() || PhotoCapture.wantsBigFrame()));
			for (Identifier layer : List.of(ForgeLayeredDraw.SPECTATOR_HOTBAR, ForgeLayeredDraw.ITEM_HOTBAR, ForgeLayeredDraw.HEALTH_BAR,
					ForgeLayeredDraw.VEHICLE_HEALTH, ForgeLayeredDraw.BACKGROUND, ForgeLayeredDraw.EXPERIENCE_LEVEL,
					ForgeLayeredDraw.CONTEXTUAL_INFO, ForgeLayeredDraw.SELECTED_ITEM_NAME, ForgeLayeredDraw.SPECTATOR_ACTION))
				e.getLayeredDraw().addConditionTo(ForgeLayeredDraw.HOTBAR_AND_DECOS, layer, shown);
		});
		//?} else if >=1.21.8 {
		/^// Forge 58: the events are on the mod's bus group (no static BUS yet); its hotbar layer still calls
		// Gui.renderHotbarAndDecorations, which HudSuppressMixin cancels (58 read), so only our layer is added
		var group = context.getModBusGroup();
		net.minecraftforge.fml.event.IModBusEvent.getBus(group, RegisterKeyMappingsEvent.class).addListener(e -> {
			PhotoModeClient.start();
			KEYS.forEach(e::register);
		});
		AddGuiOverlayLayersEvent.getBus(group).addListener(e ->
				e.getLayeredDraw().add(PhotoControls.id("hud"), (gr, delta) -> HUDS.forEach(h -> h.accept(gr))));
		^/
		//?} else if >=1.20.2 {
		/^// Forge 54: the mod's own event bus, as Forge 47; the hotbar layer calls Gui.renderHotbarAndDecorations (54 read)
		var modBus = context.getModEventBus();
		modBus.addListener((RegisterKeyMappingsEvent e) -> {
			PhotoModeClient.start();
			KEYS.forEach(e::register);
		});
		modBus.addListener((AddGuiOverlayLayersEvent e) ->
				e.getLayeredDraw().add(PhotoControls.id("hud"), (gr, delta) -> HUDS.forEach(h -> h.accept(gr))));
		^/
		//?} else if >=1.20 {
		/^// Forge 47: the mod-loading events come on the mod's own event bus; the key category is a name in each mapping
		var modBus = context.getModEventBus();
		modBus.addListener((RegisterKeyMappingsEvent e) -> {
			PhotoModeClient.start();
			KEYS.forEach(e::register);
		});
		modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerAboveAll("hud", (gui, gr, delta, w, h) -> HUDS.forEach(d -> d.accept(gr))));
		// Forge 47 draws the HUD through its ForgeGui (Gui.render, where HudSuppressMixin hides it on Fabric, is not
		// called), one overlay at a time: the whole HUD during a big photo, and the parts Fabric's list hides
		MinecraftForge.EVENT_BUS.addListener((RenderGuiEvent.Pre e) -> {
			if (FilterSession.isActive() && PhotoCapture.wantsBigFrame() && !PhotoCapture.showProgressThisFrame()) {
				e.setCanceled(true);
			}
		});
		List<Identifier> parts = List.of(VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.JUMP_BAR.id(),
				VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
				VanillaGuiOverlay.FOOD_LEVEL.id(), VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.MOUNT_HEALTH.id(),
				VanillaGuiOverlay.ITEM_NAME.id(), VanillaGuiOverlay.POTION_ICONS.id());
		MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre e) -> {
			if (parts.contains(e.getOverlay().id()) && FilterSession.isActive()
					&& (!FilterSession.gameHudShown() || PhotoCapture.wantsBigFrame())) {
				e.setCanceled(true);
			}
		});
		^/
		//?} else if >=1.19 {
		/^// Forge 43 (1.19.2): Forge 47's events (43.5.2 read); an overlay draws with a PoseStack, wrapped as on Fabric before 1.20
		var modBus = context.getModEventBus();
		modBus.addListener((RegisterKeyMappingsEvent e) -> {
			PhotoModeClient.start();
			KEYS.forEach(e::register);
		});
		modBus.addListener((RegisterGuiOverlaysEvent e) -> e.registerAboveAll("hud", (gui, pose, delta, w, h) -> HUDS.forEach(d -> d.accept(new GuiGraphicsExtractor(pose)))));
		// Forge 47 draws the HUD through its ForgeGui (Gui.render, where HudSuppressMixin hides it on Fabric, is not
		// called), one overlay at a time: the whole HUD during a big photo, and the parts Fabric's list hides
		MinecraftForge.EVENT_BUS.addListener((RenderGuiEvent.Pre e) -> {
			if (FilterSession.isActive() && PhotoCapture.wantsBigFrame() && !PhotoCapture.showProgressThisFrame()) {
				e.setCanceled(true);
			}
		});
		List<Identifier> parts = List.of(VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.JUMP_BAR.id(),
				VanillaGuiOverlay.EXPERIENCE_BAR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
				VanillaGuiOverlay.FOOD_LEVEL.id(), VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.MOUNT_HEALTH.id(),
				VanillaGuiOverlay.ITEM_NAME.id(), VanillaGuiOverlay.POTION_ICONS.id());
		MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre e) -> {
			if (parts.contains(e.getOverlay().id()) && FilterSession.isActive()
					&& (!FilterSession.gameHudShown() || PhotoCapture.wantsBigFrame())) {
				e.setCanceled(true);
			}
		});
		^/
		//?} else {
		/^// Forge 40 (1.18.2, 40.3.12 read): no key mappings event (ClientRegistry at client setup, on the game's thread) and
		// no overlays event (OverlayRegistry); the HUD is ForgeIngameGui's: RenderGameOverlayEvent.Pre of ALL for the whole
		// HUD, PreLayer for each part
		var modBus = context.getModEventBus();
		modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(() -> {
			PhotoModeClient.start();
			KEYS.forEach(ClientRegistry::registerKeyBinding);
			OverlayRegistry.registerOverlayTop("Photo Mode", (gui, pose, delta, w, h) -> HUDS.forEach(d -> d.accept(new GuiGraphicsExtractor(pose))));
		}));
		MinecraftForge.EVENT_BUS.addListener((RenderGameOverlayEvent.Pre e) -> {
			if (e.getType() == RenderGameOverlayEvent.ElementType.ALL && FilterSession.isActive() && PhotoCapture.wantsBigFrame()
					&& !PhotoCapture.showProgressThisFrame()) {
				e.setCanceled(true);
			}
		});
		List<IIngameOverlay> parts = List.of(ForgeIngameGui.CROSSHAIR_ELEMENT, ForgeIngameGui.HOTBAR_ELEMENT, ForgeIngameGui.JUMP_BAR_ELEMENT,
				ForgeIngameGui.EXPERIENCE_BAR_ELEMENT, ForgeIngameGui.PLAYER_HEALTH_ELEMENT, ForgeIngameGui.ARMOR_LEVEL_ELEMENT,
				ForgeIngameGui.FOOD_LEVEL_ELEMENT, ForgeIngameGui.AIR_LEVEL_ELEMENT, ForgeIngameGui.MOUNT_HEALTH_ELEMENT,
				ForgeIngameGui.ITEM_NAME_ELEMENT, ForgeIngameGui.POTION_ICONS_ELEMENT);
		MinecraftForge.EVENT_BUS.addListener((RenderGameOverlayEvent.PreLayer e) -> {
			if (parts.contains(e.getOverlay()) && FilterSession.isActive()
					&& (!FilterSession.gameHudShown() || PhotoCapture.wantsBigFrame())) {
				e.setCanceled(true);
			}
		});
		^///?}
	}

	/^* The screens, renderers, tooltip picture and clicks: Fabric's are in PhotoModeClient. ^/
	private static void parts(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext context) {
		//? if >=1.21.8 {
		net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.getBus(context.getModBusGroup()).addListener(Loader::setup);
		net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem.BUS.addListener(e -> {
			boolean ours = PhotoModeClient.useItem(e.getEntity(), e.getLevel(), e.getHand()) == net.minecraft.world.InteractionResult.SUCCESS;
			if (ours) {
				e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
			}
			return ours;   // true = cancelled; the game still sends the click to the world, as with Fabric's event
		});
		net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.addListener(e -> {
			boolean ours = PhotoModeClient.useBlock(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec()) == net.minecraft.world.InteractionResult.SUCCESS;
			if (ours) {
				e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
			}
			return ours;
		});
		//?} else {
		/^var modBus = context.getModEventBus();
		modBus.addListener(Loader::setup);
		modBus.addListener(Loader::renderers);
		tooltips(modBus);
		var game = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
		game.addListener((net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem e) -> {
			if (PhotoModeClient.useItem(com.itsthejimjam.realcamera.loader.ForgeMod.who(e), com.itsthejimjam.realcamera.loader.ForgeMod.where(e), e.getHand()) == net.minecraft.world.InteractionResult.SUCCESS) {
				e.setCanceled(true);
				e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
			}
		});
		game.addListener((net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) -> {
			if (PhotoModeClient.useBlock(com.itsthejimjam.realcamera.loader.ForgeMod.who(e), com.itsthejimjam.realcamera.loader.ForgeMod.where(e), e.getHand(), e.getHitVec()) == net.minecraft.world.InteractionResult.SUCCESS) {
				e.setCanceled(true);
				e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
			}
		});
		^///?}
		//? if >=1.21.10 {
		net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent.BUS.addListener(Loader::tooltip);
		//?} else if >=1.21.8 {
		/^net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent.getBus(context.getModBusGroup()).addListener(Loader::tooltip);
		net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers.getBus(context.getModBusGroup()).addListener(Loader::renderers);
		^///?}
		//? if >=1.21.10 && <26.4
		net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers.BUS.addListener(Loader::renderers);
		//? if >=26.1 {
		net.minecraftforge.client.event.RegisterItemDecorationsEvent.BUS.addListener(e ->
				e.register(com.itsthejimjam.realcamera.PhotoMode.PRINT_ITEM, (gr, font, stack, x, y) -> {
					com.itsthejimjam.realcamera.client.print.PrintItemRenderer.decorate(gr, font, stack, x, y);
					return false;
				}));
		//?}
		//? if >=1.19 && <1.21.2 {
		/^// the print in the hand before it is hung, as Fabric's event after the entities (PhotoModeClient.events); before 1.20
		// Forge has no stage there: the last one before the entities, drawn with them from the same buffers
		game.addListener((net.minecraftforge.client.event.RenderLevelStageEvent e) -> {
			if (e.getStage() == PREVIEW) {
				com.itsthejimjam.realcamera.client.print.PrintPreview.draw(e.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(),
						e.getCamera().getPosition());
			}
		});
		^///?}
	}

	//? if >=1.20 && <1.21.2 {
	/^private static final net.minecraftforge.client.event.RenderLevelStageEvent.Stage PREVIEW = net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES;
	^///?} else if >=1.19 && <1.20 {
	/^private static final net.minecraftforge.client.event.RenderLevelStageEvent.Stage PREVIEW = net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS;
	^///?}

	private static void setup(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e) {
		e.enqueueWork(() -> {
			//? if <26.4 {
			net.minecraft.client.gui.screens.MenuScreens.register(com.itsthejimjam.realcamera.PhotoMode.CAMERA_BODY_MENU, com.itsthejimjam.realcamera.client.menu.CameraBodyScreen::new);
			net.minecraft.client.gui.screens.MenuScreens.register(com.itsthejimjam.realcamera.PhotoMode.WORKBENCH_MENU, com.itsthejimjam.realcamera.client.menu.CameraWorkbenchScreen::new);
			net.minecraft.client.gui.screens.MenuScreens.register(com.itsthejimjam.realcamera.PhotoMode.EDITING_STATION_MENU, com.itsthejimjam.realcamera.client.menu.EditingStationScreen::new);
			//?}
			//? if <1.21.4
			/^com.itsthejimjam.realcamera.client.print.PrintStackRenderer.property();^/
		});
	}

	//? if <26.4 {
	private static void renderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e) {
		//? if >=1.21.9 {
		e.registerBlockEntityRenderer(com.itsthejimjam.realcamera.PhotoMode.TRIPOD_BE, TripodBlockEntityRenderer::new);
		//?} else
		/^e.registerBlockEntityRenderer(com.itsthejimjam.realcamera.PhotoMode.TRIPOD_BE, OldTripodRenderer::new);^/
		e.registerEntityRenderer(com.itsthejimjam.realcamera.PhotoMode.PRINT_ENTITY, com.itsthejimjam.realcamera.client.print.PrintRenderer::new);
	}
	//?}

	//? if >=1.19 {
	private static void tooltip(net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent e) {
		e.register(com.itsthejimjam.realcamera.print.PrintItem.Picture.class,
				picture -> new com.itsthejimjam.realcamera.client.print.PrintTooltip(picture.print()));
	}
	//?} else {
	/^private static void tooltips(net.minecraftforge.eventbus.api.IEventBus modBus) {   // Forge 40: a plain call at client setup
		modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
				net.minecraftforge.client.MinecraftForgeClient.registerTooltipComponentFactory(com.itsthejimjam.realcamera.print.PrintItem.Picture.class,
						picture -> new com.itsthejimjam.realcamera.client.print.PrintTooltip(picture.print()))));
	}
	^///?}

	//? if >=1.19 && <1.21.8 {
	/^private static void tooltips(net.minecraftforge.eventbus.api.IEventBus modBus) {
		modBus.addListener(Loader::tooltip);
	}
	^///?}

	private static boolean registered;

	/^* At the first register event: 26.4 keeps screens and renderers in registries too. ^/
	public static void registering() {
		if (!registered) {
			registered = true;
			PhotoModeClient.registerRenderers();
		}
	}

	public static void disconnected(Runnable run) {
		//? if >=1.21.8 {
		net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(e -> run.run());
		//?} else if >=1.19 {
		/^net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> run.run());
		^///?} else
		/^net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggedOutEvent e) -> run.run());^/
	}

	static KeyMapping key(KeyMapping mapping) {
		KEYS.add(mapping);
		return mapping;
	}

	static void hud(Identifier id, Consumer<GuiGraphicsExtractor> draw) {
		HUDS.add(draw);
	}

	public static void tickStart(Consumer<Minecraft> run) {
		TICK_START.add(run);
	}

	public static void tickEnd(Consumer<Minecraft> run) {
		TICK_END.add(run);
	}

	// ForgeTickMixin: the start and end of Minecraft.tick, as Fabric's API
	public static void tickStartNow() {
		TICK_START.forEach(r -> r.accept(Minecraft.getInstance()));
	}

	public static void tickEndNow() {
		TICK_END.forEach(r -> r.accept(Minecraft.getInstance()));
	}

	static void stopping(Runnable run) {
		STOPPING.add(run);
	}

	public static void stoppingNow() {
		STOPPING.forEach(Runnable::run);
	}

	public static Path configDir() {
		return FMLPaths.CONFIGDIR.get();
	}

	public static boolean isModLoaded(String id) {
		//? if >=26.1 {
		return ModList.isLoaded(id);
		//?} else
		/^return ModList.get().isLoaded(id);^/
	}
}
*///?}
