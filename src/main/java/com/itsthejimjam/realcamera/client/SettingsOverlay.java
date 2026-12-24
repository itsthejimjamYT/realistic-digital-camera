package com.itsthejimjam.realcamera.client;

import java.util.Locale;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The viewfinder: framing bars, grid, focus mark, histogram, light meter, the readout and
 * hint lines and the notice line. Drawn in {@link Ui} units and its font.
 */
public final class SettingsOverlay {

	private static final int BAR_COLOR = 0xFF000000;
	private static final int GRID_COLOR = 0x40FFFFFF;
	private static final int TEXT_COLOR = 0xFFFFFFFF;
	private static final int HINT_COLOR = 0xFFB0B0B0;
	private static final int ACCENT = 0xFFFFE24D;
	private static final int FOCUS_COLOR = 0x99FFFFFF;
	private static final int PICK_COLOR = 0xFFFFE24D;
	private static final int METER_TRACK = 0x88FFFFFF;
	private static final int METER_OK = 0xFF6BE06B;
	private static final int METER_WARN = 0xFFF2C14E;
	private static final int METER_CLIP = 0xFFF25C5C;

	/** Each frame over the game's HUD ({@link Loader#hud}). */
	static void drawHud(GuiGraphicsExtractor graphics) {
		if (!FilterSession.isActive()) {
			return;
		}
		//? if >=1.21.6
		graphics.nextStratum();
		Ui.begin(graphics);
		try {
			if (PhotoCapture.wantsBigFrame()) {
				if (PhotoCapture.showProgressThisFrame()) {
					String text = String.format(Locale.ROOT, "EXPOSING…  %.1fs / %.1fs",
							PhotoCapture.exposureElapsedSeconds(), PhotoCapture.exposureTotalSeconds());
					Ui.textCentered(graphics, text, Ui.w() / 2.0f, Ui.h() - 22.0f, Ui.TEXT, ACCENT, true);
				}
				return;
			}
			if (PhotoModeSession.noLensAttached()) {
				noLens(graphics);
			} else {
				draw(graphics);
			}
		} finally {
			Ui.end(graphics);
		}
	}

	/** A camera body without glass: a plain prompt, nothing else works. */
	private static void noLens(GuiGraphicsExtractor gr) {
		String msg = "ATTACH A LENS";
		String sub = "press " + net.minecraft.client.Minecraft.getInstance().options.keyInventory.getTranslatedKeyMessage().getString()
				+ " to open the camera menu";
		float half = Math.max(Ui.textW(msg, Ui.TEXT * 1.35f), Ui.textW(sub)) / 2.0f + 12.0f;
		float cx = Ui.w() / 2.0f, cy = Ui.h() / 2.0f;
		Ui.fill(gr, cx - half, cy - 22.0f, cx + half, cy + 22.0f, 0xB0000000);
		Ui.textCentered(gr, msg, cx, cy - 16.0f, Ui.TEXT * 1.35f, TEXT_COLOR, true);
		Ui.textCentered(gr, sub, cx, cy + 4.0f, Ui.TEXT, HINT_COLOR, true);
	}

	/** The short notice of the moment ("Saved ...", errors). */
	static void drawNotice(GuiGraphicsExtractor gr, boolean menu) {
		String toast = Toast.current();
		if (toast != null) {
			int a = Math.round(255 * Toast.alpha());
			float cx = Ui.w() / 2.0f, y = Ui.h() - (menu ? 62.0f + 30.0f : 44.0f);
			float half = Math.min(Ui.textW(toast), Ui.w() - 12.0f) / 2.0f + 6.0f;
			Ui.fill(gr, cx - half, y - 3.0f, cx + half, y + Ui.TEXT + 4.0f, Math.round(a * 0.55f) << 24);   // readable on a bright picture
			Ui.textFit(gr, toast, cx, y, Ui.TEXT, Ui.w() - 12.0f,
					(a << 24) | (Toast.isError() ? 0xF25C5C : 0xFFFFFF), true);
		}
	}

