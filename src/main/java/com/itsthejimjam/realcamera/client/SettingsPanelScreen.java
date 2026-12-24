package com.itsthejimjam.realcamera.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

/**
 * Photo mode's menu: a strip along the bottom (tab bar, a row of cells, the shutter button in
 * the middle), and for Time / Weather, the Editor (and a Custom recipe) a side window at the right.
 * Everything is in {@link Ui} units and its font, not Minecraft's GUI scale or font.
 */
public final class SettingsPanelScreen extends Screen {

	/** One cell of the strip, backed by a list of options. */
	private interface Cell {
		String label();

		String value();

		String[] options();

		int index();

		void select(int i);

		void step(int dir);

		void reset();

		/** Left out of the menu (a row this game can't use is not shown). */
		default boolean hidden() {
			return false;
		}

		/** A button: click runs it, no list, no wheel. */
		default boolean button() {
			return false;
		}

		default void press() {
		}

		/** Shown but not usable right now (grey value). */
		default boolean locked() {
			return false;
		}
	}

	private record Tab(String name, Cell[] cells) {
	}

	private static final float TABBAR_H = 16.0f;
	private static final float ROW_H = 46.0f;
	private static final float PANEL_H = TABBAR_H + ROW_H;
	private static float panelH() {
		return PANEL_H;
	}
	private static final float POPUP_ITEM_H = 14.0f;
	private static final int POPUP_MAX_ROWS = 10;
	private static final float POPUP_MIN_W = 84.0f;
	private static final int PER_PAGE = 8;
	private static final float PAGE_BLOCK_W = 28.0f;
	private static final float SHUTTER_GAP = 30.0f;

	private static final int BG = 0xD8000000;
	private static final int POPUP_BG = 0xF2000000;
	private static final int BORDER = 0x33FFFFFF;
	private static final int DIVIDER = 0x22FFFFFF;
	private static final int LABEL_COLOR = 0xFF9A9A9A;
	private static final int VALUE_COLOR = 0xFFFFFFFF;
	private static final int ACCENT = 0xFFFFE24D;
	private static final int TAB_DIM = 0xFF808080;
	private static final int HOVER_FILL = 0x26FFFFFF;
	private static final int SELECT_FILL = 0x1AFFE24D;
	private static final int HINT_COLOR = 0xFF808080;
	private static final int SUMMARY_COLOR = 0xFF6E6E6E;

	private static final String[] BAR_BUTTONS = {"RESET ALL", "RESET PAGE", "KEYS", "HIDE PHOTOMODE"};

	/** Remembered across opens. */
	private static int activeTab = 0;
	private static int page = 0;
	private static final SideWindow TIME_WIN = new SideWindow("time", 270.0f, 112.0f);
	private static final SideWindow EDITOR_WIN = new SideWindow("editor", 310.0f, 140.0f);
	private static final SideWindow CUSTOM_WIN = new SideWindow("custom", 310.0f, 140.0f);
	private static final String[] VIGNETTE_OPTIONS = vignetteOptions();

	private static String[] vignetteOptions() {
		String[] o = new String[41];
		for (int i = 0; i < o.length; i++) {
			int v = i * 5 - 100;
			o[i] = v == 0 ? "0" : String.format(Locale.ROOT, "%+d", v);
		}
		return o;
	}

	private static final String[] TWEAK_OPTIONS = {"-5", "-4", "-3", "-2", "-1", "+0", "+1", "+2", "+3", "+4", "+5"};

	private static Cell tweakCell(String label, int which) {
		return stepCell(label, TWEAK_OPTIONS, () -> Editor.tweak(which) + 5, i -> Editor.setTweak(which, i - 5), 5);
	}

	/** A cell over a list of steps: index in, index out, clamped at both ends. */
	private static Cell stepCell(String label, String[] options, IntSupplier index, IntConsumer select, int def) {
		return listCell(label, options, index, select,
				d -> select.accept(Mc.clamp(index.getAsInt() + d, 0, options.length - 1)), () -> select.accept(def));
	}

	private final Tab[] tabs = buildTabs();
	private final float[] tabX = new float[tabs.length * 2];
	private final float[] barBtnX = new float[BAR_BUTTONS.length * 2];
	private Cell hoveredCell;
	private int kbSel = -1;              // keyboard-selected cell of the page, -1 = none
	private Cell openCell;
	private int openHover;
	private int openScroll;
	private final float[] popupBounds = new float[4];
	private float lastMx = -1.0f;
	private float lastMy = -1.0f;
	private boolean shift;
	private boolean shiftKey;          // Shift as seen by this screen's own key events
	private boolean ctrl;

	private boolean pointerPlaced;

	@Override
	protected void init() {
		super.init();
		if (!pointerPlaced) {
			// spec 4 (PhotoControls.cpp 4194-4199): on open, the pointer goes to 50 % across, 55 % down
			pointerPlaced = true;
			Minecraft mc = Minecraft.getInstance();
			double x = mc.getWindow().getScreenWidth() * 0.5;
			double y = mc.getWindow().getScreenHeight() * 0.55;
			//? if >=26.3 {
			/*com.mojang.blaze3d.platform.InputConstants.releaseMouse(mc.getWindow(), x, y);
			*///?} else if >=1.21.9 {
			com.mojang.blaze3d.platform.InputConstants.grabOrReleaseMouse(mc.getWindow(), 212993, x, y);
			//?} else
			/*com.mojang.blaze3d.platform.InputConstants.grabOrReleaseMouse(Input.window(), 212993, x, y);*/
			((com.itsthejimjam.realcamera.client.mixin.MouseHandlerAccessor) mc.mouseHandler).realcamera$setXpos(x);
			((com.itsthejimjam.realcamera.client.mixin.MouseHandlerAccessor) mc.mouseHandler).realcamera$setYpos(y);
		}
	}

	public SettingsPanelScreen() {
		super(Component.literal("Photo Mode"));
		activeTab = Math.min(activeTab, tabs.length - 1);
	}

	// ------------------------------------------------------------------ tabs and cells

