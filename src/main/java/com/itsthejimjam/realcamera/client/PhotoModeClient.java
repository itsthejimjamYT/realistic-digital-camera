package com.itsthejimjam.realcamera.client;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.block.TripodBlockEntity;
import com.itsthejimjam.realcamera.client.menu.CameraBodyScreen;
import com.itsthejimjam.realcamera.client.menu.CameraWorkbenchScreen;

//? if fabric {
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
//?}

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.itsthejimjam.realcamera.block.TripodBlock;

//? if fabric {
public class PhotoModeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		registerRenderers();
		start();
		events();
	}
//?} else
/*public class PhotoModeClient {*/

	/** Screens of the camera body / drone, the workbench and the station; the tripod; the print on the wall. (NeoForge and
	 *  Forge have events for these before 26.4: {@link Loader}.) */
	static void registerRenderers() {
		//? if >=26.4 {
		/*// 26.4 keeps these in the client's own registries, under the id of the menu / block entity / entity they belong to
		com.itsthejimjam.realcamera.Reg.add(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
				PhotoMode.id("camera_body"), (MenuScreens.ScreenConstructor<com.itsthejimjam.realcamera.menu.CameraBodyMenu, CameraBodyScreen>) CameraBodyScreen::new);
		com.itsthejimjam.realcamera.Reg.add(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
				PhotoMode.id("camera_workbench"), (MenuScreens.ScreenConstructor<com.itsthejimjam.realcamera.menu.WorkbenchMenu, CameraWorkbenchScreen>) CameraWorkbenchScreen::new);
		com.itsthejimjam.realcamera.Reg.add(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
				PhotoMode.id("editing_station"), (MenuScreens.ScreenConstructor<com.itsthejimjam.realcamera.menu.EditingStationMenu,
						com.itsthejimjam.realcamera.client.menu.EditingStationScreen>) com.itsthejimjam.realcamera.client.menu.EditingStationScreen::new);
		com.itsthejimjam.realcamera.Reg.add(net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
				PhotoMode.id("tripod"), (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<com.itsthejimjam.realcamera.block.TripodBlockEntity, TripodRenderState>) TripodBlockEntityRenderer::new);
		com.itsthejimjam.realcamera.Reg.add(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
				PhotoMode.id("print"), (net.minecraft.client.renderer.entity.EntityRendererProvider<com.itsthejimjam.realcamera.print.PrintEntity>) com.itsthejimjam.realcamera.client.print.PrintRenderer::new);
		com.itsthejimjam.realcamera.Reg.add(net.minecraft.client.core.registries.BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE,
				PhotoMode.id("print"), com.itsthejimjam.realcamera.client.print.PrintItemRenderer.Unbaked.MAP_CODEC);
		*///?} else if fabric {
		MenuScreens.register(PhotoMode.CAMERA_BODY_MENU, CameraBodyScreen::new);
		MenuScreens.register(PhotoMode.WORKBENCH_MENU, CameraWorkbenchScreen::new);
		//? if >=1.21.9 {
		net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
				PhotoMode.TRIPOD_BE, TripodBlockEntityRenderer::new);
		//?} else if >=1.19 {
		/*net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(PhotoMode.TRIPOD_BE, OldTripodRenderer::new);
		*///?} else
		/*net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(PhotoMode.TRIPOD_BE, OldTripodRenderer::new);*/
		MenuScreens.register(PhotoMode.EDITING_STATION_MENU, com.itsthejimjam.realcamera.client.menu.EditingStationScreen::new);
		//? if >=1.21.9 {
		net.minecraft.client.renderer.entity.EntityRenderers.register(
				PhotoMode.PRINT_ENTITY, com.itsthejimjam.realcamera.client.print.PrintRenderer::new);
		//?} else
		/*net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(PhotoMode.PRINT_ENTITY, com.itsthejimjam.realcamera.client.print.PrintRenderer::new);*/
		//?}
	}

	/** The start on every loader, once the game exists. */
	static void start() {
		com.itsthejimjam.realcamera.client.print.PrintPhotos.init();
		com.itsthejimjam.realcamera.client.print.PrintItemRenderer.init();
		Loader.tickStart(PhotoModeSession::onStartClientTick);
		Loader.tickEnd(PhotoModeSession::onEndClientTick);
		PhotoControls.init();   // settings, keys, HUD

		Loader.disconnected(() -> {
			if (PhotoModeSession.isActive()) {
				PhotoModeSession.forceReset();
			}
		});

		// Capture the server-synced recipe set so JEI can list our custom bench recipes.
		SyncedRecipes.init();

		PhotoMode.LOGGER.info("[Photo Mode] client ready");
	}

	//? if fabric {
	/** Fabric's events (NeoForge's and Forge's are in {@link Loader}). */
	private static void events() {
		//? if <1.21.2 {
		/*// the print in the hand before it is hung: before 1.21.2 the game has no entity pass to hook (PrintPreviewMixin), so
		// Fabric's event after the entities, with the same camera-relative pose and buffers
		net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(context ->
				com.itsthejimjam.realcamera.client.print.PrintPreview.draw(context.matrixStack(), context.consumers(),
						context.camera().getPosition()));
		*///?}
		net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback.EVENT.register(data ->
				data instanceof com.itsthejimjam.realcamera.print.PrintItem.Picture picture
						? new com.itsthejimjam.realcamera.client.print.PrintTooltip(picture.print()) : null);

		// Right-clicking a camera enters photo mode. Client-only; the server never sees
		// it. Shift+right-click on the camera body opens its loadout menu instead — that
		// is handled server-side in PhotoMode.onInitialize (this side just returns
		// SUCCESS so the vanilla use is consumed without entering photo mode).
		//? if >=1.21.2 {
		UseItemCallback.EVENT.register(PhotoModeClient::useItem);
		//?} else {
		/*UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack held = player.getItemInHand(hand);
			return useItem(player, level, hand) == InteractionResult.SUCCESS
					? net.minecraft.world.InteractionResultHolder.success(held) : net.minecraft.world.InteractionResultHolder.pass(held);
		});
		*///?}

		UseBlockCallback.EVENT.register(PhotoModeClient::useBlock);
	}
	//?}

	// A placed tripod. Right-clicking a MOUNTED stand (empty hand or the camera) takes
	// you into photo mode from the stand's position, movement locked. Mounting a
	// camera body onto a bare stand is left to the server (TripodBlock.useItemOn).
	static InteractionResult useBlock(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.Level level,
			net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hitResult) {
		if (!level.isClientSide() || PhotoModeSession.isActive() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		BlockState clicked = level.getBlockState(hitResult.getBlockPos());
		if (!clicked.is(PhotoMode.TRIPOD)) {
			return InteractionResult.PASS;
		}
		BlockPos pos = TripodBlock.basePos(clicked, hitResult.getBlockPos());   // the LOWER half
		BlockState tState = level.getBlockState(pos);
		if (!tState.getValue(TripodBlock.MOUNTED)) {
			return InteractionResult.PASS;
		}
		ItemStack held = player.getItemInHand(hand);
		if (!held.isEmpty() && !PhotoMode.isCameraBody(held)) {
			return InteractionResult.PASS;
		}
		if (level.getBlockEntity(pos) instanceof TripodBlockEntity be && !be.getCamera().isEmpty()) {
			ItemStack cam = be.getCamera();
			ItemStack lens = PhotoMode.loadoutLens(cam);
			ItemStack filter = PhotoMode.loadoutFilter(cam);
			// Start the view pointing the way the lens points.
			Direction face = tState.getValue(TripodBlock.FACING);
			player.setYRot(face.toYRot());
			player.setXRot(0.0f);
			PhotoModeSession.setTripodAnchor(new Vec3(pos.getX() + 0.5, pos.getY() + 1.6, pos.getZ() + 0.5));
			PhotoModeSession.setTripodPos(pos);
			PhotoModeSession.toggle(PhotoModeSession.Mode.CAMERA, PhotoMode.CAMERA_BODY,
					lens.isEmpty() ? null : PhotoMode.lensSpec(lens.getItem()),
					filter.isEmpty() ? com.itsthejimjam.realcamera.FilterSpec.NONE
							: PhotoMode.filterSpec(filter.getItem()),
					true);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	private static void enterWithBody(ItemStack body) {
		ItemStack lensStack = PhotoMode.loadoutLens(body);
		ItemStack filterStack = PhotoMode.loadoutFilter(body);
		PhotoModeSession.toggle(PhotoModeSession.Mode.CAMERA, body.getItem(),
				lensStack.isEmpty() ? null : PhotoMode.lensSpec(lensStack.getItem()),
				filterStack.isEmpty() ? com.itsthejimjam.realcamera.FilterSpec.NONE
						: PhotoMode.filterSpec(filterStack.getItem()),
				false);
	}

	static InteractionResult useItem(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.Level level,
			net.minecraft.world.InteractionHand hand) {
		if (!level.isClientSide()) {
			return InteractionResult.PASS;
		}
		if (PhotoModeSession.isActive()) {
			return InteractionResult.SUCCESS; // exit is edge-detected in onEndClientTick
		}
		ItemStack held = player.getItemInHand(hand);

		if (com.itsthejimjam.realcamera.print.Album.is(held)) {
			McWorld.setScreen(new com.itsthejimjam.realcamera.client.menu.AlbumScreen(hand == net.minecraft.world.InteractionHand.OFF_HAND));
			return InteractionResult.SUCCESS;
		}
		if (hand == net.minecraft.world.InteractionHand.OFF_HAND && PhotoMode.hasLoadout(held)) {
			// its card, its lens and its menu are all looked for in the main hand: from here it flew but could not take a photo
			Toast.show("Hold the " + (PhotoMode.isDrone(held) ? "drone" : "camera") + " in your main hand");
			return InteractionResult.SUCCESS;
		}
		if (PhotoMode.isDrone(held)) {
			if (player.isShiftKeyDown()) {
				return InteractionResult.SUCCESS; // server opens its card slot
			}
			PhotoModeSession.toggle(PhotoModeSession.Mode.DRONE, held.getItem(), null, null, false);
			return InteractionResult.SUCCESS;
		}
		if (PhotoMode.isCameraBody(held)) {
			if (player.isShiftKeyDown()) {
				return InteractionResult.SUCCESS; // server opens the loadout menu
			}
			enterWithBody(held); // handheld; a mounted tripod is a placed block
			return InteractionResult.SUCCESS;
		}
		if (PhotoMode.isCreativeCamera(held)) {
			PhotoModeSession.toggle(PhotoModeSession.Mode.CAMERA, held.getItem(), null, null, false);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}
}