	private static void draw(GuiGraphicsExtractor gr) {
		float w = Ui.w();
		float h = Ui.h();
		float px = Ui.px();
		int[] box = Framing.cropRect(Math.round(w * 16.0f), Math.round(h * 16.0f));
		float fx0 = box[0] / 16.0f;
		float fy0 = box[1] / 16.0f;
		float fx1 = (box[0] + box[2]) / 16.0f;
		float fy1 = (box[1] + box[3]) / 16.0f;
		if (fx0 > 0.01f) {
			Ui.fill(gr, 0, 0, fx0, h, BAR_COLOR);
			Ui.fill(gr, fx1, 0, w, h, BAR_COLOR);
		}
		if (fy0 > 0.01f) {
			Ui.fill(gr, 0, 0, w, fy0, BAR_COLOR);
			Ui.fill(gr, 0, fy1, w, h, BAR_COLOR);
		}
		if (PhotoControls.cleanView()) {
			return;   // Clean View: only the framing bars stay
		}
		boolean menu = SettingsPanelScreen.isOpen();

		drawGrid(gr, FilterSession.getGridIndex(), fx0, fy0, fx1, fy1, px);

		float focusX = FilterSession.getFocusU() * w;
		float focusY = (1.0f - FilterSession.getFocusV()) * h;
		plus(gr, focusX, focusY, 4.0f, px, FOCUS_COLOR);

		if (FilterSession.isFocusPicking()) {
			float cx = FilterSession.getCursorU() * w;
			float cy = (1.0f - FilterSession.getCursorV()) * h;
			plus(gr, cx, cy, 8.0f, px, PICK_COLOR);
			Ui.frame(gr, cx - 9.0f, cy - 9.0f, cx + 9.0f, cy + 9.0f, Math.max(px, 0.5f), PICK_COLOR);
		}

		if (FilterSession.histogramOn()) {
			int hw = Histogram.compactWidth();
			int hh = Histogram.compactHeight();
			int anchor = FilterSession.hudAnchor();   // 0 TR, 1 TL, 2 BR, 3 BL
			boolean right = (anchor == 0 || anchor == 2) && !SettingsPanelScreen.sideWindowShowing();   // never under a side window
			boolean bottom = anchor == 2 || anchor == 3;
			float hx = right ? fx1 - 8.0f - hw : fx0 + 8.0f;
			float hy = bottom ? Math.min(fy1, menu ? h - 62.0f - 16.0f : h - 34.0f) - 8.0f - hh : fy0 + 8.0f;
			Ui.push(gr);
			Ui.translate(gr, hx, hy);
			Histogram.drawCompact(gr, 0, 0);
			Ui.pop(gr);
		}

		if (FilterSession.fpsCounter) {
			// spec 4: "{fps} FPS", top-left of the frame, 8 in; green from 55, amber from 35, else red
			int fps = Mc.fps();
			double pm = GpuTimer.ms();
			String t = pm >= 0 ? String.format(Locale.ROOT, "%d FPS  ·  PM %.1f ms", fps, pm) : fps + " FPS";
			boolean histHere = FilterSession.histogramOn() && (FilterSession.hudAnchor() == 1
					|| (FilterSession.hudAnchor() == 0 && SettingsPanelScreen.sideWindowShowing()));
			float bx = fx0 + 8.0f, by = fy0 + 8.0f + (histHere ? Histogram.compactHeight() + 4.0f : 0.0f);
			float bw = Ui.textW(t) + 12.0f;
			Ui.fill(gr, bx, by, bx + bw, by + 18.0f, 0x90000000);
			Ui.frame(gr, bx, by, bx + bw, by + 18.0f, Math.max(px, 0.5f), 0x55FFFFFF);
			Ui.text(gr, t, bx + 6.0f, by + 5.5f, fps >= 55 ? METER_OK : fps >= 35 ? METER_WARN : METER_CLIP, false);
		}

		if (FilterSession.meterOn()) {
			float mcx = (fx0 + fx1) / 2.0f;
			drawMeter(gr, mcx, fy0 + 16.0f, Histogram.meterStops(), px);
			String mode = FilterSession.shootModeIndex() == 3 ? "" : FilterSession.shootModeLabel() + " · ";
			String ml = mode + FilterSession.METERING_OPTIONS[FilterSession.meteringIndex()].toUpperCase(Locale.ROOT);
			Ui.textCentered(gr, ml, mcx, fy0 + 24.0f, Ui.FONT * 1.05f, HINT_COLOR, true);
		}

		if (menu) {
			return;   // (the menu draws the notice itself, last)
		}
		drawNotice(gr, false);
		String readout = readoutLine();
		String hint = hintLine();
		float longest = Math.max(Ui.textW(readout), Ui.textW(hint));
		float s = longest > w - 12.0f ? (w - 12.0f) / longest : 1.0f;
		Ui.textCentered(gr, readout, w / 2.0f, h - 4.0f - 26.0f * s, Ui.TEXT * s, TEXT_COLOR, true);
		Ui.textCentered(gr, hint, w / 2.0f, h - 4.0f - 13.0f * s, Ui.TEXT * s,
				FilterSession.isFocusPicking() ? PICK_COLOR : HINT_COLOR, true);
	}

	private static String hintLine() {
		return FilterSession.isFocusPicking()
				? "move mouse to aim  ·  L-click: set focus  ·  " + PhotoControls.keyName("focus") + ": cancel"
				: String.format("%s settings  ·  scroll zoom  ·  %s focus  ·  L-click shoot  ·  R-click exit",
						PhotoControls.keyName("settings"), PhotoControls.keyName("focus"));
	}