	private static Tab[] buildTabs() {
		Tab[] all = {
				new Tab("Camera", new Cell[] {
						listCell("Shooting Mode", FilterSession.SHOOT_MODE_OPTIONS,
								FilterSession::shootModeIndex, FilterSession::setShootModeIndex,
								FilterSession::stepShootMode, FilterSession::resetShootMode),
						hiddenUnless(PhotoModeSession::movementToggleAvailable, listCell("Movement",
								PhotoModeSession.MOVEMENT_OPTIONS, PhotoModeSession::movementIndex,
								PhotoModeSession::setMovementIndex, PhotoModeSession::stepMovement,
								PhotoModeSession::resetMovement)),
						focalCell(),
						lockedWhen(FilterSession::autoAperture, listCell("Aperture", FilterSession.APERTURE_OPTIONS,
								FilterSession::apertureIndex, FilterSession::setApertureIndex,
								FilterSession::stepAperture, FilterSession::resetAperture)),
						lockedWhen(FilterSession::autoShutter, listCell("Shutter Speed", FilterSession.SHUTTER_OPTIONS,
								FilterSession::shutterCellIndex, FilterSession::setShutterIndex,
								FilterSession::stepShutter, FilterSession::resetShutter)),
						listCell("ISO", FilterSession.ISO_MODE_OPTIONS,
								FilterSession::isoModeIndex, FilterSession::setIsoModeIndex,
								FilterSession::stepIsoMode, FilterSession::resetIso),
						listCell("Exposure Comp.", FilterSession.EXPOSURE_OPTIONS,
								FilterSession::exposureIndex, FilterSession::setExposureIndex,
								FilterSession::stepExposure, FilterSession::resetExposure),
						listCell("White Balance", FilterSession.WB_OPTIONS,
								FilterSession::whiteBalanceIndex, FilterSession::setWhiteBalanceIndex,
								FilterSession::stepWhiteBalance, FilterSession::resetWhiteBalance),
						listCell("Realistic Exposure", FilterSession.TOGGLE,
								FilterSession::realisticIndex, FilterSession::setRealisticIndex,
								FilterSession::stepRealistic, FilterSession::resetRealistic),
						// the three filters: what is screwed onto the lens decides (grey), else set here
						lockedWhen(FilterSession::filtersLocked, listCell("ND Filter", FilterSession.FILTER_ND_OPTIONS,
								FilterSession::filterNdIndex, FilterSession::setFilterNdIndex,
								FilterSession::stepFilterNd, FilterSession::resetFilterNd)),
						lockedWhen(FilterSession::filtersLocked, listCell("Polarizer", steps(0, 100, 10, "%"),
								FilterSession::polarizerIndex, FilterSession::setPolarizerIndex,
								FilterSession::stepPolarizer, FilterSession::resetPolarizer)),
						lockedWhen(FilterSession::filtersLocked, listCell("Mist", steps(0, 100, 10, "%"),
								FilterSession::mistIndex, FilterSession::setMistIndex,
								FilterSession::stepMist, FilterSession::resetMist)),
						listCell("Focus", FilterSession.FOCUS_OPTIONS,
								FilterSession::focusModeIndex, FilterSession::setFocusModeIndex,
								FilterSession::stepFocusMode, FilterSession::resetFocusMode),
						cell("Focus Follows", FilterSession::focusFollowsLabel,
								FilterSession.focusFollowsOptions(), FilterSession::focusFollowsIndex,
								FilterSession::setFocusFollowsIndex,
								d -> FilterSession.setFocusFollowsIndex(FilterSession.focusFollowsIndex() + d),
								() -> FilterSession.setFocusFollowsIndex(0)),
						// tilt-shift lens (Lens): tilt moves the sharp plane, so it goes with the blur; shift doesn't
						lockedUnless(FilterSession::depthOfField, stepCell("Tilt", Lens.TILT_OPTIONS, Lens::tiltIndex,
								Lens::setTiltIndex, 24)),
						lockedUnless(() -> FilterSession.depthOfField() && Lens.tilted(), stepCell("Tilt Direction",
								Lens.DIR_OPTIONS, Lens::dirIndex, Lens::setDirIndex, 0)),
						stepCell("Shift X", Lens.SHIFT_OPTIONS, Lens::shiftXIndex, Lens::setShiftXIndex, 24),
						stepCell("Shift Y", Lens.SHIFT_OPTIONS, Lens::shiftYIndex, Lens::setShiftYIndex, 24),
						listCell("Depth of Field", FilterSession.TOGGLE,
								FilterSession::dofIndex, FilterSession::setDofIndex,
								FilterSession::stepDof, FilterSession::resetDof),
						hiddenUnless(() -> PhotoModeSession.studioTools() && Freeze.canFreeze(), listCell("Freeze When Opened", FilterSession.TOGGLE,
								FilterSession::freezeOpenIndex, FilterSession::setFreezeOpenIndex,
								FilterSession::stepFreezeOpen, FilterSession::resetFreezeOpen)),
				}),
				new Tab("Recipes", new Cell[] {
						listCell("Recipe", FilmParams.RECIPE_NAMES,
								FilterSession::getRecipeIndex, FilterSession::setRecipeIndex,
								FilterSession::stepRecipe, FilterSession::resetRecipe),
						listCell("Strength", FilterSession.STRENGTH_OPTIONS,
								FilterSession::strengthIndex, FilterSession::setStrengthIndex,
								FilterSession::stepRecipeStrength, FilterSession::resetRecipeStrength),
						tweakCell("Highlights", 0), tweakCell("Shadows", 1), tweakCell("Saturation", 2),
						tweakCell("Warmth", 3), tweakCell("Clarity", 4),
						stepCell("Grain", steps(0, 100, 5, "%"), () -> Editor.full(Editor.GRAIN) / 5,
								i -> Editor.setFull(Editor.GRAIN, i * 5), 0),
						stepCell("Grain Size", Editor.GRAIN_SIZES, () -> Editor.full(Editor.GRAIN_SIZE),
								i -> Editor.setFull(Editor.GRAIN_SIZE, i), 0),
						stepCell("Grain Roughness", steps(0, 100, 5, "%"), () -> Editor.full(Editor.GRAIN_ROUGH) / 5,
								i -> Editor.setFull(Editor.GRAIN_ROUGH, i * 5), 10),
						stepCell("Vignette", VIGNETTE_OPTIONS, () -> (Editor.vignette() + 100) / 5,
								i -> Editor.setVignette(i * 5 - 100), 20),
						stepCell("Bloom", FilterSession.TOGGLE, () -> Editor.bloom() ? 1 : 0, i -> Editor.setBloom(i != 0), 0),
						stepCell("Bloom Strength", steps(0, 100, 5, "%"), () -> Editor.effect(0) / 5,
								i -> Editor.setEffect(0, i * 5), 6),
						stepCell("Bloom Size", steps(0, 100, 5, "%"), () -> Editor.effect(1) / 5,
								i -> Editor.setEffect(1, i * 5), 10),
						stepCell("Bloom Threshold", steps(0, 100, 5, "%"), () -> Editor.effect(2) / 5,
								i -> Editor.setEffect(2, i * 5), 12),
						stepCell("Chromatic Aberration", FilterSession.TOGGLE, () -> Editor.ca() ? 1 : 0,
								i -> Editor.setCa(i != 0), 0),
						stepCell("CA Strength", steps(0, 100, 5, "%"), () -> Editor.effect(3) / 5,
								i -> Editor.setEffect(3, i * 5), 6),
						action("Save / Export Recipe", () -> "Save", Editor::exportDialog, () -> false),
						action("Import Recipe", () -> "Open", Editor::importDialog, () -> false),
				}),
				new Tab("Shot", new Cell[] {
						sizeCell(),
						listCell("Aspect", Framing.ASPECT_OPTIONS,
								Framing::getAspectIndex, Framing::setAspectIndex,
								Framing::stepAspect, Framing::resetAspect),
						hiddenUnless(Mc::has16Bit, listCell("File Type", Photo16.OPTIONS, Photo16::index, Photo16::set,
								d -> Photo16.set(Math.floorMod(Photo16.index() + d, 2)), () -> Photo16.set(1))),
						hiddenUnless(PhotoCapture::experimental, listCell("Bracketing", Bracket.FRAMES, Bracket::framesIndex,
								Bracket::setFramesIndex, Bracket::stepFrames, Bracket::resetFrames)),
						hiddenUnless(Bracket::on, listCell("Bracket Step", Bracket.EV_STEPS, Bracket::stepIndex,
								Bracket::setStepIndex, Bracket::stepStep, Bracket::resetStep)),
						hiddenUnless(Bracket::on, listCell("Bracket Files", JbsConfig.HDR_MERGE_OPTIONS,
								JbsConfig::hdrMergeIndex, JbsConfig::setHdrMergeIndex,
								JbsConfig::stepHdrMerge, JbsConfig::resetHdrMerge)),
						hiddenUnless(PhotoCapture::experimental, listCell("RAW File", JbsConfig.TOGGLE, JbsConfig::rawFileIndex,
								JbsConfig::setRawFileIndex, JbsConfig::stepRawFile, JbsConfig::resetRawFile)),
						action("Double Exposure", PhotoCapture::doubleLabel, PhotoCapture::toggleDouble,
								PhotoCapture::doubleOff, () -> false),
						lockedUnless(PhotoCapture::doubleOn, listCell("Exposure Blend", PhotoCapture.BLEND_OPTIONS,
								() -> PhotoCapture.doubleBlend, i -> PhotoCapture.doubleBlend = i,
								d -> PhotoCapture.doubleBlend = Math.floorMod(PhotoCapture.doubleBlend + d, 4),
								() -> PhotoCapture.doubleBlend = 0)),
						lockedUnless(PhotoCapture::doubleOn, listCell("Second Shot", steps(10, 100, 10, "%"),
								() -> PhotoCapture.doubleBalance, i -> PhotoCapture.doubleBalance = i,
								d -> PhotoCapture.doubleBalance = Mc.clamp(PhotoCapture.doubleBalance + d, 0, 9),
								() -> PhotoCapture.doubleBalance = 4)),
						hiddenUnless(() -> !PhotoModeSession.studioTools(), action("View Photos", PhotoModeSession::cardCount,
								SettingsPanelScreen::viewPhotos, () -> false)),
						action("Save To", SettingsPanelScreen::saveToLabel, SettingsPanelScreen::pickSaveDir,
								() -> PhotoCapture.setSaveDir(null), () -> false),
				}),
				new Tab("Time / Weather", new Cell[0]),
				new Tab("Editor", new Cell[0]),
				new Tab("Display", new Cell[] {
						listCell("Grid", FilterSession.GRID_TYPES,
								FilterSession::gridIndex, FilterSession::setGridIndex,
								FilterSession::stepGrid, FilterSession::resetGrid),
						listCell("Histogram", FilterSession.HISTOGRAM_MODES,
								FilterSession::histogramIndex, FilterSession::setHistogramIndex,
								FilterSession::stepHistogram, FilterSession::resetHistogram),
						listCell("Meter", FilterSession.TOGGLE,
								FilterSession::meterIndex, FilterSession::setMeterIndex,
								FilterSession::stepMeter, FilterSession::resetMeter),
						stepCell("FPS Counter", FilterSession.TOGGLE, () -> FilterSession.fpsCounter ? 1 : 0,
								i -> FilterSession.fpsCounter = i != 0, 1),
						listCell("Metering", FilterSession.METERING_OPTIONS,
								FilterSession::meteringIndex, FilterSession::setMeteringIndex,
								FilterSession::stepMetering, FilterSession::resetMetering),
						listCell("Clip Warning", FilterSession.TOGGLE,
								FilterSession::clipWarningIndex, FilterSession::setClipWarningIndex,
								FilterSession::stepClipWarning, FilterSession::resetClipWarning),
						listCell("Focus Peaking", FilterSession.TOGGLE,
								FilterSession::peakingIndex, FilterSession::setPeakingIndex,
								FilterSession::stepPeaking, FilterSession::resetPeaking),
						listCell("Overlay", FilterSession.HUD_ANCHORS,
								FilterSession::hudAnchorIndex, FilterSession::setHudAnchorIndex,
								FilterSession::stepHudAnchor, FilterSession::resetHudAnchor),
						listCell("Opacity", FilterSession.HUD_OPACITY,
								FilterSession::hudOpacityIndex, FilterSession::setHudOpacityIndex,
								FilterSession::stepHudOpacity, FilterSession::resetHudOpacity),
						listCell("UI Size", Ui.UI_SIZE_OPTIONS, Ui::uiSizeIndex, Ui::setUiSizeIndex,
								d -> Ui.setUiSizeIndex(Ui.uiSizeIndex() + d), () -> Ui.setUiSizeIndex(1)),
				}),
				new Tab("Advanced Settings", new Cell[] {   // spec 3.8, the cells this game can use
						listCell("Game HUD", new String[] {"Shown", "Hidden"},
								() -> FilterSession.gameHudShown() ? 0 : 1, i -> FilterSession.setGameHudShown(i == 0),
								d -> FilterSession.setGameHudShown(d < 0), () -> FilterSession.setGameHudShown(false)),
						stepCell("Blur Quality", FilterSession.BLUR_QUALITY, () -> FilterSession.blurQuality,
								i -> FilterSession.blurQuality = i, 1),
						listCell("Settle Frames", steps(0, 8, 1, " fr"),
								() -> PhotoCapture.settleFrames, i -> PhotoCapture.settleFrames = i,
								d -> PhotoCapture.settleFrames = Mc.clamp(PhotoCapture.settleFrames + d, 0, 8),
								() -> PhotoCapture.settleFrames = 2),
						listCell("Live Blur", FilterSession.TOGGLE,
								() -> FilterSession.liveBlur() ? 1 : 0, i -> FilterSession.setLiveBlur(i != 0),
								d -> FilterSession.setLiveBlur(d > 0), () -> FilterSession.setLiveBlur(true)),
						stepCell("Show Depth", FilterSession.SHOW_DEPTH, () -> FilterSession.showDepth,
								i -> FilterSession.showDepth = i, 0),
						tuning(knobCell("Blur", JbsConfig.BLUR_INTENSITY)),
						tuning(knobCell("Blur Radius", JbsConfig.BLUR_RADIUS)),
						tuning(knobCell("BG Blur", JbsConfig.BACKGROUND_BLUR)),
						tuning(knobCell("Focus Soft", JbsConfig.FOCUS_SOFTNESS)),
						tuning(knobCell("Blur Onset", JbsConfig.BLUR_ONSET)),
						tuning(knobCell("HL Bloom", JbsConfig.HIGHLIGHT_BLOOM)),
						tuning(knobCell("HL Thresh", JbsConfig.HIGHLIGHT_THRESHOLD)),
						tuning(knobCell("ISO Grain", JbsConfig.GRAIN_AMOUNT)),
						tuning(knobCell("ISO Grain Size", JbsConfig.GRAIN_SIZE)),
						tuning(listCell("Grain From", JbsConfig.GRAIN_ISO_OPTIONS,
								JbsConfig::grainOnsetIsoIndex, JbsConfig::setGrainOnsetIsoIndex,
								JbsConfig::stepGrainOnsetIso, JbsConfig::resetGrainOnsetIso)),
						tuning(knobCell("Star Trails", JbsConfig.STAR_TRAILS)),
				}),
		};
		return java.util.Arrays.stream(all).filter(t -> PhotoModeSession.studioTools()
				|| !t.name().equals("Editor") && !t.name().equals("Time / Weather")).toArray(Tab[]::new);
	}

