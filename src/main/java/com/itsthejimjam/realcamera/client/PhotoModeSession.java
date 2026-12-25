package com.itsthejimjam.realcamera.client;

import com.itsthejimjam.realcamera.FilterSpec;
import com.itsthejimjam.realcamera.LensSpec;
import com.itsthejimjam.realcamera.PhotoMode;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The camera item's side of photo mode: which device is up (camera body, creative camera, drone, tripod), what its
 * installed lens and filter allow, how steady it is held, and the keys and input while it is raised. Every picture
 * setting lives in {@link FilterSession}, which is switched on and off from here. All client-side; singleplayer only.
 */
public final class PhotoModeSession {
	/** Camera fly speed, blocks per tick. Tuned by feel during testing. */
	private static final double HORIZONTAL_SPEED = 0.35;
	private static final double VERTICAL_SPEED = 0.30;

	private PhotoModeSession() {
	}

	/** How the viewpoint moves while in photo mode. */
	public enum Mode {
		/** Handheld camera: you walk your character around (survival physics), no flight. */
		CAMERA,
		/** Drone: free flight, character frozen in place — for aerial shots. */
		DRONE,
	}

	private static boolean active = false;
	private static Mode mode = Mode.CAMERA;
	private static FreeCameraEntity camera = null;
	private static CameraType savedCameraType = null;
	/** DRONE mode stashes the player's held items so the character isn't shown clutching
	 *  the drone while it's "flying". Restored on exit. */
	private static ItemStack stashMain = ItemStack.EMPTY;
	private static ItemStack stashOff = ItemStack.EMPTY;
	/** Which camera/drone item opened this session — used to colour the shutter sound. */
	private static Item deviceItem = PhotoMode.CREATIVE_CAMERA;

	/** The equipped lens (its focal range and widest apertures bind the dials); null for a body without glass and for
	 *  the lens-less creative camera / drone. */
	private static LensSpec activeLens = null;
	private static String lensLabel = "";

	/** The installed filter's effect, when the filters don't come from the panel (creative camera). */
	private static float filterNd = 0.0f;
	private static float filterPolar = 0.0f;
	private static float filterMist = 0.0f;
	private static boolean filtersFromPanel = true;
	private static String filterLabel = "";

	// --- handheld camera shake (survival CAMERA BODY only) --------------------

	/** Smoothed shake magnitude 0..1; the render-frame yaw/pitch wobble it drives. */
	private static float shakeAmt = 0.0f;
	private static float shakeYaw = 0.0f;
	private static float shakePitch = 0.0f;
	/** The body was mounted on a placed tripod block — movement is locked and the
	 *  camera is dead steady (no handheld shake). */
	private static boolean tripodMounted = false;

	public static boolean tripodMounted() {
		return tripodMounted;
	}

	/** When entering from a placed tripod block: the world position the camera sits at
	 *  (the stand's head). Null when shooting handheld (camera stays at the player). */
	private static Vec3 tripodAnchor = null;
	/** The tripod's (LOWER half) block position when shooting from one — for the loadout
	 *  menu and mid-session lens reloads. Null when handheld. */
	private static net.minecraft.core.BlockPos tripodPos = null;

	public static void setTripodAnchor(Vec3 v) {
		tripodAnchor = v;
	}

	public static void setTripodPos(net.minecraft.core.BlockPos p) {
		tripodPos = p == null ? null : p.immutable();
	}

	public static Vec3 tripodAnchor() {
		return active ? tripodAnchor : null;
	}

	/** True while photo mode is running from a placed tripod. The tripod's block-entity
	 *  renderer reads this and draws nothing, so the stand + camera stay out of frame. */
	public static boolean shootingFromTripod() {
		return active && tripodMounted && tripodAnchor != null;
	}

	/** A handheld survival body session (whatever its support state). */
	private static boolean bodyShooting() {
		return active && mode == Mode.CAMERA && deviceItem == PhotoMode.CAMERA_BODY;
	}

	/** True when the handheld wobble should be applied to the camera this frame. */
	public static boolean shakeActive() {
		return bodyShooting() && !tripodMounted;
	}

	private static boolean braced() {
		return Minecraft.getInstance().options.keyShift.isDown();
	}

	/** Small deterministic per-sub-frame hash [0,1) — decorrelates the shader pack's
	 *  dither across the motion-blur stack so it averages out instead of banding. */
	private static float hash1(int n) {
		n = (n ^ 61) ^ (n >>> 16);
		n += n << 3;
		n ^= n >>> 4;
		n *= 0x27d4eb2d;
		n ^= n >>> 15;
		return (n & 0xffffff) / (float) 0x1000000;
	}