	/** Spec 4 (CameraUi.cpp ReadoutLine), in Zelda's order. */
	public static String readoutLine() {
		final String sep = "   ·   ";
		StringBuilder s = new StringBuilder();
		if (FilterSession.shootModeIndex() != 3) {
			s.append(FilterSession.shootModeLabel()).append("  ·  ");
		}
		s.append(Framing.aspect().label()).append(sep).append(FilterSession.APERTURE_OPTIONS[FilterSession.apertureIndex()])
				.append(" · ").append(FilterSession.getShutterLabel()).append(" · ISO ").append(FilterSession.isoReadout());
		float ev = FilterSession.getExposureComp();
		if (Math.abs(ev) >= 0.05f) {
			s.append(String.format(Locale.ROOT, "%s%+.1f EV", sep, ev));
		}
		int wbK = FilterSession.getWhiteBalanceKelvin();
		if (wbK != 5500) {
			s.append(sep).append(wbK).append('K');
		}
		if (Bracket.on()) {
			s.append(sep).append("BRKT ").append(Bracket.frames()).append('x').append(Bracket.evStep()).append("EV");
		} else if (PhotoModeSession.willLongExpose()) {
			s.append(sep).append("LONG");
		}
		if (FilterSession.dofIndex() == 1) {
			s.append(sep).append("DOF");
		}
		if (FilterSession.filterNdIndex() != 0 && !FilterSession.filtersLocked()) {
			s.append(sep).append(FilterSession.FILTER_ND_OPTIONS[FilterSession.filterNdIndex()]);
		}
		if (Freeze.worldFrozen()) {
			s.append(sep).append("FROZEN");
		}
		if (Framing.getSizeIndex() > 0) {
			s.append(sep).append("HOTSAMPLE");
		}
		if (!PhotoModeSession.lensLabel().isEmpty()) {
			s.append(sep).append(PhotoModeSession.lensLabel());
		}
		if (!PhotoModeSession.filterLabel().isEmpty()) {
			s.append(" + ").append(PhotoModeSession.filterLabel());
		}
		if (!PhotoModeSession.shakeState().isEmpty()) {
			s.append(sep).append(PhotoModeSession.shakeState());   // TRIPOD / BRACED / HANDHELD
		}
		if (!PhotoModeSession.cardLabel().isEmpty()) {
			s.append(sep).append(PhotoModeSession.cardLabel());
		}
		s.append(sep).append('~').append(FilterSession.focalLengthMm()).append("mm");
		return s.toString();
	}

	private static void plus(GuiGraphicsExtractor g, float x, float y, float r, float px, int col) {
		float t = Math.max(px, 0.5f) * 0.5f;
		Ui.fill(g, x - r, y - t, x + r, y + t, col);
		Ui.fill(g, x - t, y - r, x + t, y + r, col);
	}

	/** A +-3 stop scale with a pointer at the metered error (34 units a stop). */
	private static void drawMeter(GuiGraphicsExtractor g, float cx, float y, float stops, float px) {
		final float per = 34.0f;
		final float half = per * 3.0f;
		float t = Math.max(px, 0.5f);
		Ui.fill(g, cx - half, y, cx + half, y + t, METER_TRACK);
		for (int s = -3; s <= 3; s++) {
			float tx = cx + s * per;
			float th = s == 0 ? 6.0f : 3.0f;
			Ui.fill(g, tx, y - th, tx + t, y + th, METER_TRACK);
		}
		if (Bracket.on()) {   // a tick under the scale at each frame's exposure
			for (float off : Bracket.offsets()) {
				float bx = cx + Math.max(-3.15f, Math.min(3.15f, stops + off)) * per;
				Ui.fill(g, bx - 1.0f, y + 4.0f, bx + 1.0f, y + 10.0f, ACCENT);
			}
		}
		float c = Math.max(-3.15f, Math.min(3.15f, stops));
		float pxx = cx + c * per;
		int col = Math.abs(stops) <= 0.33f ? METER_OK : Math.abs(stops) <= 1.0f ? METER_WARN : METER_CLIP;
		Ui.tri(g, pxx - 4.5f, y - 9.0f, pxx + 4.5f, y - 9.0f, pxx, y - 4.0f, col);
	}

	private static void drawGrid(GuiGraphicsExtractor g, int type, float x0, float y0, float x1, float y1, float px) {
		float t = Math.max(px, 0.5f);
		float[] fr = switch (type) {
			case 1 -> new float[] {1f / 3f, 2f / 3f};
			case 2 -> new float[] {0.382f, 0.618f};
			case 3 -> new float[] {0.5f};
			case 5 -> new float[] {0.25f, 0.5f, 0.75f};
			default -> new float[0];
		};
		for (float f : fr) {
			float x = x0 + (x1 - x0) * f;
			float y = y0 + (y1 - y0) * f;
			Ui.fill(g, x, y0, x + t, y1, GRID_COLOR);
			Ui.fill(g, x0, y, x1, y + t, GRID_COLOR);
		}
		if (type == 4) {
			Ui.line(g, x0, y0, x1, y1, t, GRID_COLOR);
			Ui.line(g, x0, y1, x1, y0, t, GRID_COLOR);
		}
	}
}