	private static String[] steps(int from, int to, int step, String unit) {
		String[] o = new String[(to - from) / step + 1];
		for (int i = 0; i < o.length; i++) {
			o[i] = (from + i * step) + unit;
		}
		return o;
	}

	private static boolean shiftHeld;

	static boolean shiftHeld() {
		return shiftHeld;
	}

	/** Spec 3.5: the folder path, shortened to "..." + the last 12 characters when longer than 15. */
	private static String saveToLabel() {
		String p = PhotoCapture.saveDir().getAbsolutePath();
		return p.length() > 15 ? "..." + p.substring(p.length() - 12) : p;
	}

	/** The photos on the card in the camera: look, delete, format. */
	public static void viewPhotos() {
		Minecraft mc = Minecraft.getInstance();
		com.itsthejimjam.realcamera.client.McWorld.setScreen(new com.itsthejimjam.realcamera.client.menu.CardViewScreen(com.itsthejimjam.realcamera.client.Mc.screen()));
	}

	public static void testPickSaveDir() {
		pickSaveDir();
	}

	private static void pickSaveDir() {
		com.itsthejimjam.realcamera.client.menu.SystemFolder.pick(PhotoCapture.saveDir(), PhotoCapture::setSaveDir);
	}

	private static Cell action(String label, Supplier<String> value, Runnable run, BooleanSupplier locked) {
		return action(label, value, run, () -> { }, locked);
	}

	private static Cell action(String label, Supplier<String> value, Runnable run, Runnable reset,
			BooleanSupplier locked) {
		return new Cell() {
			@Override public String label() { return label; }
			@Override public String value() { return value.get(); }
			@Override public String[] options() { return new String[] {""}; }
			@Override public int index() { return 0; }
			@Override public void select(int i) { }
			@Override public void step(int dir) { }
			@Override public void reset() { reset.run(); }
			@Override public boolean button() { return true; }
			@Override public void press() { run.run(); }
			@Override public boolean locked() { return locked.getAsBoolean(); }
		};
	}

	private static Cell wrap(Cell c, BooleanSupplier hidden, BooleanSupplier locked) {
		return new Cell() {
			@Override public String label() { return c.label(); }
			@Override public String value() { return c.value(); }
			@Override public String[] options() { return c.options(); }
			@Override public int index() { return c.index(); }
			@Override public void select(int i) { c.select(i); }
			@Override public void step(int dir) { c.step(dir); }
			@Override public void reset() { c.reset(); }
			@Override public boolean button() { return c.button(); }
			@Override public void press() { c.press(); }
			@Override public boolean hidden() { return hidden.getAsBoolean() || c.hidden(); }
			@Override public boolean locked() { return locked.getAsBoolean() || c.locked(); }
		};
	}

	/** Grey while another setting makes it useless. Not hidden: the row would move and the next click hit another cell. */
	private static Cell lockedUnless(BooleanSupplier useful, Cell c) {
		return wrap(c, () -> false, () -> !useful.getAsBoolean());
	}