	/** How far the shutter sits below the 1/focal reciprocal rule, in stops (0 if at or
	 *  above it). Drives both the shake amplitude and the motion-blur sweep. */
	private static float shakeStopsBelow() {
		double sec = FilterSession.getShutterSeconds();
		float focal = Math.max(8.0f, FilterSession.focalLengthMm());
		return (float) Mc.clamp(Math.log(sec * focal) / Math.log(2.0), 0.0, 6.0);
	}

	/** Target shake, before smoothing: grows as the shutter drops below the 1/focal
	 *  reciprocal rule and as focal length climbs. Zero on a tripod; ~halved braced. */
	private static float shakeTarget() {
		if (!shakeActive()) {
			return 0.0f;
		}
		float amt = shakeStopsBelow() / 6.0f;
		return braced() ? amt * 0.45f : amt;
	}

	/** This shot is a handheld camera-body frame slow enough to shake — the capture
	 *  switches to the multi-frame path so the wobble becomes real motion blur. */
	public static boolean handheldShakeShot() {
		return shakeTarget() > 0.0f;
	}

	/** Advance the shake model. Called each render frame from {@code CameraShakeMixin}. */
	public static void tickShake() {
		shakeAmt += (shakeTarget() - shakeAmt) * 0.14f;

		if (PhotoCapture.isLongExposureStacking() && shakeTarget() > 0.0f) {
			// Sweep the camera along a tilted axis across the exposure so the stacked
			// frames integrate a directional smear that lengthens with slowness, plus a
			// tiny per-sub-frame random nudge so the shader dither averages smooth.
			float p = PhotoCapture.exposureProgress01();          // 0..1 across the stack
			float mag = shakeTarget();
			float sweep = mag * (0.4f + 0.5f * shakeStopsBelow());  // total degrees
			float off = (p - 0.5f) * sweep;
			int f = PhotoCapture.stackedFrames();
			float jit = 0.04f + mag * 0.12f;
			shakeYaw = off * 0.93f + (hash1(f * 2 + 1) - 0.5f) * jit;
			shakePitch = off * 0.36f + (hash1(f * 2 + 7) - 0.5f) * jit;
			return;
		}
		if (PhotoCapture.wantsBigFrame()) {
			return;   // RESIZING / DEVELOP / non-blur EXPOSING: hold the framing
		}
		double t = System.nanoTime() * 1.0e-9;
		float a = shakeAmt * 0.8f;   // peak ~0.85 deg
		shakeYaw = a * (float) (0.55 * Math.sin(t * 1.7)
				+ 0.22 * Math.sin(t * 4.3 + 1.1) + 0.30 * Math.sin(t * 0.6 + 2.0));
		shakePitch = a * (float) (0.50 * Math.sin(t * 2.1 + 0.7)
				+ 0.20 * Math.sin(t * 5.1 + 2.3) + 0.28 * Math.sin(t * 0.5 + 0.3));
	}

	/** Shutter time at/above which a capture switches to the multi-frame motion-blur
	 *  path. A steady camera uses the fixed world-motion threshold (1/40 s); a handheld
	 *  camera body uses the lens's 1/focal reciprocal rule (a stop more lenient when
	 *  braced), so a long lens starts blurring far sooner. */
	public static double motionBlurTriggerSeconds() {
		double worldMotion = 1.0 / 40.0;
		if (!shakeActive()) {
			return worldMotion;
		}
		double recip = 1.0 / Math.max(8.0f, FilterSession.focalLengthMm());
		if (braced()) {
			recip *= 2.0;
		}
		return Math.min(worldMotion, recip);
	}

	public static boolean willLongExpose() {
		return FilterSession.getShutterSeconds() >= motionBlurTriggerSeconds();
	}

	public static float shakeYawDeg() {
		return shakeYaw;
	}

	public static float shakePitchDeg() {
		return shakePitch;
	}

	/** Shake magnitude 0..1 (for HUD state colour). */
	public static float handheldShake01() {
		return shakeAmt;
	}

	/** Directional-smear amount for {@code blit.fsh} — only for a single-frame capture
	 *  (a long exposure does real multi-frame motion blur instead, so no fake smear). */
	public static float captureShakeBlur01() {
		if (!PhotoCapture.wantsBigFrame() || PhotoCapture.isLongExposureCapture()) {
			return 0.0f;
		}
		return Math.min(1.0f, shakeAmt * 1.4f);
	}

