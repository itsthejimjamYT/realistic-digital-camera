package com.itsthejimjam.realcamera.test.harness.impl;

import java.util.function.Consumer;

import com.itsthejimjam.realcamera.test.harness.mixin.ClientLevelAccess;
import com.itsthejimjam.realcamera.test.harness.mixin.CycleButtonAccess;
import com.itsthejimjam.realcamera.test.harness.mixin.KeyMappingAccess;
import com.itsthejimjam.realcamera.test.harness.mixin.KeyboardAccess;
import com.itsthejimjam.realcamera.test.harness.mixin.MouseAccess;
import com.itsthejimjam.realcamera.test.harness.mixin.ScreenAccess;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.19.4 {
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
//?} else
/*import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;*/
import net.minecraft.network.chat.Component;

/**
 * Everything of the harness that depends on the Minecraft version, in one place (Stonecutter {@code //?} lines).
 * Private parts of the game are reached through accessor mixins (they work on every loader).
 */
public final class Mcx {
	private Mcx() {
	}

	// ---- screens ----

	public static Screen screen(Minecraft mc) {
		//? if >=26.2 {
		return mc.gui.screen();
		//?} else
		/*return mc.screen;*/
	}

	public static void setScreen(Minecraft mc, Screen s) {
		//? if >=26.2 {
		mc.gui.setScreen(s);
		//?} else
		/*mc.setScreen(s);*/
	}

	public static boolean overlayGone(Minecraft mc) {
		//? if >=26.2 {
		return mc.gui.overlay() == null;
		//?} else
		/*return mc.getOverlay() == null;*/
	}

	/** Presses the first button in the screen whose text is the translation of {@code key}. */
	public static boolean clickButton(Screen screen, String key) {
		if (screen == null) {
			return false;
		}
		String text = Component.translatable(key).getString();
		for (var r : ((ScreenAccess) screen).pm$renderables()) {
			if (r instanceof AbstractWidget w && pressIfMatches(w, text)) {
				return true;
			}
			//? if >=1.19.4 {
			if (r instanceof net.minecraft.client.gui.layouts.LayoutElement layout) {
				boolean[] found = {false};
				layout.visitWidgets(w -> {
					if (!found[0]) {
						found[0] = pressIfMatches(w, text);
					}
				});
				if (found[0]) {
					return true;
				}
			}
			//?}
		}
		return false;
	}

	private static boolean pressIfMatches(AbstractWidget w, String text) {
		if (w instanceof net.minecraft.client.gui.components.Button b && text.equals(b.getMessage().getString())) {
			//? if >=1.21.9 {
			b.onPress(new net.minecraft.client.input.MouseButtonInfo(-1, 0));
			//?} else
			/*b.onPress();*/
			return true;
		}
		if (w instanceof net.minecraft.client.gui.components.CycleButton<?> c && text.equals(((CycleButtonAccess) c).pm$name().getString())) {
			//? if >=1.21.9 {
			c.onPress(new net.minecraft.client.input.MouseButtonInfo(-1, 0));
			//?} else
			/*c.onPress();*/
			return true;
		}
		return false;
	}

	// ---- input (handed to the game's own handlers, as the OS would) ----

	public static long handle(Window window) {
		//? if >=1.21.9 {
		return window.handle();
		//?} else
		/*return window.getWindow();*/
	}

	public static long handle(Minecraft mc) {
		return handle(mc.getWindow());
	}

	public static InputConstants.Key boundKey(KeyMapping m) {
		return ((KeyMappingAccess) m).pm$key();
	}

	public static InputConstants.Key keysym(int code) {
		//? if >=26.3 {
		/*return InputConstants.Type.KEYBOARD.getOrCreate(code);
		*///?} else
		return InputConstants.Type.KEYSYM.getOrCreate(code);
	}

	public static InputConstants.Key mouse(int button) {
		return InputConstants.Type.MOUSE.getOrCreate(button);
	}

	public static void keyEvent(Minecraft mc, InputConstants.Key key, int action) {
		KeyboardAccess keys = (KeyboardAccess) mc.keyboardHandler;
		MouseAccess mouse = (MouseAccess) mc.mouseHandler;
		long h = handle(mc);
		switch (key.getType()) {
			//? if >=26.4 {
			/*case KEYBOARD -> keys.pm$keyPress(h, action, new net.minecraft.client.input.KeyEvent(key.getValue(), 0, 0, false));
			case MOUSE -> mouse.pm$onButton(h, new net.minecraft.client.input.MouseButtonInfo(key.getValue(), 0), action);
			*///?} else if >=26.3 {
			/*case KEYBOARD -> keys.pm$keyPress(h, action, new net.minecraft.client.input.KeyEvent(key.getValue(), 0, 0));
			case MOUSE -> mouse.pm$onButton(h, new net.minecraft.client.input.MouseButtonInfo(key.getValue(), 0), action);
			*///?} else if >=1.21.9 {
			case KEYSYM -> keys.pm$keyPress(h, action, new net.minecraft.client.input.KeyEvent(key.getValue(), 0, 0));
			case SCANCODE -> keys.pm$keyPress(h, action, new net.minecraft.client.input.KeyEvent(-1, key.getValue(), 0));
			case MOUSE -> mouse.pm$onButton(h, new net.minecraft.client.input.MouseButtonInfo(key.getValue(), 0), action);
			//?} else {
			/*case KEYSYM -> keys.pm$keyPress(h, key.getValue(), 0, action, 0);
			case SCANCODE -> keys.pm$keyPress(h, -1, key.getValue(), action, 0);
			case MOUSE -> mouse.pm$onPress(h, key.getValue(), action, 0);
			*///?}
		}
	}

	public static void typeChar(Minecraft mc, int codePoint) {
		//? if >=26.1 {
		((KeyboardAccess) mc.keyboardHandler).pm$charTyped(handle(mc), new net.minecraft.client.input.CharacterEvent(codePoint));
		//?} else if >=1.21.9 {
		/*((KeyboardAccess) mc.keyboardHandler).pm$charTyped(handle(mc), new net.minecraft.client.input.CharacterEvent(codePoint, 0));
		*///?} else
		/*((KeyboardAccess) mc.keyboardHandler).pm$charTyped(handle(mc), codePoint, 0);*/
	}

	public static void scroll(Minecraft mc, double x, double y) {
		((MouseAccess) mc.mouseHandler).pm$onScroll(handle(mc), x, y);
	}

	public static void cursor(Minecraft mc, double x, double y) {
		//? if >=26.3 {
		/*((MouseAccess) mc.mouseHandler).pm$onMove(handle(mc), x, y, x - cursorX(mc), y - cursorY(mc));
		*///?} else
		((MouseAccess) mc.mouseHandler).pm$onMove(handle(mc), x, y);
	}

	public static double cursorX(Minecraft mc) {
		return ((MouseAccess) mc.mouseHandler).pm$xpos();
	}

	public static double cursorY(Minecraft mc) {
		return ((MouseAccess) mc.mouseHandler).pm$ypos();
	}

	// ---- options ----

	/** Called at the end of the Options constructor (the file is loaded by then): what Fabric's API sets too. */
	public static void initOptions(Options o) {
		o.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;   // messes with the consistency
		com.itsthejimjam.realcamera.test.TestOptions.cloudsOff(o);
		//? if >=1.19.3
		o.onboardAccessibility = false;   // messes with the game starting
		//? if >=1.19 {
		o.renderDistance().set(5);   // chunk rendering finishes sooner
		//?} else
		/*o.renderDistance = 5;*/
		//? if >=1.19.3 {
		o.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC).set(0.0);
		//?} else
		/*((OptionsHooks) o).pm$setVolume(net.minecraft.sounds.SoundSource.MUSIC, 0.0f);*/
		//? if >=1.21.11 {
		o.maxAnisotropyBit().set(0);
		o.chunkSectionFadeInTime().set(0.0);
		// the preset saved in options.txt ("fancy" in a new run folder) is applied by Minecraft's constructor and again
		// when the options are restored, raising the render distance to 16: "custom" keeps the values above
		o.graphicsPreset().set(net.minecraft.client.GraphicsPreset.CUSTOM);
		//?}
	}

	// ---- one frame for a picture ----

	/** Draws one frame at {@code partial}; {@code done} gets the picture when the GPU has it (it is closed afterwards). */
	public static void screenshotFrame(Minecraft mc, float partial, Consumer<NativeImage> done) {
		//? if >=1.21 {
		net.minecraft.client.DeltaTracker delta = new net.minecraft.client.DeltaTracker() {
			@Override
			public float getGameTimeDeltaTicks() {
				return partial;
			}

			@Override
			public float getGameTimeDeltaPartialTick(boolean runsNormally) {
				return partial;
			}

			@Override
			public float getRealtimeDeltaTicks() {
				return partial;
			}
		};
		//?}
		//? if >=26.3 {
		/*mc.gameRenderer.update(delta);
		mc.gameRenderer.extract(delta, true);
		mc.gameRenderer.render();
		com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().submit();
		net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), done);
		*///?} else if >=26.2 {
		mc.gameRenderer.update(delta);
		mc.gameRenderer.extract(delta, true);
		mc.gameRenderer.render(delta, true);
		com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().submit();
		net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), done);
		//?} else if >=26.1 {
		/*mc.gameRenderer.update(delta, true);
		mc.gameRenderer.extract(delta, true);
		mc.gameRenderer.render(delta, true);
		net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget(), done);
		*///?} else if >=1.21.8 {
		/*mc.gameRenderer.render(delta, true);
		net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget(), done);
		*///?} else if >=1.21.5 {
		/*mc.gameRenderer.render(delta, true);
		done.accept(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()));
		*///?} else if >=1.21 {
		/*// as Minecraft.runTick: the frame is drawn into the main picture (after a frame the window's own is bound, and the
		// level would land there while effects worked on the last frame's picture)
		mc.getMainRenderTarget().bindWrite(true);
		mc.gameRenderer.render(delta, true);
		mc.getMainRenderTarget().unbindWrite();
		done.accept(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()));
		*///?} else if >=1.20.5 {
		/*mc.getMainRenderTarget().bindWrite(true);
		mc.gameRenderer.render(partial, net.minecraft.Util.getNanos(), true);
		mc.getMainRenderTarget().unbindWrite();
		done.accept(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()));
		*///?} else {
		/*/^ as Minecraft.runTick: the frame is drawn on a pushed model-view stack (the game's render leaves the stack
		   moved back 2000 for the GUI; kept, it would push every entity and particle of later frames out of sight) ^/
		com.mojang.blaze3d.systems.RenderSystem.getModelViewStack().pushPose();
		com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
		mc.getMainRenderTarget().bindWrite(true);
		mc.gameRenderer.render(partial, net.minecraft.Util.getNanos(), true);
		mc.getMainRenderTarget().unbindWrite();
		com.mojang.blaze3d.systems.RenderSystem.getModelViewStack().popPose();
		com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
		done.accept(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()));
		*///?}
	}

	public static void resizeTarget(Minecraft mc, int w, int h) {
		mc.getWindow().setWidth(w);
		mc.getWindow().setHeight(h);
		//? if >=26.2 {
		mc.gameRenderer.mainRenderTarget().resize(w, h);
		//?} else if >=1.21.2 {
		/*mc.getMainRenderTarget().resize(w, h);
		*///?} else
		/*mc.getMainRenderTarget().resize(w, h, Minecraft.ON_OSX);*/
	}

	public static int windowWidth(Minecraft mc) {
		return mc.getWindow().getWidth();
	}

	public static int windowHeight(Minecraft mc) {
		return mc.getWindow().getHeight();
	}

	public static int screenWidth(Minecraft mc) {
		return mc.getWindow().getScreenWidth();
	}

	public static int screenHeight(Minecraft mc) {
		return mc.getWindow().getScreenHeight();
	}

	// ---- worlds ----

	public static void startConnecting(Minecraft mc, String address) {
		var parsed = net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(address);
		//? if >=1.20.5 {
		var data = new net.minecraft.client.multiplayer.ServerData("localhost", address, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(screen(mc), mc, parsed, data, false, null);
		//?} else if >=1.20.4 {
		/*var data = new net.minecraft.client.multiplayer.ServerData("localhost", address, net.minecraft.client.multiplayer.ServerData.Type.OTHER);
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(screen(mc), mc, parsed, data, false);
		*///?} else {
		/*var data = new net.minecraft.client.multiplayer.ServerData("localhost", address, false);
		//? if >=1.20 {
		net.minecraft.client.gui.screens.ConnectScreen.startConnecting(screen(mc), mc, parsed, data, false);
		//?} else
		/^net.minecraft.client.gui.screens.ConnectScreen.startConnecting(screen(mc), mc, parsed, data);^/
		*///?}
	}

	public static void openWorld(Minecraft mc, String folder) {
		//? if >=1.20.5 {
		mc.createWorldOpenFlows().openWorld(folder, () -> {
			throw new AssertionError("World opening should not be canceled");
		});
		//?} else if >=1.20.4 {
		/*mc.createWorldOpenFlows().checkForBackupAndLoad(folder, () -> {
			throw new AssertionError("World opening should not be canceled");
		});
		*///?} else if >=1.19 {
		/*mc.createWorldOpenFlows().loadLevel(screen(mc), folder);
		*///?} else
		/*mc.loadLevel(folder);*/
	}

	/** Opens the create-world screen, sets it up, and gives back the folder the world will get. */
	//? if >=1.19.4 {
	public static java.nio.file.Path openCreateWorld(Minecraft mc, boolean consistent, Consumer<WorldCreationUiState> adjust) {
		Screen old = screen(mc);
		//? if >=1.21.9 {
		net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, () -> setScreen(mc, old));
		//?} else
		/*net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, old);*/
		if (!(screen(mc) instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen create)) {
			throw new AssertionError("CreateWorldScreen.openFresh did not set the current screen");
		}
		WorldCreationUiState state = create.getUiState();
		if (consistent) {
			var flat = state.getSettings().worldgenLoadContext().lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
					.getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT);
			state.setWorldType(new WorldCreationUiState.WorldTypeEntry(flat));
			state.setSeed("1");
			state.setGenerateStructures(false);
			//? if >=1.21.11 {
			state.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, null);
			state.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, null);
			state.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, null);
			state.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.RESPAWN_RADIUS, 0, null);
			//?} else {
			/*state.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, null);
			state.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, null);
			state.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, null);
			state.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_SPAWN_RADIUS).set(0, null);
			*///?}
		}
		adjust.accept(state);
		return mc.getLevelSource().getBaseDir().resolve(state.getTargetFolder());
	}
	//?} else {
	/*/^ before 1.19.4 the screen keeps its settings itself (and in its world-type part) ^/
	public static java.nio.file.Path openCreateWorld(Minecraft mc, boolean consistent, Consumer<CreateWorldScreen> adjust) {
		Screen old = screen(mc);
		//? if >=1.19 {
		CreateWorldScreen.openFresh(mc, old);
		//?} else
		/^setScreen(mc, CreateWorldScreen.createFresh(old));^/
		if (!(screen(mc) instanceof CreateWorldScreen create)) {
			throw new AssertionError("CreateWorldScreen.openFresh did not set the current screen");
		}
		var access = (com.itsthejimjam.realcamera.test.harness.mixin.CreateWorldAccess) create;
		if (consistent) {
			var gen = (com.itsthejimjam.realcamera.test.harness.mixin.WorldGenAccess) create.worldGenSettingsComponent;
			//? if >=1.19 {
			gen.pm$updateSettings((registries, settings) -> registries.registryOrThrow(net.minecraft.core.Registry.WORLD_PRESET_REGISTRY)
					.getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT).value()
					.createWorldGenSettings(settings.seed(), false, false));
			//?} else
			/^gen.pm$updateSettings(com.itsthejimjam.realcamera.test.harness.mixin.WorldPresetAccess.pm$flat().create(create.worldGenSettingsComponent.registryHolder(), 1L, false, false));^/
			gen.pm$seedEdit().setValue("1");
			var rules = access.pm$gameRules();
			rules.getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, null);
			rules.getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, null);
			rules.getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, null);
			rules.getRule(net.minecraft.world.level.GameRules.RULE_SPAWN_RADIUS).set(0, null);
		}
		adjust.accept(create);
		return mc.getLevelSource().getBaseDir().resolve(access.pm$resultFolder());
	}
	*///?}

	public static boolean experimentalWarningShown(Minecraft mc) {
		//? if >=1.19 {
		return screen(mc) instanceof net.minecraft.client.gui.screens.ConfirmScreen c
				&& c.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
				&& "selectWorld.warning.experimental.title".equals(t.getKey());
		//?} else {
		/*return screen(mc) instanceof net.minecraft.client.gui.screens.ConfirmScreen c
				&& c.getTitle() instanceof net.minecraft.network.chat.TranslatableComponent t
				&& "selectWorld.warning.experimental.title".equals(t.getKey());
		*///?}
	}

	public static boolean backupQuestionShown(Minecraft mc) {
		return screen(mc) instanceof net.minecraft.client.gui.screens.BackupConfirmScreen;
	}

	public static boolean inWorld(Minecraft mc) {
		return mc.level != null;
	}

	public static boolean worldLoaded(Minecraft mc) {
		//? if >=1.21.9 {
		return mc.level != null && !(screen(mc) instanceof net.minecraft.client.gui.screens.LevelLoadingScreen);
		//?} else {
		/*return mc.level != null && !(screen(mc) instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)
				&& !(screen(mc) instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen);
		*///?}
	}

	public static boolean hasSingleplayerServer(Minecraft mc) {
		return mc.getSingleplayerServer() != null;
	}

	/** The "Saving world" screen. */
	private static Screen savingScreen() {
		//? if >=1.20.5 {
		return new net.minecraft.client.gui.screens.GenericMessageScreen(Component.translatable("menu.savingLevel"));
		//?} else
		/*return new net.minecraft.client.gui.screens.GenericDirtMessageScreen(Component.translatable("menu.savingLevel"));*/
	}

	public static void saveAndLeave(Minecraft mc) {
		Screen saving = savingScreen();
		//? if >=1.21.8 {
		mc.level.disconnect(Component.translatable("menu.savingLevel"));
		mc.disconnect(saving, false);
		//?} else if >=1.20.5 {
		/*mc.level.disconnect();
		mc.disconnect(saving, false);
		*///?} else if >=1.20.4 {
		/*mc.level.disconnect();
		mc.disconnect(saving);
		*///?} else {
		/*mc.level.disconnect();
		mc.clearLevel(saving);
		*///?}
	}

	public static void leaveServer(Minecraft mc) {
		//? if >=1.21.8 {
		mc.level.disconnect(Component.literal("Disconnecting"));
		mc.disconnectWithSavingScreen();
		//?} else if >=1.20.5 {
		/*mc.level.disconnect();
		mc.disconnect(savingScreen(), false);
		*///?} else if >=1.20.4 {
		/*mc.level.disconnect();
		mc.disconnect(savingScreen());
		*///?} else {
		/*mc.level.disconnect();
		mc.clearLevel(savingScreen());
		*///?}
	}

	public static int renderDistance(Minecraft mc) {
		return mc.options.getEffectiveRenderDistance();
	}

	/** The center the server last gave the client's chunk cache ({@code ClientChunkCache.updateViewCenter}). */
	public static volatile int viewCenterX;
	public static volatile int viewCenterZ;

	public static boolean chunksDownloaded(Minecraft mc) {
		int dist = renderDistance(mc);
		var level = java.util.Objects.requireNonNull(mc.level);
		int cx = viewCenterX;
		int cz = viewCenterZ;
		for (int dz = -dist; dz <= dist; dz++) {
			for (int dx = -dist; dx <= dist; dx++) {
				//? if >=1.20.5 {
				var full = net.minecraft.world.level.chunk.status.ChunkStatus.FULL;
				//?} else
				/*var full = net.minecraft.world.level.chunk.ChunkStatus.FULL;*/
				//? if >=1.20.2 {
				// the server sends the chunks within a circle (ChunkTrackingView), not the whole square
				if (!net.minecraft.server.level.ChunkTrackingView.isInViewDistance(cx, cz, dist, cx + dx, cz + dz)) {
					continue;
				}
				//?} else {
				/*// before 1.20.2 the server's own test (ChunkMap.isChunkInRange: a rounded square, corners left out)
				if (!net.minecraft.server.level.ChunkMap.isChunkInRange(cx, cz, cx + dx, cz + dz, dist)) {
					continue;
				}
				*///?}
				if (level.getChunk(cx + dx, cz + dz, full, false) == null) {
					return false;
				}
			}
		}
		return true;
	}

	/** The chunks {@link #chunksDownloaded} still waits for (for the error message). */
	public static String missingChunks(Minecraft mc) {
		int dist = renderDistance(mc);
		var level = java.util.Objects.requireNonNull(mc.level);
		StringBuilder out = new StringBuilder("distance " + dist + ", missing");
		int n = 0;
		for (int dz = -dist; dz <= dist; dz++) {
			for (int dx = -dist; dx <= dist; dx++) {
				//? if >=1.20.2 {
				if (!net.minecraft.server.level.ChunkTrackingView.isInViewDistance(viewCenterX, viewCenterZ, dist, viewCenterX + dx, viewCenterZ + dz)) {
					continue;
				}
				//?} else {
				/*if (!net.minecraft.server.level.ChunkMap.isChunkInRange(viewCenterX, viewCenterZ, viewCenterX + dx, viewCenterZ + dz, dist)) {
					continue;
				}
				*///?}
				//? if >=1.20.5 {
				var full = net.minecraft.world.level.chunk.status.ChunkStatus.FULL;
				//?} else
				/*var full = net.minecraft.world.level.chunk.ChunkStatus.FULL;*/
				if (level.getChunk(viewCenterX + dx, viewCenterZ + dz, full, false) == null && n++ < 12) {
					out.append(' ').append(dx).append(',').append(dz);
				}
			}
		}
		return out.append(" (").append(n).append(')').toString();
	}

	public static boolean chunksRendered(Minecraft mc) {
		var level = java.util.Objects.requireNonNull(mc.level);
		//? if >=1.20.2 {
		boolean all = mc.levelRenderer.hasRenderedAllSections();
		//?} else
		/*boolean all = mc.levelRenderer.hasRenderedAllChunks();*/
		return ((ClientLevelAccess) level).pm$lightUpdateQueue().isEmpty() && all;
	}
}