	private static Cell hiddenUnless(BooleanSupplier shown, Cell c) {
		return wrap(c, () -> !shown.getAsBoolean(), () -> false);
	}

	private static Cell lockedWhen(BooleanSupplier locked, Cell c) {
		return wrap(c, () -> false, locked);
	}

	private static Cell listCell(String label, String[] options, IntSupplier index,
			IntConsumer select, IntConsumer step, Runnable reset) {
		return cell(label, () -> options[Mc.clamp(index.getAsInt(), 0, options.length - 1)],
				options, index, select, step, reset);
	}

	/** The mod's own tuning: on the creative camera only, as it always was. */
	private static Cell tuning(Cell c) {
		return hiddenUnless(PhotoModeSession::studioTools, c);
	}

	/** Which files a shot writes is a lasting choice: Reset Page leaves it alone. */
	private static boolean keptOnPageReset(Cell c) {
		return c.label().equals("RAW File") || c.label().equals("Bracket Files");
	}

	private static Cell knobCell(String label, JbsConfig.Knob k) {
		return listCell(label, k.options, k::index, k::select, k::step, k::reset);
	}

	private static Cell paramCell(String label, CustomRecipes.Param p) {
		return listCell(label, p.options(),
				() -> CustomRecipes.paramIndex(p),
				i -> CustomRecipes.setParamIndex(p, i),
				dir -> CustomRecipes.stepParam(p, dir),
				() -> CustomRecipes.resetParam(p));
	}

	/** Focal Length: the stops of the lens that is on (they change with it). */
	private static Cell focalCell() {
		return new Cell() {
			@Override public String label() { return "Focal Length"; }
			@Override public String value() { return FilterSession.focalLengthMm() + "mm"; }
			@Override public String[] options() { return FilterSession.focalOptions(); }
			@Override public int index() { return FilterSession.focalIndex(); }
			@Override public void select(int i) { FilterSession.setFocalIndex(i); }
			@Override public void step(int dir) { FilterSession.stepFocal(dir); }
			@Override public void reset() { FilterSession.resetFocal(); }
		};
	}

	/** Photo Size: the real resolutions only, up to the biggest the photo can be (James 2026-12-16). */
	private static Cell sizeCell() {
		return new Cell() {
			@Override public String label() { return "Photo Size"; }
			@Override public String value() { return Framing.sizeLabel(); }
			@Override public String[] options() { return Framing.sizeOptions(); }
			@Override public int index() { return Mc.clamp(Framing.getSizeIndex(), 0, options().length - 1); }
			@Override public void select(int i) { Framing.setSizeIndex(i); }
			@Override public void step(int dir) { Framing.stepSize(dir); }
			@Override public void reset() { Framing.resetSize(); }
		};
	}

	private static Cell cell(String label, Supplier<String> value, String[] options,
			IntSupplier index, IntConsumer select, IntConsumer step, Runnable reset) {
		return new Cell() {
			@Override public String label() { return label; }
			@Override public String value() { return value.get(); }
			@Override public String[] options() { return options; }
			@Override public int index() { return Mc.clamp(index.getAsInt(), 0, options.length - 1); }
			@Override public void select(int i) { select.accept(i); }
			@Override public void step(int dir) { step.accept(dir); }
			@Override public void reset() { reset.run(); }
		};
	}

	/** The old mod's Custom recipe controls: rows of the EDITOR side window while a Custom slot is chosen. */
	private final Cell[] editorCells = {
			listCell("Copy From", CustomRecipes.copyOptions(),
					() -> 0, CustomRecipes::applyCopyFrom, dir -> { }, CustomRecipes::resetActiveSlot),
			listCell("Film Base", FilmParams.FilmBase.LABELS,
					CustomRecipes::baseIndex, CustomRecipes::setBaseIndex,
					CustomRecipes::stepBase, CustomRecipes::resetBase),
			listCell("Dynamic Range", FilmParams.DR.LABELS,
					CustomRecipes::drIndex, CustomRecipes::setDrIndex,
					CustomRecipes::stepDr, CustomRecipes::resetDr),
			paramCell("Highlight", CustomRecipes.Param.HIGHLIGHT),
			paramCell("Shadow", CustomRecipes.Param.SHADOW),
			paramCell("Color", CustomRecipes.Param.COLOR),
			paramCell("Clarity", CustomRecipes.Param.CLARITY),
			listCell("Color Chrome", FilmParams.Tri.LABELS,
					CustomRecipes::chromeIndex, CustomRecipes::setChromeIndex,
					CustomRecipes::stepChrome, CustomRecipes::resetChrome),
			listCell("FX Blue", FilmParams.Tri.LABELS,
					CustomRecipes::fxBlueIndex, CustomRecipes::setFxBlueIndex,
					CustomRecipes::stepFxBlue, CustomRecipes::resetFxBlue),
			listCell("Split Tone", FilmParams.SplitTone.LABELS,
					CustomRecipes::splitIndex, CustomRecipes::setSplitIndex,
					CustomRecipes::stepSplit, CustomRecipes::resetSplit),
			listCell("Split Amount", FilmParams.Tri.LABELS,
					CustomRecipes::splitAmtIndex, CustomRecipes::setSplitAmtIndex,
					CustomRecipes::stepSplitAmt, CustomRecipes::resetSplitAmt),
			paramCell("WB Shift R", CustomRecipes.Param.WB_R),
			paramCell("WB Shift B", CustomRecipes.Param.WB_B),
			listCell("Grain", CustomRecipes.GRAIN_OPTIONS,
					CustomRecipes::grainIndex, CustomRecipes::setGrainIndex,
					CustomRecipes::stepGrain, CustomRecipes::resetGrain),
			paramCell("B&W Tone", CustomRecipes.Param.MONO_TONE),
			paramCell("Fade", CustomRecipes.Param.FADE),
	};

	private List<SideWindow.Row> editorRows() {
		List<SideWindow.Row> rows = new ArrayList<>();
		for (Cell c : editorCells) {
			rows.add(SideWindow.choice(c.label().toUpperCase(Locale.ROOT), c.value(), c::step)
					.options(c.options(), c.index(), c::select).reset(c::reset));
		}
		rows.add(SideWindow.button("RESET RECIPE", "Reset", () -> {
			CustomRecipes.resetActiveSlot();
			Toast.show(CustomRecipes.slotName(CustomRecipes.editingSlot(FilterSession.getRecipeIndex())) + " reset");
		}));
		return rows;
	}

	// ------------------------------------------------------------------ which page, which window

	/** Test hook: a side window by its key (time, editor, custom). */
	public static SideWindow testWin(String key) {
		return switch (key) {
			case "editor" -> EDITOR_WIN;
			case "custom" -> CUSTOM_WIN;
			default -> TIME_WIN;
		};
	}

	public static void testOpenTab(String name) {
		SettingsPanelScreen sc = new SettingsPanelScreen();
		for (int i = 0; i < sc.tabs.length; i++) {
			if (sc.tabs[i].name().equals(name)) {
				activeTab = i;
			}
		}
		McWorld.setScreen(sc);
	}

	private boolean isTab(String name) {
		return activeTab < tabs.length && tabs[activeTab].name().equals(name);
	}

	private boolean recipeEditor() {
		return isTab("Recipes") && CustomRecipes.editingSlot(FilterSession.getRecipeIndex()) >= 0;
	}

	/** The focus key with the menu open: only when the pointer is over the picture, not over the strip,
	 *  or a side window. Units as Ui. */
	public static boolean pointerOverPicture(double mx, double my) {
		if (!(Mc.screen() instanceof SettingsPanelScreen p)) {
			return true;
		}
		Ui.measure();
		if (my >= Ui.h() - panelH() || mx < 0 || my < 0 || mx > Ui.w()) {
			return false;
		}
		SideWindow w = p.sideWindow();
		if (w != null && w.contains((float) mx, (float) my)) {
			return false;
		}
		return true;
	}

	/** The side window showing now, or null. */
	private SideWindow sideWindow() {
		return isTab("Time / Weather") ? TIME_WIN
				: isTab("Editor") ? EDITOR_WIN : (recipeEditor() ? CUSTOM_WIN : null);
	}