	/** Support state for the HUD: "" for non-body cameras, else TRIPOD/BRACED/HANDHELD. */
	public static String shakeState() {
		if (!bodyShooting()) {
			return "";
		}
		if (tripodMounted) {
			return "TRIPOD";
		}
		return braced() ? "BRACED" : "HANDHELD";
	}

	/** Advance the (already-frozen) world by exactly this many ticks, then stop — the
	 *  same deterministic mechanism behind vanilla's {@code /tick step}. Long exposure
	 *  uses this per sub-frame instead of a continuous boosted tick rate so the amount
	 *  of game-time (and therefore sky/star rotation) covered by the shot depends only
	 *  on shutter speed, never on how long a sub-frame's render/readback happens to take
	 *  in real time. */
	public static void stepWorldTicks(int ticks) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null) {
			stepQueued = true;
			server.execute(() -> {
				server.tickRateManager().setFrozenTicksToRun(ticks);
				stepQueued = false;
			});
		}
	}

	/** Asked for, not taken up by the server's thread yet. */
	private static volatile boolean stepQueued = false;

	/** True while the server is still working through a {@link #stepWorldTicks} request. */
	public static boolean isWorldStepping() {
		var server = Minecraft.getInstance().getSingleplayerServer();
		return server != null && (stepQueued || server.tickRateManager().frozenTicksToRun() > 0);
	}

	public static boolean isActive() {
		return active;
	}

	public static FreeCameraEntity getCamera() {
		return camera;
	}

	public static Mode mode() {
		return mode;
	}

	public static boolean isDrone() {
		return active && mode == Mode.DRONE;
	}

	public static boolean isCameraMode() {
		return active && mode == Mode.CAMERA;
	}

	/** The Editor, Time / Weather and Freeze Time are the creative camera's alone (James, 2026-12-17): on the crafted
	 *  cameras, what was set with the creative one is kept but has no effect. */
	public static boolean studioTools() {
		return deviceItem == PhotoMode.CREATIVE_CAMERA;
	}

	public static Item deviceItem() {
		return deviceItem;
	}

	public static float filterNd() {
		return filterNd;
	}

	public static float filterPolar() {
		return filterPolar;
	}

	public static float filterMist() {
		return filterMist;
	}

	public static boolean filtersFromPanel() {
		return filtersFromPanel;
	}

	public static String lensLabel() {
		return lensLabel;
	}

	public static String filterLabel() {
		return filterLabel;
	}

	/** The installed lens; null = none (or a device without one). */
	public static LensSpec lens() {
		return active ? activeLens : null;
	}

	/** A camera body was activated with no lens installed: the finder shows white and
	 *  the shutter is disabled, exactly like a real body with no glass on the mount. */
	public static boolean noLensAttached() {
		return active && deviceItem == PhotoMode.CAMERA_BODY && activeLens == null;
	}

	/**
	 * Enter (or exit) photo mode. {@code lens} null ⇒ continuous zoom (creative camera);
	 * otherwise the zoom clamps to the lens's focal range. {@code filter} null ⇒ filters
	 * are panel-driven (creative / drone); otherwise the installed filter's fixed effect.
	 */
	public static void toggle(Mode m, Item device, LensSpec lens, FilterSpec filter) {
		toggle(m, device, lens, filter, false);
	}

	public static void toggle(Mode m, Item device, LensSpec lens, FilterSpec filter, boolean tripod) {
		if (active) {
			exit();
			return;
		}
		deviceItem = device;
		tripodMounted = tripod && device == PhotoMode.CAMERA_BODY;
		if (!tripodMounted) {
			tripodAnchor = null;
			tripodPos = null;
		}
		applyLensAndFilter(m, lens, filter);
		enter(m);
	}

	/** Re-read the held camera body's loadout mid-session — called (a few ticks after,
	 *  to let the edit sync) when the loadout menu closes, so slotting a lens without
	 *  leaving the finder actually takes effect. */
	public static void queueReloadLoadout() {
		reloadPending = 5;
	}

	private static int reloadPending = 0;
	/** Ticks the drone stays in the hand on this side, waiting for its card slot to open. */
	private static int droneSlotWait = 0;

	/** The camera body in use: the one on the tripod, else the one in the hand. */
	private static ItemStack bodyStack() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return ItemStack.EMPTY;
		}
		if (tripodPos != null) {
			return mc.level.getBlockEntity(tripodPos) instanceof com.itsthejimjam.realcamera.block.TripodBlockEntity be
					? be.getCamera() : ItemStack.EMPTY;
		}
		return mc.player.getMainHandItem();
	}

	// --- memory card (the crafted cameras; the creative camera has none) ---

	/** The card photos go on now: the one in the camera body or in the drone (James 2026-12-18: no card in it, no photo). */
	public static ItemStack card() {
		Minecraft mc = Minecraft.getInstance();
		if (!active || studioTools() || mc.player == null) {
			return ItemStack.EMPTY;
		}
		if (deviceItem != PhotoMode.DRONE) {
			return PhotoMode.loadoutCard(bodyStack());
		}
		// while it flies the drone is out of the hand, kept in stashMain
		ItemStack drone = PhotoMode.isDrone(mc.player.getMainHandItem()) ? mc.player.getMainHandItem() : stashMain;
		return PhotoMode.isDrone(drone) ? PhotoMode.loadoutCard(drone) : ItemStack.EMPTY;
	}

	/** The message that takes photo {@code name} (empty = all of them) off the card of the camera in use; null without a card. */
	public static java.util.function.Function<String, com.itsthejimjam.realcamera.card.CardPayloads.Erase> cardEraser() {
		if (card().isEmpty()) {
			return null;
		}
		var stand = java.util.Optional.ofNullable(tripodPos);
		boolean drone = deviceItem == PhotoMode.DRONE;
		return name -> new com.itsthejimjam.realcamera.card.CardPayloads.Erase(stand, drone, name);
	}

	/** For the menu's View Photos row: "5 / 12", or "No card". */
	public static String cardCount() {
		ItemStack card = card();
		return card.isEmpty() ? "No card" : com.itsthejimjam.realcamera.card.MemoryCard.photos(card).size() + " / "
				+ com.itsthejimjam.realcamera.card.MemoryCard.capacity(card);
	}

	/** Why {@code frames} more photos cannot be taken (a short line for the player), or null. Creative mode needs a card too. */
	public static String cardProblem(int frames) {
		if (!active || studioTools()) {
			return null;
		}
		ItemStack card = card();
		if (card.isEmpty()) {
			return deviceItem == PhotoMode.DRONE
					? "No memory card in the drone: press " + Minecraft.getInstance().options.keyInventory.getTranslatedKeyMessage().getString()
					: "No memory card in the camera";
		}
		int room = com.itsthejimjam.realcamera.card.MemoryCard.room(card);
		return room >= frames ? null : room == 0 ? "Memory card full"
				: "Memory card has room for " + room + " more, this takes " + frames;
	}

	/** For the viewfinder: "CARD 5/12", "NO CARD", or "" with the creative camera. */
	public static String cardLabel() {
		if (!active || studioTools()) {
			return "";
		}
		ItemStack card = card();
		return card.isEmpty() ? "NO CARD" : "CARD "
				+ com.itsthejimjam.realcamera.card.MemoryCard.photos(card).size() + "/"
				+ com.itsthejimjam.realcamera.card.MemoryCard.capacity(card);
	}

	/** The message that puts photo {@code name} on the card of the camera in use; null when it has no card to go on. */
	public static java.util.function.Function<String, com.itsthejimjam.realcamera.card.CardPayloads.Taken> cardWriter() {
		if (card().isEmpty()) {
			return null;
		}
		var stand = java.util.Optional.ofNullable(tripodPos);
		boolean drone = deviceItem == PhotoMode.DRONE;
		return name -> new com.itsthejimjam.realcamera.card.CardPayloads.Taken(stand, drone, name);
	}

	private static void reloadLoadout() {
		if (!active || deviceItem != PhotoMode.CAMERA_BODY) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		ItemStack body = bodyStack();
		if (!PhotoMode.isCameraBody(body)) {
			return;
		}
		boolean wasNoLens = noLensAttached();
		ItemStack lensStack = PhotoMode.loadoutLens(body);
		ItemStack filterStack = PhotoMode.loadoutFilter(body);
		applyLensAndFilter(mode,
				lensStack.isEmpty() ? null : PhotoMode.lensSpec(lensStack.getItem()),
				filterStack.isEmpty() ? FilterSpec.NONE : PhotoMode.filterSpec(filterStack.getItem()));
		if (wasNoLens && activeLens != null) {
			FilterSession.setFocalMm(activeLens.focalMin());   // just got glass: start at its short end
		}
	}

	private static void applyLensAndFilter(Mode m, LensSpec lens, FilterSpec filter) {
		activeLens = lens;
		lensLabel = lens == null ? "" : lens.rangeLabel();
		FilterSession.onLensChanged(lens);

		if (m == Mode.DRONE) {
			// The drone is a bare aerial camera — no filters, no Rig panel.
			filtersFromPanel = false;
			filterNd = filterPolar = filterMist = 0.0f;
			filterLabel = "";
		} else if (filter != null && !filter.isEmpty()) {
			filtersFromPanel = false;
			filterNd = filter.ndStops();
			filterPolar = filter.polarizer();
			filterMist = filter.mist();
			filterLabel = filter.ndStops() > 0 ? "ND"
					: filter.polarizer() > 0 ? "Polarizer" : "Mist";
		} else if (filter != null) {
			filtersFromPanel = false;
			filterNd = filterPolar = filterMist = 0.0f;
			filterLabel = "";
		} else {
			filtersFromPanel = true;
			filterLabel = "";
			// panel filter values persist like the other panel settings — leave as-is
		}
	}

	public static void enter(Mode m) {
		mode = m;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (!mc.hasSingleplayerServer()) {
			overlay(mc.player, Component.literal("Photo mode is singleplayer-only for now"));
			return;
		}

		// Photo settings (exposure, recipe, framing, aids) deliberately persist between
		// sessions — set up a shot, leave to reposition, come back to the same look.
		// "RESET ALL SETTINGS" in the panel clears them on demand.
		FilterSession.shaderPathLogged = false;
		FilterSession.depthSwapLogged = false;
		FilterSession.afterLevelLogged = false;

		if (mode == Mode.DRONE) {
			setDroneActive(true);
		} else {
			// Handheld: the player IS the camera and walks around normally.
			camera = null;
		}

		savedCameraType = mc.options.getCameraType();
		// Both modes use a first-person camera type: it keeps third-party third-person
		// camera mods dormant so they don't fight our view control. In DRONE
		// mode DroneCameraMixin moves the camera onto the drone and CameraDetachedMixin
		// forces the "detached" flag so the frozen character still renders in frame.
		mc.options.setCameraType(CameraType.FIRST_PERSON);
		// Vanilla hotbar/crosshair/effects are suppressed by HudSuppressMixin while active;
		// the framing overlay is drawn by SettingsOverlay.

		// The world keeps ticking while you shoot — mobs move, water flows, time passes.
		// (A photo holds it while it is taken; a long exposure steps it tick by tick.)
		active = true;
		leaveAfterShot = false;
		bodyMovedFar = false;
		lastBody = null;
		sessionPlayer = mc.player;
		FilterSession.enter();
		wasUseKeyDown = mc.options.keyUse.isDown();
		overlay(mc.player, Component.literal(mode == Mode.DRONE
				? "Drone  ·  fly to compose  ·  scroll zoom  ·  right-click to exit"
				: "Camera  ·  walk to compose  ·  scroll zoom  ·  right-click to exit"));
		// The blur's switches, for the log: James 2026-12-19 had no blur in the viewfinder once, gone after reloading the world.
		PhotoMode.LOGGER.info("[Photo Mode] entered ({}); blur: depth of field {}, live blur {}, preview key {}", mode,
				FilterSession.depthOfField(), FilterSession.liveBlur(), DofParams.previewBlur());
		DofParams.newSession();
	}

	/** Spin up / tear down the free-flying drone camera. Used by {@link #enter} and by
	 *  the creative camera's live Walk⇄Fly toggle. */
	private static void setDroneActive(boolean on) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (on) {
			if (camera != null) {
				return;
			}
			// Free-flying camera. The player stays the camera entity (so the character
			// keeps rendering); DroneCameraMixin moves the view onto this drone. The held
			// items are hidden — the drone is "in the air", not in hand.
			camera = new FreeCameraEntity(mc.level);
			camera.copyFrom(mc.player);
			Vec3 eye = mc.player.getEyePosition();
			Vec3 back = mc.player.getLookAngle().scale(-2.6);
			// from the player's eyes (the drone's are 0.4 up) back to its place, as far as nothing is in the way: it once started inside the wall
			Vec3 from = new Vec3(eye.x, eye.y - 0.4, eye.z), way = new Vec3(back.x, back.y + 1.0, back.z), at = from;
			for (int i = 1; i <= 26; i++) {
				Vec3 next = from.add(way.scale(i / 26.0));
				camera.placeAt(next.x, next.y, next.z, mc.player.getYRot(), mc.player.getXRot());
				if (!mc.level.noCollision(camera)) {
					break;
				}
				at = next;
			}
			camera.placeAt(at.x, at.y, at.z, mc.player.getYRot(), mc.player.getXRot());
			stashMain = mc.player.getItemInHand(InteractionHand.MAIN_HAND).copy();
			stashOff = mc.player.getItemInHand(InteractionHand.OFF_HAND).copy();
			mc.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			mc.player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			mode = Mode.DRONE;
		} else {
			camera = null;
			restoreHeldItems(mc);
			mode = Mode.CAMERA;
		}
	}

	/** Creative camera only: swap between walking the character and flying a drone camera,
	 *  without leaving photo mode. */
	public static void toggleMovement() {
		if (!active || deviceItem != PhotoMode.CREATIVE_CAMERA) {
			return;
		}
		boolean toFly = mode != Mode.DRONE;
		setDroneActive(toFly);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			overlay(mc.player, Component.literal(toFly ? "Fly" : "Walk"));
		}
	}

	/** Panel cell: 0 = Walk, 1 = Fly. */
	public static final String[] MOVEMENT_OPTIONS = {"Walk", "Fly"};

	public static int movementIndex() {
		return mode == Mode.DRONE ? 1 : 0;
	}

	public static void setMovementIndex(int i) {
		boolean wantFly = i == 1;
		if (active && deviceItem == PhotoMode.CREATIVE_CAMERA && wantFly != (mode == Mode.DRONE)) {
			setDroneActive(wantFly);
		}
	}

	public static void stepMovement(int dir) {
		setMovementIndex(movementIndex() == 0 ? 1 : 0);
	}

	public static void resetMovement() {
		setMovementIndex(0);
	}

	/** True when the panel should show a movement (Walk/Fly) cell. */
	public static boolean movementToggleAvailable() {
		return active && deviceItem == PhotoMode.CREATIVE_CAMERA;
	}

	/** Put the drone-stashed held items back on the player. */
	private static void restoreHeldItems(Minecraft mc) {
		if (stashMain.isEmpty() && stashOff.isEmpty()) {
			return;
		}
		if (mc.player != null) {
			mc.player.setItemInHand(InteractionHand.MAIN_HAND, stashMain);
			mc.player.setItemInHand(InteractionHand.OFF_HAND, stashOff);
		}
		stashMain = ItemStack.EMPTY;
		stashOff = ItemStack.EMPTY;
	}

	public static void exit() {
		Minecraft mc = Minecraft.getInstance();
		active = false;
		tripodMounted = false;
		tripodAnchor = null;
		tripodPos = null;
		shakeAmt = shakeYaw = shakePitch = 0.0f;
		restoreHeldItems(mc);

		if (mc.player != null) {
			mc.setCameraEntity(mc.player);
			mc.player.input = new KeyboardInput(mc.options);
		} else {
			mc.setCameraEntity(null);
		}
		if (savedCameraType != null) {
			mc.options.setCameraType(savedCameraType);
			savedCameraType = null;
		}
		FilterSession.exit();   // drops a photo being taken, lets time run again
		camera = null;
		CustomRecipes.save();
		JbsConfig.saveIfDirty();
		clearHint();
		PhotoMode.LOGGER.info("[Photo Mode] exited");
	}

	private static boolean wasUseKeyDown = false;
	/** The right button was pressed while a photo was taken: the camera goes down as soon as it is done. */
	private static boolean leaveAfterShot;
	/** This press of the right button has put the camera down (or dropped a photo): it does nothing else until it is let go. */
	private static boolean usePressSpent;
	/** The camera body last seen in the hand, and the glass in it. */
	private static ItemStack lastBody;
	private static net.minecraft.world.item.Item lastLens, lastFilter;
	/** The world has moved the player away from under the drone. */
	private static boolean bodyMovedFar;

	/** The world is moving the player right now (TeleportMixin). */
	public static boolean worldMoves;

	/** The right button must not open or use what is behind the camera. */
	public static boolean holdsUseKey() {
		return active || usePressSpent;
	}

	/** The player who raised the camera (not the one a respawn has just made). */
	public static boolean isSessionPlayer(net.minecraft.world.entity.Entity e) {
		return active && e == sessionPlayer;
	}

	/** The world moved the player (a teleport): over 16 blocks the drone does not stay behind (this mod's choice). */
	public static void bodyMoved(double distance) {
		bodyMovedFar |= mode == Mode.DRONE && distance > 16.0;
	}

	/** Another camera body in the hand (its number key): its glass, not that of the one before. */
	private static void followBody(ItemStack body) {
		if (body == lastBody) {
			return;
		}
		boolean first = lastBody == null;
		lastBody = body;
		var lens = PhotoMode.loadoutLens(body).getItem();
		var filter = PhotoMode.loadoutFilter(body).getItem();
		if (!first && (lens != lastLens || filter != lastFilter)) {
			reloadLoadout();
		}
		lastLens = lens;
		lastFilter = filter;
	}
	/** The player who raised the camera: a respawn or another dimension makes a new one. */
	private static net.minecraft.client.player.LocalPlayer sessionPlayer;

	/** The camera cannot stay up: its player died, or is somewhere else while the drone or the stand is not; or the stand is gone. */
	private static boolean lost(Minecraft mc) {
		boolean elsewhere = mc.player != sessionPlayer;
		if (elsewhere && mode == Mode.DRONE) {
			stashMain = ItemStack.EMPTY;   // the world gives the new player what is theirs
			stashOff = ItemStack.EMPTY;
		}
		if (mc.player.isDeadOrDying() || elsewhere && (mode == Mode.DRONE || tripodPos != null)) {
			return true;
		}
		sessionPlayer = mc.player;
		if (tripodPos == null) {
			return false;
		}
		var stand = mc.level.getBlockState(tripodPos);
		return !stand.is(PhotoMode.TRIPOD) || !stand.getValue(com.itsthejimjam.realcamera.block.TripodBlock.MOUNTED);
	}

	/** The right button was pressed since the last tick, even if it is up again already (a click shorter than a tick). */
	private static boolean useClicked;

	/** Called at the start of every client tick. Controls whether the character reads
	 *  the keyboard. In DRONE mode the character is always frozen (a plain ClientInput
	 *  reads nothing). In CAMERA mode the character walks — except while a photo is
	 *  being taken, or the settings panel / focus reticle is up, when it must hold still. */
	public static void onStartClientTick(Minecraft mc) {
		if (!active || mc.player == null || mc.level == null) {
			return;
		}
		if (lost(mc) || bodyMovedFar && mode == Mode.DRONE) {
			exit();
			return;
		}
		if (reloadPending > 0) {
			reloadPending--;
			reloadLoadout();
		}
		// The world put the drone back in the hand (its card changed): out of sight again, and keep the newer one.
		// Not while its card slot is open or on its way: there the drone shows in the hand it is in.
		if (com.itsthejimjam.realcamera.client.Mc.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen) {
			droneSlotWait = 1;
		} else if (droneSlotWait > 0) {
			droneSlotWait--;
		} else if (deviceItem == PhotoMode.DRONE && camera != null && PhotoMode.isDrone(mc.player.getMainHandItem())) {
			stashMain = mc.player.getMainHandItem().copy();
			mc.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		}
		// F is the mod's focus key but also vanilla "swap item to offhand" — drain the
		// swap presses so the camera never jumps to the offhand while in photo mode.
		while (mc.options.keySwapOffhand.consumeClick()) {
			// discard
		}
		while (mc.options.keyUse.consumeClick()) {
			useClicked = true;
		}
		if (mode == Mode.DRONE || PhotoCapture.wantsBigFrame()) {
			// (While a photo is taken the camera stays in the hand: the photo is for its card, through its lens.)
			// The hands are empty only on this side: a number key, Q or the pick key would drop or mix up what the world knows is there.
			for (net.minecraft.client.KeyMapping slot : mc.options.keyHotbarSlots) {
				drain(slot);
			}
			drain(mc.options.keyDrop);
			drain(mc.options.keyPickItem);
		}
		// While shooting with a camera body, the inventory key opens the loadout menu
		// (swap lens / filter) instead of the player inventory — held or on a tripod.
		// Grab it here, before vanilla's handleKeybinds opens the player inventory.
		if (mode == Mode.CAMERA && deviceItem == PhotoMode.CAMERA_BODY) {
			boolean open = false;
			while (mc.options.keyInventory.consumeClick()) {
				open = true;
			}
			if (open && com.itsthejimjam.realcamera.client.Mc.screen() == null) {
				ClientPlayNetworking.send(
						new com.itsthejimjam.realcamera.OpenLoadoutPayload(
								tripodPos == null ? java.util.Optional.empty() : java.util.Optional.of(tripodPos)));
			}
		} else if (deviceItem == PhotoMode.DRONE) {
			// The drone: the inventory key opens its card slot. The drone goes back in the hand on this side for as long as
			// the slot is open (the world never saw it leave), so the menu shows what the world has.
			boolean open = false;
			while (mc.options.keyInventory.consumeClick()) {
				open = true;
			}
			if (open && com.itsthejimjam.realcamera.client.Mc.screen() == null) {
				if (PhotoMode.isDrone(stashMain)) {
					mc.player.setItemInHand(InteractionHand.MAIN_HAND, stashMain);
				}
				droneSlotWait = 40;   // until the world has opened the menu
				ClientPlayNetworking.send(
						new com.itsthejimjam.realcamera.OpenLoadoutPayload(java.util.Optional.empty()));
			}
		} else {
			// Other devices: don't let the inventory key do anything odd mid-session.
			while (mc.options.keyInventory.consumeClick()) {
				// discard
			}
		}
		// Held camera body pulled out of the hand mid-session — bail rather than get stuck.
		if (mode == Mode.CAMERA && deviceItem == PhotoMode.CAMERA_BODY && tripodPos == null
				&& !PhotoMode.isCameraBody(mc.player.getMainHandItem())) {
			exit();
			return;
		}
		if (mode == Mode.CAMERA && deviceItem == PhotoMode.CAMERA_BODY && tripodPos == null && !PhotoCapture.wantsBigFrame()) {
			followBody(mc.player.getMainHandItem());
		}
		boolean holdStill = mode == Mode.DRONE
				|| FilterSession.isFocusPicking()
				|| com.itsthejimjam.realcamera.client.Mc.screen() != null
				|| PhotoCapture.wantsBigFrame()
				|| (tripodMounted && mode == Mode.CAMERA);
		if (holdStill) {
			mc.player.input = new net.minecraft.client.player.ClientInput();
		} else if (!(mc.player.input instanceof KeyboardInput)) {
			mc.player.input = new KeyboardInput(mc.options);
		}
	}

	private static void drain(net.minecraft.client.KeyMapping key) {
		while (key.consumeClick()) {
			// discard
		}
	}

	/** Called at the end of every client tick. Moves the free camera (drone mode only)
	 *  and edge-detects the right-click to leave photo mode. */
	public static void onEndClientTick(Minecraft mc) {
		boolean clicked = useClicked;
		useClicked = false;
		if (!mc.options.keyUse.isDown()) {
			usePressSpent = false;
		}
		if (!active) {
			wasUseKeyDown = false;
			return;
		}
		if (mc.player == null || mc.level == null) {
			exit();
			return;
		}
		// Right-click leaves photo mode: once per press, whether the button is still down or was let go within the tick.
		boolean useDown = mc.options.keyUse.isDown();
		if ((useDown || clicked) && !wasUseKeyDown && com.itsthejimjam.realcamera.client.Mc.screen() == null) {
			wasUseKeyDown = useDown;
			usePressSpent = useDown;
			if (PhotoCapture.isLongExposureCapture() && !PhotoCapture.grabbed()) {
				PhotoCapture.cancel("Photo cancelled");   // the camera stays up; the next press puts it down
				return;
			}
			if (PhotoCapture.wantsBigFrame()) {
				leaveAfterShot = true;   // a moment: the photo is not dropped for it
				return;
			}
			exit();
			return;
		}
		wasUseKeyDown = useDown;
		if (leaveAfterShot && !PhotoCapture.wantsBigFrame()) {
			leaveAfterShot = false;
			exit();
			return;
		}

		if (mode != Mode.DRONE) {
			return;
		}
		if (camera == null) {
			exit();
			return;
		}
		// The camera is locked while a photo is being taken — a multi-second 8K capture
		// must not drift if a movement key is held or bumped.
		if (!PhotoCapture.wantsBigFrame()) {
			camera.driveTick(HORIZONTAL_SPEED, VERTICAL_SPEED);
		}
	}

	/** Server is gone (disconnect / world close) — drop state without touching it. */
	public static void forceReset() {
		active = false;
		FilterSession.exit();
		tripodMounted = false;
		tripodAnchor = null;
		tripodPos = null;
		shakeAmt = shakeYaw = shakePitch = 0.0f;
		camera = null;
		if (savedCameraType != null) {
			Minecraft.getInstance().options.setCameraType(savedCameraType);
		}
		savedCameraType = null;
		activeLens = null;
		lensLabel = "";
		filterLabel = "";
		FilterSession.onLensChanged(null);
		stashMain = ItemStack.EMPTY;
		stashOff = ItemStack.EMPTY;
		CustomRecipes.save();
	}

	/** A line over the hotbar. */
	/** The line shown when the camera goes up ("walk to compose ...") is the game's own message: gone with the menus. */
	static void clearHint() {
		if (Minecraft.getInstance().player != null) {
			overlay(Minecraft.getInstance().player, Component.literal(""));
		}
	}

	private static void overlay(net.minecraft.client.player.LocalPlayer player, Component text) {
		//? if >=26.1 {
		player.sendOverlayMessage(text);
		//?} else
		/*player.displayClientMessage(text, true);*/
	}
}