	private Cell[] shownCells() {
		return java.util.Arrays.stream(tabs[activeTab].cells()).filter(c -> !c.hidden()).toArray(Cell[]::new);
	}

	private boolean paged() {
		return shownCells().length > PER_PAGE + 1;
	}

	private int pageCount() {
		return Math.max(1, (shownCells().length + PER_PAGE - 1) / PER_PAGE);
	}

	private Cell[] pageCells() {
		Cell[] all = shownCells();
		if (!paged()) {
			return all;
		}
		int start = Math.min(page, pageCount() - 1) * PER_PAGE;
		return java.util.Arrays.copyOfRange(all, start, Math.min(all.length, start + PER_PAGE));
	}

	private float rowLeft() {
		return paged() ? PAGE_BLOCK_W : 0.0f;
	}

	private float rowRight() {
		return paged() ? Ui.w() - PAGE_BLOCK_W : Ui.w();
	}

	/** Cell i of n: the first ceil(n / 2) share the space left of the shutter, the rest the right. */
	private float[] span(int i, int n) {
		int half = (n + 1) / 2;
		float l0 = rowLeft(), l1 = Ui.w() / 2.0f - SHUTTER_GAP;
		float r0 = Ui.w() / 2.0f + SHUTTER_GAP, r1 = rowRight();
		if (i < half) {
			return new float[] {Math.round(l0 + i * (l1 - l0) / half), Math.round(l0 + (i + 1) * (l1 - l0) / half)};
		}
		int rn = Math.max(1, n - half), j = i - half;
		return new float[] {Math.round(r0 + j * (r1 - r0) / rn), Math.round(r0 + (j + 1) * (r1 - r0) / rn)};
	}

	private boolean overShutter(float mx, float my) {
		float cx = Ui.w() / 2.0f, cy = Ui.h() - ROW_H / 2.0f;
		return (mx - cx) * (mx - cx) + (my - cy) * (my - cy) <= 17.0f * 17.0f;
	}

	private Cell cellAt(float mx, float my) {
		float rowTop = Ui.h() - panelH() + TABBAR_H;
		if (my < rowTop || my > Ui.h() || mx < rowLeft() || mx >= rowRight()) {
			return null;
		}
		Cell[] cs = pageCells();
		for (int i = 0; i < cs.length; i++) {
			float[] sp = span(i, cs.length);
			if (mx >= sp[0] && mx < sp[1]) {
				return cs[i];
			}
		}
		return null;
	}

	private void setTab(int i) {
		if (activeTab != i) {
			page = 0;
			kbSel = -1;
		}
		activeTab = i;
		closePopup();
	}

	private void openPopup(Cell c) {
		openCell = c;
		openHover = Mc.clamp(c.index(), 0, c.options().length - 1);
		int rows = Math.min(c.options().length, POPUP_MAX_ROWS);
		openScroll = Mc.clamp(openHover - rows / 2, 0, Math.max(0, c.options().length - rows));
	}

	private void closePopup() {
		openCell = null;
	}

	private boolean inPopup(float x, float y) {
		return openCell != null && x >= popupBounds[0] && x < popupBounds[2] && y >= popupBounds[1] && y < popupBounds[3];
	}

	// ------------------------------------------------------------------ for other classes and the background test

	public static boolean sideWindowShowing() {
		return Mc.screen() instanceof SettingsPanelScreen s && s.sideWindow() != null;
	}

	public static boolean isOpen() {
		return Mc.screen() instanceof SettingsPanelScreen;
	}

	public static String testTabName() {
		return Mc.screen() instanceof SettingsPanelScreen sc ? sc.tabs[activeTab].name() : "";
	}

	/**
	 * Minecraft GUI coordinates of a tab title, "@shutter", a cell of the page showing, or a
	 * side-window row ("#LABEL": {centre x, centre y, value column left, right}).
	 */
	public static double[] testPoint(String name) {
		if (!(Mc.screen() instanceof SettingsPanelScreen sc)) {
			return null;
		}
		Ui.measure();
		float top = Ui.h() - panelH();
		float[] p = null;
		if (name.equals("@shutter")) {
			p = new float[] {Ui.w() / 2.0f, Ui.h() - ROW_H / 2.0f};
		} else if (name.startsWith("@bar:")) {
			for (int i = 0; i < BAR_BUTTONS.length; i++) {
				if (BAR_BUTTONS[i].equals(name.substring(5))) {
					p = new float[] {(sc.barBtnX[i * 2] + sc.barBtnX[i * 2 + 1]) / 2.0f, top + 8.0f};
				}
			}
		} else if (name.startsWith("#")) {
			SideWindow w = sc.sideWindow();
			p = w == null ? null : w.rowCentre(name.substring(1));
		} else {
			for (int i = 0; i < sc.tabs.length; i++) {
				if (sc.tabs[i].name().equalsIgnoreCase(name)) {
					p = new float[] {(sc.tabX[i * 2] + sc.tabX[i * 2 + 1]) / 2.0f, top + 8.0f};
				}
			}
			Cell[] cs = sc.pageCells();
			for (int i = 0; i < cs.length && p == null; i++) {
				if (cs[i].label().equalsIgnoreCase(name)) {
					float[] sp = sc.span(i, cs.length);
					p = new float[] {(sp[0] + sp[1]) / 2.0f, Ui.h() - 20.0f};
				}
			}
		}
		if (p == null) {
			return null;
		}
		double[] out = new double[p.length];
		for (int i = 0; i < p.length; i++) {
			out[i] = Ui.toGui(p[i]);
		}
		return out;
	}

	/** Test: the cells of the page showing, each {label, value, "locked" / "button" / its number of options}. */
	public static String[][] testCells() {
		return Mc.screen() instanceof SettingsPanelScreen sc ? java.util.Arrays.stream(sc.pageCells())
				.map(c -> new String[] {c.label(), c.value(), c.locked() ? "locked" : c.button() ? "button" : String.valueOf(c.options().length)})
				.toArray(String[][]::new) : new String[0][];
	}

	/** Test: pages of the tab showing, and the label of the cell whose list is open ("" = none). */
	public static int testPages() {
		return Mc.screen() instanceof SettingsPanelScreen sc && sc.paged() ? sc.pageCount() : 1;
	}

	public static String testPopup() {
		return Mc.screen() instanceof SettingsPanelScreen sc && sc.openCell != null ? sc.openCell.label() : "";
	}

	/** The camera went down behind this (its stand was broken, the player died ...). */
	@Override
	public void tick() {
		super.tick();
		if (!FilterSession.isActive()) {
			onClose();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		CustomRecipes.save();
		JbsConfig.saveIfDirty();
		Editor.release();
		Keys.setOpen(false);
		Freeze.menuLeftHeld = false;
		super.onClose();
	}

	@Override
	//? if >=26.4 {
	/*public void extractBackground(GuiGraphicsExtractor graphics) {
	*///?} else if >=26.1 {
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
	//?} else if >=1.20.2 {
	/*public void renderBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
	*///?} else if >=1.20 {
	/*public void renderBackground(GuiGraphicsExtractor graphics) {
	*///?} else {
	/*public void renderBackground(com.mojang.blaze3d.vertex.PoseStack pose) {
	*///?}
		// Deliberately empty: the picture is never dimmed.
	}

	// ------------------------------------------------------------------ drawing

	@Override
	//? if >=26.4 {
	/*public void extractRenderState(GuiGraphicsExtractor gr) {
		var pointer = Minecraft.getInstance();
		int mouseX = (int) pointer.mouseHandler.getScaledXPos(pointer.getWindow()), mouseY = (int) pointer.mouseHandler.getScaledYPos(pointer.getWindow());
	*///?} else if >=26.1 {
	public void extractRenderState(GuiGraphicsExtractor gr, int mouseX, int mouseY, float a) {
	//?} else if >=1.20 {
	/*public void render(GuiGraphicsExtractor gr, int mouseX, int mouseY, float a) {
	*///?} else {
	/*public void render(com.mojang.blaze3d.vertex.PoseStack pose, int mouseX, int mouseY, float a) {
		GuiGraphicsExtractor gr = new GuiGraphicsExtractor(pose);
	*///?}
		if (PhotoCapture.wantsBigFrame() || PhotoControls.cleanView()) {
			return;   // never in a photo; hidden in Clean View
		}
		Ui.begin(gr);
		try {
			draw(gr, Ui.fromGui(mouseX), Ui.fromGui(mouseY));
		} finally {
			Ui.end(gr);
		}
	}

	private void draw(GuiGraphicsExtractor gr, float mx, float my) {
		if (mx != lastMx || my != lastMy) {
			kbSel = -1;   // the keyboard selection goes as soon as the mouse moves
		}
		lastMx = mx;
		lastMy = my;
		float w = Ui.w();
		float h = Ui.h();
		float top = h - panelH();
		float rowTop = top + TABBAR_H;
		float px = Ui.px();
		SideWindow win = sideWindow();

		if (isTab("Editor")) {
			Editor.drawMasks(gr);
		}

		Ui.fill(gr, 0, top, w, h, BG);
		Ui.fill(gr, 0, top, w, top + px, BORDER);
		Ui.fill(gr, 0, rowTop, w, rowTop + px, DIVIDER);

		// tab bar: shrunk as a whole (not below half) until the tabs and buttons fit
		String[] btn = new String[BAR_BUTTONS.length];
		float need = 10.0f;
		for (Tab t : tabs) {
			need += Ui.textW(t.name().toUpperCase(Locale.ROOT)) + 18.0f;
		}
		for (int i = 0; i < btn.length; i++) {
			btn[i] = i == 3 ? BAR_BUTTONS[i] + "  " + PhotoControls.cleanKeyName().toUpperCase(Locale.ROOT)
					: i == 2 ? BAR_BUTTONS[i] + "  " + PhotoControls.helpKeyName() : BAR_BUTTONS[i];
			need += Ui.textW(btn[i]) + 14.0f;
		}
		float bk = need > w ? Math.max(0.5f, w / need) : 1.0f;
		float fs = Ui.TEXT * bk;
		float ty = top + 1.0f + (Ui.TEXT - fs) * 0.5f;
		float tx = 10.0f * bk;
		boolean inBar = my >= top && my < rowTop;
		for (int i = 0; i < tabs.length; i++) {
			String name = tabs[i].name().toUpperCase(Locale.ROOT);
			float tw = Ui.textW(name, fs);
			boolean hot = i == activeTab;
			boolean hov = inBar && mx >= tx - 4.0f && mx < tx + tw + 4.0f;
			Ui.text(gr, name, tx, ty, fs, hot ? ACCENT : (hov ? VALUE_COLOR : TAB_DIM), false);
			if (hot) {
				Ui.fill(gr, tx, top + 14.0f, tx + tw, top + 15.0f, ACCENT);
			}
			tabX[i * 2] = tx - 4.0f;
			tabX[i * 2 + 1] = tx + tw + 4.0f;
			tx += tw + 18.0f * bk;
		}
		float bx = w - 10.0f * bk;
		for (int i = 0; i < btn.length; i++) {
			float bw = Ui.textW(btn[i], fs);
			float x0 = bx - bw;
			boolean hot = inBar && mx >= x0 - 4.0f && mx < bx + 4.0f;
			Ui.text(gr, btn[i], x0, ty, fs, hot ? ACCENT : TAB_DIM, false);
			barBtnX[i * 2] = x0 - 4.0f;
			barBtnX[i * 2 + 1] = bx + 4.0f;
			bx = x0 - 14.0f * bk;
		}

		Ui.textFit(gr, summaryLine(), w / 2.0f, top - 14.0f, Ui.TEXT, w - 12.0f, SUMMARY_COLOR, true);

		boolean overWin = win != null && win.contains(mx, my);
		hoveredCell = overWin || openCell != null && inPopup(mx, my) ? null : cellAt(mx, my);
		Cell[] cs = pageCells();
		int n = cs.length;
		for (int i = 0; i < n; i++) {
			float[] sp = span(i, n);
			float x0 = sp[0];
			float x1 = sp[1];
			float cx = (x0 + x1) / 2.0f;
			Cell c = cs[i];
			boolean hov = c == hoveredCell || i == kbSel;
			boolean isOpen = c == openCell;
			if (hov || isOpen) {
				Ui.fill(gr, x0, rowTop + 1.0f, x1, h, HOVER_FILL);
			}
			if (i > 0 && i != (n + 1) / 2) {
				Ui.fill(gr, x0, rowTop + 6.0f, x0 + px, h - 6.0f, DIVIDER);
			}
			boolean locked = c.locked();
			boolean active = (hov || isOpen) && !locked;
			// a value set by the auto mode is grey with " · A"; one set by the installed filter just grey
			String shown = locked && isTab("Camera") && !(FilterSession.filtersLocked() && isFilterCell(c)) ? c.value() + " · A" : c.value();
			String value = active && !c.button() ? "< " + shown + " >" : shown;
			Ui.textFit(gr, c.label().toUpperCase(Locale.ROOT), cx, rowTop + 6.0f, Ui.TEXT, x1 - x0 - 8.0f, LABEL_COLOR,
					false);
			Ui.textFit(gr, value, cx, rowTop + 19.0f, Ui.TEXT, x1 - x0 - 8.0f,
					locked ? HINT_COLOR : (active ? ACCENT : VALUE_COLOR), true);
		}

		if (paged()) {
			for (int side = 0; side < 2; side++) {
				float bx0 = side == 0 ? 0.0f : rowRight();
				float bx1 = side == 0 ? PAGE_BLOCK_W : w;
				boolean hot = mx >= bx0 && mx < bx1 && my >= rowTop;
				Ui.fill(gr, bx0, rowTop + 1.0f, bx1, h, hot ? HOVER_FILL : SELECT_FILL);
				float edge = side == 0 ? bx1 - px : bx0;
				Ui.fill(gr, edge, rowTop + 6.0f, edge + px, h - 6.0f, DIVIDER);
				float acx = (bx0 + bx1) / 2.0f;
				Ui.textCentered(gr, side == 0 ? "<" : ">", acx, rowTop + 9.0f, Ui.TEXT, hot ? ACCENT : VALUE_COLOR, false);
				String pg = (Math.min(page, pageCount() - 1) + 1) + "/" + pageCount();
				Ui.textCentered(gr, pg, acx, rowTop + 23.0f, Ui.TEXT, LABEL_COLOR, false);
			}
		}

		// shutter button: dark disc, white ring, white inner disc
		{
			float scx = w / 2.0f, scy = h - ROW_H / 2.0f;
			boolean hot = overShutter(mx, my) && my >= rowTop;
			Ui.disc(gr, scx, scy, 17.0f, 0xE6141414);
			Ui.ring(gr, scx, scy, 16.25f, 1.5f, hot ? ACCENT : 0xFFFFFFFF);
			Ui.disc(gr, scx, scy, hot ? 13.5f : 12.5f, hot ? ACCENT : 0xFFFFFFFF);
		}

		if (win == TIME_WIN) {
			win.draw(gr, "TIME / WEATHER", false, TimeWeather.rows(), "Changes the picture only, not the world",
					SideWindow.DIM, mx, my, top);
		} else if (win == EDITOR_WIN) {
			win.plus = true;
			win.plusEnabled = Editor.maskCount() < Editor.MAX_MASKS;
			win.draw(gr, Editor.title(), false, Editor.rows(), Editor.footer(), SideWindow.DIM, mx, my, top);
			Editor.drawMenu(gr, mx, my);
		} else if (win == CUSTOM_WIN) {
			String title = CustomRecipes.slotName(CustomRecipes.editingSlot(FilterSession.getRecipeIndex()))
					.toUpperCase(Locale.ROOT);
			win.draw(gr, title, false, editorRows(), "Scroll for more  /  Double-click a slider to reset",
					SideWindow.DIM, mx, my, top);
		}

		if (openCell != null) {
			drawPopup(gr, top, mx, my);
		}
		Keys.draw(gr, mx, my);
		SettingsOverlay.drawNotice(gr, true);   // over the lists and windows
	}

	private static boolean isFilterCell(Cell c) {
		return c.label().equals("ND Filter") || c.label().equals("Polarizer") || c.label().equals("Mist");
	}

	private void drawPopup(GuiGraphicsExtractor gr, float panelTop, float mx, float my) {
		Cell[] cs = pageCells();
		int idx = -1;
		for (int i = 0; i < cs.length; i++) {
			if (cs[i] == openCell) {
				idx = i;
			}
		}
		if (idx < 0) {
			closePopup();
			return;
		}
		String[] opts = openCell.options();
		int rows = Math.min(opts.length, POPUP_MAX_ROWS);
		openScroll = Mc.clamp(openScroll, 0, Math.max(0, opts.length - rows));
		float ph = rows * POPUP_ITEM_H + 2.0f;
		float[] sp = span(idx, cs.length);
		float pw = Math.max(sp[1] - sp[0], POPUP_MIN_W);
		for (String o : opts) {
			pw = Math.max(pw, Ui.textW(o) + 14.0f);
		}
		float x = Math.max(0.0f, Math.min(sp[0], Ui.w() - pw));
		float y1 = panelTop - 2.0f;
		float y0 = y1 - ph;
		float px = Ui.px();
		Ui.fill(gr, x, y0, x + pw, y1, POPUP_BG);
		Ui.fill(gr, x, y0, x + pw, y0 + px, BORDER);
		Ui.fill(gr, x, y1 - px, x + pw, y1, BORDER);
		for (int r = 0; r < rows; r++) {
			int oi = openScroll + r;
			float iy = y0 + 1.0f + r * POPUP_ITEM_H;
			boolean cur = oi == openCell.index();
			boolean hov = (mx >= x && mx < x + pw && my >= iy && my < iy + POPUP_ITEM_H) || oi == openHover;
			if (hov) {
				Ui.fill(gr, x, iy, x + pw, iy + POPUP_ITEM_H, HOVER_FILL);
			} else if (cur) {
				Ui.fill(gr, x, iy, x + pw, iy + POPUP_ITEM_H, SELECT_FILL);
			}
			Ui.text(gr, opts[oi], x + 6.0f, iy - 0.5f, Ui.TEXT, cur ? ACCENT : VALUE_COLOR, false);
		}
		if (openScroll > 0) {
			Ui.fill(gr, x + pw - 4.0f, y0 + 2.0f, x + pw - 2.0f, y0 + 4.0f, VALUE_COLOR);
		}
		if (openScroll + rows < opts.length) {
			Ui.fill(gr, x + pw - 4.0f, y1 - 4.0f, x + pw - 2.0f, y1 - 2.0f, VALUE_COLOR);
		}
		popupBounds[0] = x;
		popupBounds[1] = y0;
		popupBounds[2] = x + pw;
		popupBounds[3] = y1;
	}

	/** Spec 4 (CameraUi.cpp 3871-3884): mode, f, shutter, ISO, K, aspect, photo size (the real size). */
	public static String summaryLine() {
		String mode = FilterSession.shootModeIndex() == 3 ? "" : FilterSession.shootModeLabel() + "  ·  ";
		int wbK = FilterSession.getWhiteBalanceKelvin();
		int[] real = PhotoCapture.realSize();
		return mode + FilterSession.APERTURE_OPTIONS[FilterSession.apertureIndex()] + " · " + FilterSession.getShutterLabel()
				+ " · ISO " + FilterSession.isoNumber() + (wbK == 5500 ? "" : " · " + wbK + "K") + "  ·  "
				+ Framing.aspect().label() + " · " + real[0] + "x" + real[1];
	}

	// ------------------------------------------------------------------ mouse

	//? if >=1.21.9 {
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
	//?} else {
	/*@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		boolean[] dc = new boolean[1];
		MouseButtonEvent event = Input.press(this, mouseX, mouseY, button, dc);
		boolean doubleClick = dc[0];
	*///?}
		Ui.measure();
		float mx = Ui.fromGui(event.x());
		float my = Ui.fromGui(event.y());
		shift = shiftKey || event.hasShiftDown();
		shiftHeld = shift;
		float top = Ui.h() - panelH();
		boolean left = Input.button(event) == 0;
		boolean mid = Input.button(event) == 2;
		Freeze.menuLeftHeld |= left;
		SideWindow win = sideWindow();

		if (Keys.isOpen()) {
			Keys.click(mx, my, Input.button(event));
			return true;
		}
		if (win == EDITOR_WIN && Editor.menuOpen()) {
			if (Editor.menuClick(mx, my) || left) {
				return true;
			}
		}
		if (Input.button(event) == 1) {
			Editor.release();
			closePopup();          // right click closes a list; held, it looks around (mouseDragged)
			if (win != null) {
				win.closeLists();
			}
			return true;
		}
		Cell wasOpen = openCell;
		if (openCell != null) {
			if (inPopup(mx, my)) {
				if (left) {
					int oi = openScroll + (int) ((my - popupBounds[1] - 1.0f) / POPUP_ITEM_H);
					if (oi >= 0 && oi < openCell.options().length) {
						openCell.select(oi);
					}
				}
				closePopup();
				return true;
			}
			closePopup();
		}

		if (win != null) {
			int res = win.click(mx, my, Input.button(event), shift);
			if (res == 2) {
				setTab(0);
				return true;
			}
			if (res == 3) {
				float[] at = win.plusBox();
				Editor.openMenu(at[0], at[1]);
				return true;
			}
			if (res == 1) {
				return true;
			}
		}

		if (mid) {
			Cell hit = cellAt(mx, my);
			if (hit != null && !hit.locked()) {
				hit.reset();
				PanelSounds.resetClick();
			}
			return true;
		}

		if (my >= top && my < top + TABBAR_H) {
			if (left) {
				for (int i = 0; i < BAR_BUTTONS.length; i++) {
					if (mx >= barBtnX[i * 2] && mx < barBtnX[i * 2 + 1]) {
						barButton(i);
						return true;
					}
				}
				for (int i = 0; i < tabs.length; i++) {
					if (mx >= tabX[i * 2] && mx < tabX[i * 2 + 1]) {
						setTab(i);
						break;
					}
				}
			}
			return true;
		}

		if (left && paged() && my >= top + TABBAR_H && (mx >= rowRight() || mx < rowLeft())) {
			int d = mx < rowLeft() ? -1 : 1;
			page = (Math.min(page, pageCount() - 1) + d + pageCount()) % pageCount();
			kbSel = -1;
			return true;
		}

		if (left && my >= top + TABBAR_H && overShutter(mx, my)) {
			PhotoCapture.request();
			return true;
		}
		Cell hit = cellAt(mx, my);
		if (hit != null) {
			if (left && !hit.locked()) {
				pressCell(hit, wasOpen);
			}
			return true;
		}

		if (left && my < top) {
			if (isTab("Editor")) {
				Editor.press(mx, my);   // every click on the picture is the Editor's (it never sets the focus)
			} else if (Framing.onPicture(mx / Ui.w(), 1.0f - my / Ui.h())) {   // (a click on a black bar changes nothing)
				FilterSession.setFocus(mx / Ui.w(), 1.0f - my / Ui.h());
			}
			return true;
		}
		//? if >=1.21.9 {
		return super.mouseClicked(event, doubleClick);
		//?} else
		/*return super.mouseClicked(event.x(), event.y(), event.button());*/
	}

	private void pressCell(Cell hit, Cell wasOpen) {
		if (hit.button()) {
			hit.press();
			PanelSounds.dialTick(0.5f);
		} else if (hit.options().length == 2) {
			hit.step(hit.index() == 0 ? 1 : -1);   // a 2-option cell flips
			PanelSounds.dialTick(0.5f);
		} else if (hit != wasOpen && hit.options().length > 2) {
			openPopup(hit);
		}
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
	//?} else {
	/*@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		MouseButtonEvent event = Input.button(mouseX, mouseY, button);
	*///?}
		if (Input.button(event) == 0) {
			SideWindow win = sideWindow();
			if (win != null) {
				win.release();
			}
			EDITOR_WIN.release();
			CUSTOM_WIN.release();
			Editor.release();
			Freeze.menuLeftHeld = false;
			TIME_WIN.release();
		}
		//? if >=1.21.9 {
		return super.mouseReleased(event);
		//?} else
		/*return super.mouseReleased(event.x(), event.y(), event.button());*/
	}

	//? if >=1.21.9 {
	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
	//?} else {
	/*@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
		MouseButtonEvent event = Input.button(mouseX, mouseY, button);
	*///?}
		shift = shiftKey || event.hasShiftDown();
		shiftHeld = shift;
		if (Input.button(event) == 1) {
			// Holding the right button looks around with the menu open.
			double scale = Minecraft.getInstance().getWindow().getGuiScale();
			double f = Mc.sensitivity() * 0.6 + 0.2;
			double k = f * f * f * 8.0;       // the game's own mouse-to-turn factor
			Freeze.look(dx * scale * k, dy * scale * k);
			return true;
		}
		if (Input.button(event) == 0) {
			Ui.measure();
			float mx = Ui.fromGui(event.x());
			float my = Ui.fromGui(event.y());
			SideWindow win = sideWindow();
			if (win != null && win.busy()) {
				win.drag(mx, my, shift);
				return true;
			}
			if (Editor.dragging()) {
				Editor.drag(mx, my);
				return true;
			}
		}
		//? if >=1.21.9 {
		return super.mouseDragged(event, dx, dy);
		//?} else
		/*return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);*/
	}

	@Override
	//? if >=1.20.2 {
	public boolean mouseScrolled(double gx, double gy, double sx, double sy) {
	//?} else {
	/*public boolean mouseScrolled(double gx, double gy, double sy) {
		double sx = 0;
	*///?}
		if (sy == 0) {
			return false;
		}
		Ui.measure();
		float mx = Ui.fromGui(gx);
		float my = Ui.fromGui(gy);
		int dir = sy > 0 ? 1 : -1;
		if (Keys.isOpen()) {
			return true;
		}
		if (openCell != null && inPopup(mx, my)) {
			openScroll -= dir;
			return true;
		}
		SideWindow win = sideWindow();
		if (win != null && win.wheel(mx, my, dir, shift)) {
			return true;
		}
		Cell c = cellAt(mx, my);
		if (c == null) {
			if (my < Ui.h() - panelH()) {
				FilterSession.adjustZoom(sy);
			}
			return true;
		}
		if (c.button() || c.locked()) {
			return true;
		}
		c.step(dir);
		PanelSounds.dialTick(dir > 0 ? 0.72f : 0.28f);
		return true;
	}

	private void barButton(int i) {
		PanelSounds.resetClick();
		switch (i) {
			case 0 -> {
				FilterSession.resetAll();
				Toast.show("All settings reset");
			}
			case 1 -> {
				if (isTab("Editor")) {   // these two have their rows in the side window, not in cells
					Editor.resetAll();
				} else if (isTab("Time / Weather")) {
					TimeWeather.resetPage();
				}
				for (Cell c : pageCells()) {
					if (!c.button() && !keptOnPageReset(c)) {
						c.reset();
					}
				}
				Toast.show(tabs[activeTab].name() + " reset");
			}
			case 2 -> Keys.setOpen(true);
			default -> PhotoControls.setCleanView(true);
		}
	}

	// ------------------------------------------------------------------ keys

	//? if >=1.21.9 {
	@Override
	public boolean keyReleased(KeyEvent event) {
	//?} else {
	/*@Override
	public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
		KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
	*///?}
		if (Input.key(event) == GLFW.GLFW_KEY_LEFT_SHIFT || Input.key(event) == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			shift = false;
			shiftKey = false;
			shiftHeld = false;
		}
		if (Input.key(event) == GLFW.GLFW_KEY_LEFT_CONTROL || Input.key(event) == GLFW.GLFW_KEY_RIGHT_CONTROL) {
			ctrl = false;
		}
		//? if >=1.21.9 {
		return super.keyReleased(event);
		//?} else
		/*return super.keyReleased(event.key(), event.scancode(), event.modifiers());*/
	}

	//? if >=1.21.9 {
	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
	//?} else {
	/*@Override
	public boolean charTyped(char chr, int modifiers) {
		net.minecraft.client.input.CharacterEvent event = new net.minecraft.client.input.CharacterEvent(chr);
	*///?}
		//? if >=1.21.9 {
		return super.charTyped(event);
		//?} else
		/*return super.charTyped((char) event.codepoint(), 0);*/
	}

	//? if >=1.21.9 {
	@Override
	public boolean keyPressed(KeyEvent event) {
	//?} else {
	/*@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
	*///?}
		int key = Input.key(event);
		if (key == GLFW.GLFW_KEY_LEFT_SHIFT || key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			shift = true;
			shiftKey = true;
			shiftHeld = true;
		}
		if (key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL) {
			ctrl = true;
		}
		SideWindow win = sideWindow();
		if (Keys.isOpen()) {
			Keys.key(event);
			return true;
		}
		if (win == TIME_WIN && openCell == null) {
			var mc = Minecraft.getInstance();
			Ui.measure();
			float pmx = Ui.fromGui(Mc.mouseX() * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth()));
			float pmy = Ui.fromGui(Mc.mouseY() * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight()));
			if (TimeWeather.typeKey(key, shift || event.hasShiftDown(), "DAY TIME".equals(TIME_WIN.rowUnder(pmx, pmy)))) {
				return true;
			}
		}
		if (openCell != null) {
			if (event.isEscape()) {
				closePopup();
				return true;
			}
			int n = openCell.options().length;
			if (event.isUp() || event.isDown()) {
				openHover = Mc.clamp(openHover + (event.isUp() ? -1 : 1), 0, n - 1);
				int rows = Math.min(n, POPUP_MAX_ROWS);
				openScroll = Mc.clamp(openScroll, openHover - rows + 1, openHover);
				return true;
			}
			if (event.isConfirmation()) {
				openCell.select(openHover);
				closePopup();
				return true;
			}
			return true; // swallow everything else while the list is up
		}
		if (event.isEscape() && win != null && win.listOpen()) {
			win.closeLists();
			return true;
		}
		KeyMapping open = PhotoControls.panelKey();
		if (open != null && Input.matches(open, event)) {
			this.onClose();
			return true;
		}
		if (PhotoControls.zoomKey(event)) {
			return true;
		}
		if (key == GLFW.GLFW_KEY_PAGE_UP || key == GLFW.GLFW_KEY_PAGE_DOWN) {
			setTab((activeTab + (key == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1) + tabs.length) % tabs.length);
			return true;
		}
		boolean arrow = event.isUp() || event.isDown() || event.isLeft() || event.isRight() || event.isConfirmation();
		if (arrow && win != null) {
			win.key(event.isUp() ? 0 : event.isDown() ? 1 : event.isLeft() ? 2 : event.isRight() ? 3 : 4);
			return true;
		}
		if (arrow) {
			stripKey(event);
			return true;
		}
		if (PhotoControls.menuKey(event)) {
			return true;
		}
		//? if >=1.21.9 {
		return super.keyPressed(event);
		//?} else
		/*return super.keyPressed(event.key(), event.scancode(), event.modifiers());*/
	}

	/** Left / Right pick a cell (past the end: next page), Up / Down step it, Enter presses / flips / opens. */
	private void stripKey(KeyEvent event) {
		Cell[] cs = pageCells();
		if (cs.length == 0) {
			return;
		}
		if (kbSel < 0) {
			kbSel = 0;
			for (int i = 0; i < cs.length; i++) {
				if (cs[i] == hoveredCell) {
					kbSel = i;
				}
			}
			if (event.isLeft() || event.isRight()) {
				return;
			}
		}
		if (event.isLeft() || event.isRight()) {
			int d = event.isRight() ? 1 : -1;
			int k = kbSel + d;
			if (k < 0 || k >= cs.length) {
				if (paged()) {
					page = (Math.min(page, pageCount() - 1) + d + pageCount()) % pageCount();
				}
				k = d > 0 ? 0 : pageCells().length - 1;
			}
			kbSel = k;
			return;
		}
		Cell c = cs[Math.min(kbSel, cs.length - 1)];
		if (c.locked()) {
			return;
		}
		if (event.isConfirmation()) {
			pressCell(c, null);
		} else if (!c.button()) {
			c.step(event.isUp() ? 1 : -1);
			PanelSounds.dialTick(event.isUp() ? 0.72f : 0.28f);
		}
	}
}
