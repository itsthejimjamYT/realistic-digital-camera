package com.itsthejimjam.realcamera.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The side window of the Zelda photo mode (LIGHTING, STUDIO, EDITOR, TIME / WEATHER): a
 * movable list of rows (choices, sliders, buttons, checkboxes, headings) at the right of the
 * picture. Layout, colours, row kinds and input: docs/zelda-ui-spec.md 6.1 and 6.2. All
 * coordinates are {@link Ui} units.
 */
public final class SideWindow {
	public static final int CHOICE = 0, SLIDER = 1, HUE = 2, SAT = 3, TEMP = 4, BUTTON = 5, HEADING = 7, CHECK = 10, CUSTOM = 11;

	public static final int WIN_BG = 0xDE0C0C10;
	public static final int ACCENT = 0xFFFFE24D;
	public static final int LABEL = 0xFFCDCDD4;
	public static final int DIM = 0xFF6E6E76;
	public static final int VALUE = 0xFFFFFFFF;
	/** A drop-down box starts this far in, beside the < and > arrows. */
	private static final float DROP_IN = 14.0f;
	public static final int TRACK = 0x28FFFFFF;

	/** One row; built fresh every frame by the window's owner. */
	public static final class Row {
		int kind;
		String label = "";
		String value = "";
		boolean enabled = true;
		float t;                 // slider position 0..1
		float def;               // slider default 0..1
		float hue;               // for a SAT row: the hue its bar ends in
		String[] options;        // choice with a drop-down
		int index;
		boolean wrap;
		String text2;            // second button
		boolean on;              // checkbox
		boolean open = true;     // folding heading
		boolean folding;
		IntConsumer step;        // choice: -1 / +1
		IntConsumer pick;        // choice: option index
		Consumer<Float> set;     // slider
		Runnable press;
		Runnable press2;
		Runnable reset;
		boolean field;           // button drawn as a text field across the row (a search bar): value = typed text, "" = placeholder
		int searchPinned = -1;   // drop-down with a search bar: the first n options always stay on top; -1 = none
		Runnable letGo;          // button: runs when the mouse button that pressed it comes up (hold buttons)
		String shown;            // text drawn as the label when it differs from the row's name
		float height;            // CUSTOM
		Painter paint;
		Mouse mouse;

		String text() {
			return shown != null ? shown : label;
		}

		/** The row keeps {@code label} as its name (unique in the window) and shows this text. */
		public Row shown(String s) {
			this.shown = s;
			return this;
		}

		public Row folding(boolean isOpen, Runnable toggle) {
			this.folding = true;
			this.open = isOpen;
			this.press = toggle;
			return this;
		}

		public Row enabled(boolean e) {
			this.enabled = e;
			if (!e) {
				this.value = "-";
			}
			return this;
		}

		public Row options(String[] o, int idx, IntConsumer pk) {
			this.options = o;
			this.index = idx;
			this.pick = pk;
			return this;
		}

		/** Draws the button as a search bar across the whole row, like the one in a searchable drop-down: {@code value}
		 * is the typed text (with "_" while typing), empty shows the row's label as a dim placeholder. */
		public Row field() {
			this.field = true;
			return this;
		}

		/** The open drop-down gets a search bar: typing narrows the list; the first {@code pinned} options always stay. */
		public Row searchable(int pinned) {
			this.searchPinned = pinned;
			return this;
		}

		/** The setting only takes whole steps, this far apart (0..1 = the slider's length): a wheel or key step is never less. */
		public Row grid(float g) {
			this.grid = g;
			return this;
		}

		float grid;

		public Row reset(Runnable r) {
			this.reset = r;
			return this;
		}

		/** A button that acts while held: {@code press} on the press, this when the mouse button comes up. */
		public Row whileHeld(Runnable up) {
			this.letGo = up;
			return this;
		}

		public Row second(String text, Runnable r) {
			this.text2 = text;
			this.press2 = r;
			return this;
		}
	}

	/** Where a button row's first button starts: "+ Add" buttons (alone or with a second one) sit at the right edge, in
	 *  line with each other; others at the value column. */
	private static float buttonX(Row r, float vx0, float vx1, float fs) {
		float w1 = Ui.textW(r.value, fs) + 20.0f;
		float w = w1 + (r.text2 == null ? 0.0f : 6.0f + Ui.textW(r.text2, fs) + 20.0f);
		return r.value.startsWith("+ ") || vx0 + w > vx1 ? vx1 - w : vx0;
	}

	/** Test: a middle click on every row that has a default (as {@link #mouseClicked} does); how many reset. */
	public static int testMiddleAll(List<Row> rows) {
		int n = 0;
		for (Row r : rows) {
			if (!r.enabled) {
				continue;
			}
			if (r.reset != null) {
				r.reset.run();
				n++;
			} else if (r.set != null && (r.kind == SLIDER || r.kind == HUE || r.kind == SAT || r.kind == TEMP)) {
				r.set.accept(r.def);
				n++;
			}
		}
		return n;
	}

	/** Test: the smallest step (Shift + wheel) up from the middle on every slider; the names of those that did not move. */
	public static String testSmallSteps(java.util.function.Supplier<List<Row>> rows) {
		StringBuilder stuck = new StringBuilder();
		for (int i = 0; i < rows.get().size(); i++) {
			Row r = rows.get().get(i);
			if (!r.enabled || r.set == null || r.kind != SLIDER && r.kind != HUE && r.kind != SAT && r.kind != TEMP) {
				continue;
			}
			r.set.accept(0.5f);
			float was = rows.get().get(i).t;
			new SideWindow("test", 0.0f, 0.0f).stepRow(rows.get().get(i), 1, true);
			if (rows.get().get(i).t <= was) {
				stuck.append(r.label).append(' ');
			}
			rows.get().get(i).set.accept(r.t);
		}
		return stuck.toString().strip();
	}

	/** Test: the arrow of a choice row (one step), and the value a row shows. */
	public static void testStep(List<Row> rows, String label) {
		for (Row r : rows) {
			if (r.label.equals(label) && r.step != null) {
				r.step.accept(1);
			}
		}
	}

	/** Test: every slider that can be moved now, and one of them put at t (0..1). */
	public static String[] testSliders(List<Row> rows) {
		return rows.stream().filter(r -> r.enabled && r.set != null).map(r -> r.label).toArray(String[]::new);
	}

	public static void testSet(List<Row> rows, String label, float t) {
		rows.stream().filter(r -> r.label.equals(label) && r.set != null).findFirst().ifPresent(r -> r.set.accept(t));
	}

	public static String testValue(List<Row> rows, String label) {
		for (Row r : rows) {
			if (r.label.equals(label)) {
				return r.kind == CHECK ? String.valueOf(r.on) : r.value;
			}
		}
		return "(no row)";
	}

	public static Row choice(String label, String value, IntConsumer step) {
		Row r = new Row();
		r.kind = CHOICE;
		r.label = label;
		r.value = value;
		r.step = step;
		return r;
	}

	public static Row slider(int kind, String label, String value, float t, float def, Consumer<Float> set) {
		Row r = new Row();
		r.kind = kind;
		r.label = label;
		r.value = value;
		r.t = clamp01(t);
		r.def = clamp01(def);
		r.set = set;
		return r;
	}

	public static Row button(String label, String text, Runnable press) {
		Row r = new Row();
		r.kind = BUTTON;
		r.label = label;
		r.value = text;
		r.press = press;
		return r;
	}

	public static Row check(String label, boolean on, String text, Runnable toggle) {
		Row r = new Row();
		r.kind = CHECK;
		r.label = label;
		r.on = on;
		r.value = text;
		r.press = toggle;
		return r;
	}

	/** A row that draws itself: x0, y0, x1, y1 = its box. */
	public interface Painter {
		void draw(GuiGraphicsExtractor gr, float x0, float y0, float x1, float y1, float mx, float my);
	}

	/** Mouse on a row that draws itself: phase 0 press, 1 drag, 2 release, 3 double click. */
	public interface Mouse {
		void at(int phase, float mx, float my, float x0, float y0, float x1, float y1);
	}

	public static Row custom(String name, float height, Painter paint, Mouse mouse) {
		Row r = new Row();
		r.kind = CUSTOM;
		r.label = name;
		r.shown = "";
		r.height = height;
		r.paint = paint;
		r.mouse = mouse;
		return r;
	}

	/**
	 * Section tabs (spec 6.1 row kind 9): the window's headings as browser-style tabs, one section shown at a time.
	 * Drawn as Studio's list page draws its own: open tab filled with the accent, the others framed.
	 */
	public static Row tabs(String[] labels, int current, IntConsumer pick) {
		float[] at = new float[labels.length * 3];
		// boxes sized to the text with room round it (James 2026-12-16: "Time Controls" / "Weather Effects" did not fit);
		// shrunk together when the row is too narrow
		return custom("@sections", 20.0f, (gr, x0, y0, x1, y1, mx, my) -> {
			float fs = Ui.TEXT * 0.92f, pad = 7.0f, gap = 4.0f, total = 0.0f;
			for (String l : labels) {
				total += Ui.textW(l, fs) + 2.0f * pad + gap;
			}
			float k = total > x1 - x0 ? Math.max(0.6f, (x1 - x0) / total) : 1.0f;
			fs *= k;
			pad *= k;
			float x = x0;
			for (int i = 0; i < labels.length; i++) {
				float w = Ui.textW(labels[i], fs) + 2.0f * pad;
				float by0 = y0 + 2.0f, by1 = y0 + 18.0f;
				boolean hot = mx >= x && mx < x + w && my >= by0 && my < by1;
				if (i == current) {
					Ui.fill(gr, x, by0, x + w, by1, 0xFFFFE24D);
				} else {
					Ui.frame(gr, x, by0, x + w, by1, 1.0f, hot ? 0xFFFFFFFF : 0x55FFFFFF);
				}
				Ui.text(gr, labels[i], x + pad, (by0 + by1) * 0.5f - fs * 0.5f - 0.5f, fs,
						i == current ? 0xFF000000 : (hot ? 0xFFFFFFFF : 0xFFBBBBBB), false);
				w += gap;
				at[i * 3] = x;
				at[i * 3 + 1] = x + w;
				at[i * 3 + 2] = y0;
				x += w;
			}
		}, (phase, mx, my, x0, y0, x1, y1) -> {
			if (phase != 0) {
				return;
			}
			for (int i = 0; i < labels.length; i++) {
				if (mx >= at[i * 3] && mx < at[i * 3 + 1] && my >= at[i * 3 + 2] && my < at[i * 3 + 2] + 20.0f) {
					pick.accept(i);
				}
			}
		});
	}

	public static Row heading(String label) {
		Row r = new Row();
		r.kind = HEADING;
		r.label = label;
		return r;
	}

	// ------------------------------------------------------------------ state

	private final String key;
	private final float defaultWidth;
	private final float labelCol;
	private float fx = -1.0f;      // place as fractions of the screen; < 0 = default
	private float fy = -1.0f;
	private float width;
	private float userH = -1.0f;   // rows' height set with the corner grip; < 0 = fit the rows (Zelda's lay.hgt)
	/** The hint line under the window sits on a strip of the window's own background (Zelda's Studio notice). */
	public boolean footerBox;
	private boolean folded;
	private float scroll;
	private int selected = -1;     // keyboard row
	private String dragLabel;      // slider being dragged
	private boolean dragRelative;
	private float dragT;           // where a fine drag has got to (the setting itself may only take whole steps)
	private float dragLastX;
	private boolean moving;
	private float moveDx;
	private float moveDy;
	private boolean resizing;
	private String dropLabel;      // open drop-down
	private int dropScroll;
	private String dropQuery = "";
	private String[] viewOpts, viewLower;   // the options the filter below was made for (and their lower case)
	private String viewQ = "";
	private int[] dropView;                 // option indexes shown (null = all)
	/** The window whose drop-down has a search bar open (keys go to it). */
	private static SideWindow typingWin;
	private static final float BAR = 16.0f;
	private long lastClickMs;
	private String lastClickLabel = "";
	private float lastClickX;
	private float lastClickY;

	// geometry of the last frame
	private float x0, y0, x1, y1, rowsTop, rowsBottom, contentH;
	/** A square + button right of the title (the Editor's "add a mask"); a click on it returns 3. */
	public boolean plus;
	public boolean plusEnabled = true;
	private float plusX0, plusX1;

	/** Left edge and bottom of the + button, for the menu it opens. */
	public float[] plusBox() {
		return new float[] {plusX0, y0 + 20.0f};
	}

	/** The link at the right of the title; a click on it returns 2. */
	public String backText = "< CAMERA";

	private final List<Row> rows = new ArrayList<>();
	private final List<float[]> rowY = new ArrayList<>();
	private float[] drop;          // x0, y0, x1, y1 of the open list
	private float backX0, backX1, foldX0, foldX1;

	private boolean layoutRead;

	/** Spec 6.1: the place and size are kept per window between sessions. */
	private void readLayout() {
		layoutRead = true;
		String s = JbsConfig.sideLayout(key);
		if (s == null) {
			return;
		}
		try {
			String[] f = s.trim().split(" +");
			fx = Float.parseFloat(f[0]);
			fy = Float.parseFloat(f[1]);
			width = Float.parseFloat(f[2]);
			userH = Float.parseFloat(f[3]);
		} catch (RuntimeException e) {
			PhotoControls.LOGGER.warn("[Photo Mode] side window {}: saved layout not read: {}", key, s);
		}
	}

	private void writeLayout() {
		boolean def = fx < 0.0f && fy < 0.0f && width == defaultWidth && userH < 0.0f;
		JbsConfig.setSideLayout(key, def ? null
				: String.format(java.util.Locale.ROOT, "%.4f %.4f %.1f %.1f", fx, fy, width, userH));
	}

	/** Test hook: the saved layout text and the place as drawn. */
	public String testLayout() {
		return JbsConfig.sideLayout(key) + " | drawn at " + Math.round(x0) + "," + Math.round(y0) + " width "
				+ Math.round(x1 - x0);
	}

	/** Test hook: forget the place in memory and read it again (as at the next game start). */
	public void testReload() {
		fx = -1.0f;
		fy = -1.0f;
		width = defaultWidth;
		userH = -1.0f;
		layoutRead = false;
	}

	/** Test hook: as a title drag / corner drag by the user. */
	public void testMoveResize(float nfx, float nfy, float nw, float nh) {
		fx = nfx;
		fy = nfy;
		width = nw;
		userH = nh;
		writeLayout();
	}

	public SideWindow(String key, float defaultWidth, float labelCol) {
		this.key = key;
		this.defaultWidth = defaultWidth;
		this.labelCol = labelCol;
		this.width = defaultWidth;
	}

	/** Right end of the values as drawn (left of the scroll bar when there is one): clicks go by the same. */
	private float valueRight;

	public boolean busy() {
		return dragLabel != null || moving || resizing;
	}

	public boolean contains(float mx, float my) {
		return (mx >= x0 && mx < x1 && my >= y0 && my < y1) || inDrop(mx, my);
	}

	private boolean inDrop(float mx, float my) {
		return dropLabel != null && drop != null && mx >= drop[0] && mx < drop[2] && my >= drop[1] && my < drop[3];
	}

	/** The label of the row under the pointer, or null. */
	public String rowUnder(float mx, float my) {
		if (mx < x0 || mx > x1) {
			return null;
		}
		for (int i = 0; i < rows.size() && i < rowY.size(); i++) {
			float[] ry = rowY.get(i);
			if (my >= ry[0] && my < ry[1]) {
				return rows.get(i).label;
			}
		}
		return null;
	}

	public float[] rowCentre(String label) {
		for (int i = 0; i < rows.size(); i++) {
			if (rows.get(i).label.equalsIgnoreCase(label)) {
				float[] ry = rowY.get(i);
				return new float[] {(x0 + labelCol + x1 - 10.0f) * 0.5f, (ry[0] + ry[1]) * 0.5f, x0 + labelCol,
						x1 - 10.0f};
			}
		}
		return null;
	}

	private static float clamp01(float v) {
		return Math.max(0.0f, Math.min(1.0f, v));
	}

	private float rowH(Row r) {
		return r.kind == HEADING ? 23.0f : r.kind == CUSTOM ? r.height : 17.0f;
	}

	// ------------------------------------------------------------------ drawing

	/** panelTop = top of the bottom strip, in units. */
	public void draw(GuiGraphicsExtractor gr, String title, boolean bulb, List<Row> newRows, String footer,
			int footerColor, float mx, float my, float panelTop) {
		rows.clear();
		rows.addAll(newRows);
		if (!layoutRead) {
			readLayout();
		}
		float sw = Ui.w();
		float sh = Ui.h();
		width = Math.max(200.0f, Math.min(sw - 8.0f, width));
		x0 = fx < 0.0f ? sw - 14.0f - width : fx * sw;
		y0 = fy < 0.0f ? Math.max(10.0f, 0.08f * sh) : fy * sh;
		x0 = Math.max(0.0f, Math.min(sw - width, x0));
		y0 = Math.max(0.0f, Math.min(sh - 26.0f, y0));
		x1 = x0 + width;
		float titleH = 26.0f;
		contentH = 0.0f;
		for (Row r : rows) {
			contentH += rowH(r);
		}
		float limit = y0 < panelTop ? panelTop - 22.0f : sh - 8.0f;
		rowsTop = y0 + titleH;
		float avail = Math.max(34.0f, limit - rowsTop);
		if (userH > 0.0f) {
			avail = Math.max(34.0f, Math.min(userH, sh - 8.0f - rowsTop));
			userH = avail;
		}
		boolean scrolls = contentH > avail;
		rowsBottom = folded ? rowsTop : rowsTop + (userH > 0.0f ? avail : Math.min(contentH, avail));
		y1 = folded ? y0 + titleH : rowsBottom + 6.0f;
		scroll = scrolls ? Math.max(0.0f, Math.min(contentH - avail, scroll)) : 0.0f;

		// body: a 5-point shape with the top-right corner cut by 12
		float cut = 12.0f;
		Ui.fill(gr, x0, y0 + cut, x1, y1, WIN_BG);
		Ui.fill(gr, x0, y0, x1 - cut, y0 + cut, WIN_BG);
		Ui.tri(gr, x1 - cut, y0, x1, y0 + cut, x1 - cut, y0 + cut, WIN_BG);
		int edge = 0x78FFE24D;
		float px = Math.max(Ui.px(), 0.5f);
		Ui.fill(gr, x0, y0, x1 - cut, y0 + px, edge);
		Ui.line(gr, x1 - cut, y0, x1, y0 + cut, px, edge);
		Ui.fill(gr, x1 - px, y0 + cut, x1, y1, edge);
		Ui.fill(gr, x0, y1 - px, x1, y1, edge);
		Ui.fill(gr, x0, y0, x0 + px, y1, edge);
		Ui.fill(gr, x0 + 8.0f, y0 + titleH - 2.0f, x1 - 8.0f, y0 + titleH - 2.0f + px, 0x22FFFFFF);

		float fs = Ui.TEXT;
		float tx = x0 + 10.0f;
		if (bulb) {
			Ui.ring(gr, x0 + 13.0f, y0 + 11.0f, 4.5f, 1.2f, ACCENT);
			Ui.fill(gr, x0 + 11.0f, y0 + 17.0f, x0 + 15.0f, y0 + 18.2f, ACCENT);
			tx = x0 + 24.0f;
		}
		Ui.text(gr, title, tx, y0 + 4.0f, fs * 1.35f, ACCENT, false);
		if (plus) {
			plusX0 = tx + Ui.textW(title, fs * 1.35f) + 8.0f;
			plusX1 = plusX0 + 14.0f;
			boolean hot = plusEnabled && mx >= plusX0 && mx < plusX1 && my >= y0 + 5.0f && my < y0 + 19.0f;
			int pc = !plusEnabled ? DIM : hot ? ACCENT : LABEL;
			Ui.frame(gr, plusX0, y0 + 5.0f, plusX1, y0 + 19.0f, 1.0f, pc);
			Ui.fill(gr, plusX0 + 3.5f, y0 + 11.4f, plusX1 - 3.5f, y0 + 12.6f, pc);
			Ui.fill(gr, plusX0 + 6.4f, y0 + 8.5f, plusX0 + 7.6f, y0 + 15.5f, pc);
		}
		String back = backText;
		float bw = Ui.textW(back, fs * 0.92f);
		backX1 = x1 - 18.0f;
		backX0 = backX1 - bw;
		boolean backHot = mx >= backX0 - 3.0f && mx < backX1 + 3.0f && my >= y0 && my < y0 + titleH;
		Ui.text(gr, back, backX0, y0 + 7.0f, fs * 0.92f, backHot ? ACCENT : DIM, false);
		foldX1 = backX0 - 6.0f;
		foldX0 = foldX1 - 18.0f;
		boolean foldHot = mx >= foldX0 && mx < foldX1 && my >= y0 && my < y0 + titleH;
		int fc = foldHot ? ACCENT : DIM;
		if (folded) {
			Ui.frame(gr, foldX0 + 4.5f, y0 + 8.0f, foldX0 + 13.5f, y0 + 17.0f, 1.0f, fc);
		} else {
			Ui.fill(gr, foldX0 + 4.5f, y0 + 12.0f, foldX0 + 13.5f, y0 + 13.5f, fc);
		}

		rowY.clear();
		if (folded) {
			for (int i = 0; i < rows.size(); i++) {
				rowY.add(new float[] {-1.0f, -1.0f});
			}
			drop = null;
			return;
		}
		float vx0 = x0 + labelCol;
		float vx1 = valueRight = x1 - (scrolls ? 16.0f : 10.0f);
		float y = rowsTop - scroll;
		Row dropRow = null;
		float dropRowY = 0.0f;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			float h = rowH(r);
			float ry0 = y;
			float ry1 = y + h;
			y = ry1;
			boolean vis = ry1 > rowsTop + 0.5f && ry0 < rowsBottom - 0.5f && ry0 >= rowsTop - 0.5f && ry1 <= rowsBottom + 0.5f;
			if (!vis && r.kind == CUSTOM && ry1 > rowsTop + 0.5f && ry0 < rowsBottom - 0.5f) {
				// a tall row (the tone curve) partly in view is drawn cut at the window's edge, not left out
				rowY.add(new float[] {ry0, ry1});
				Ui.scissor(gr, x0, rowsTop, x1, rowsBottom);
				r.paint.draw(gr, x0 + 10.0f, ry0, vx1, ry1, mx, my);
				gr.disableScissor();
				continue;
			}
			rowY.add(vis ? new float[] {ry0, ry1} : new float[] {-1.0f, -1.0f});
			if (!vis) {
				continue;
			}
			boolean hov = mx >= x0 && mx < x1 && my >= ry0 && my < ry1 && dropLabel == null && !moving;
			boolean drag = r.label.equals(dragLabel);
			boolean sel = i == selected;
			if (r.kind != HEADING && (hov || drag || sel)) {
				Ui.fill(gr, x0 + 1.0f, ry0, x1 - 1.0f, ry1, (hov && !drag) ? 0x22FFE24D : 0x14FFE24D);
			}
			if (sel) {
				Ui.fill(gr, x0 + 2.0f, ry0 + 1.0f, x0 + 4.0f, ry1 - 1.0f, ACCENT);
			}
			float ty = ry0 + (h - fs) * 0.5f - 0.5f;
			int lc = r.enabled ? LABEL : DIM;
			if (r.kind == HEADING) {
				float hx = x0 + 10.0f;
				if (r.folding) {
					if (r.open) {
						Ui.tri(gr, x0 + 10.0f, ty + 4.0f, x0 + 18.0f, ty + 4.0f, x0 + 14.0f, ty + 9.0f, ACCENT);
					} else {
						Ui.tri(gr, x0 + 11.0f, ty + 2.0f, x0 + 11.0f, ty + 10.0f, x0 + 16.0f, ty + 6.0f, ACCENT);
					}
					hx = x0 + 24.0f;
				}
				Ui.text(gr, r.text(), hx, ty + 2.0f, fs, ACCENT, false);
				Ui.fill(gr, x0 + 8.0f, ry1 - 2.0f, x1 - 8.0f, ry1 - 2.0f + px, 0x2DFFFFFF);
				continue;
			}
			if (r.kind == CUSTOM) {
				r.paint.draw(gr, x0 + 10.0f, ry0, vx1, ry1, mx, my);
				continue;
			}
			if (r.field) {   // the same bar as a searchable drop-down's
				float bx0 = x0 + 10.0f, bx1 = vx1;
				Ui.fill(gr, bx0, ry0 + 1.5f, bx1, ry1 - 1.5f, 0xFF24242C);
				Ui.frame(gr, bx0, ry0 + 1.5f, bx1, ry1 - 1.5f, px, hov ? ACCENT : 0x5AFFFFFF);
				String t = r.value;
				if (t.endsWith("_") && (System.currentTimeMillis() / 500) % 2 == 1) {
					t = t.substring(0, t.length() - 1);   // the caret blinks
				}
				Ui.text(gr, r.value.isEmpty() ? r.text() : t, bx0 + 5.0f, ty, fs, r.value.isEmpty() ? DIM : VALUE, false);
				continue;
			}
			float lw = Ui.textW(r.text(), fs);
			float maxL = labelCol - 14.0f;
			float lk = lw > maxL ? Math.max(0.7f, maxL / lw) : 1.0f;
			Ui.text(gr, r.text(), x0 + 10.0f, ty + fs * (1.0f - lk) * 0.6f, fs * lk, lc, false);
			float cy = (ry0 + ry1) * 0.5f;
			int vc = r.enabled ? VALUE : DIM;
			switch (r.kind) {
				case CHOICE -> {
					int ac = r.enabled ? (hov ? ACCENT : LABEL) : DIM;
					Ui.tri(gr, vx0 + 2.0f, cy, vx0 + 8.4f, cy - 4.0f, vx0 + 8.4f, cy + 4.0f, ac);
					Ui.tri(gr, vx1 - 2.0f, cy, vx1 - 8.4f, cy - 4.0f, vx1 - 8.4f, cy + 4.0f, ac);
					float cxm = (vx0 + vx1) * 0.5f;
					if (r.options != null && r.enabled) {
						Ui.frame(gr, vx0 + DROP_IN, ry0 + 2.0f, vx1 - DROP_IN, ry1 - 2.0f, px, 0x5AFFFFFF);
						Ui.tri(gr, vx1 - DROP_IN - 9.0f, cy - 1.5f, vx1 - DROP_IN - 3.0f, cy - 1.5f, vx1 - DROP_IN - 6.0f, cy + 2.5f, LABEL);
						if (r.label.equals(dropLabel)) {
							dropRow = r;
							dropRowY = ry1;
						}
					}
					if (r.options != null && r.enabled) {
						// inside the drop-down box, left of its arrow (James 2026-12-16: "Crossbow Charge", "Select a
						// joint", "Default" ran over the arrow)
						float bx0 = vx0 + DROP_IN + 3.0f, bx1 = vx1 - DROP_IN - 11.0f;
						Ui.textFit(gr, r.value, (bx0 + bx1) * 0.5f, ty, fs, Math.max(10.0f, bx1 - bx0), vc, false);
					} else {
						Ui.textFit(gr, r.value, cxm, ty, fs, vx1 - vx0 - 28.0f, vc, false);
					}
				}
				case SLIDER, HUE, SAT, TEMP -> {
					Ui.text(gr, r.value, vx0, ty, fs, vc, false);
					float nx = vx0 + 40.0f;
					if (r.kind == SLIDER) {
						Ui.fill(gr, nx, cy - 2.0f, vx1, cy + 2.0f, TRACK);
						if (r.enabled) {
							float kx = nx + (vx1 - nx) * r.t;
							Ui.fill(gr, nx, cy - 2.0f, kx, cy + 2.0f, ACCENT);
							Ui.disc(gr, kx, cy, 3.5f, VALUE);
						}
					} else {
						int n = 36;
						for (int s = 0; s < n; s++) {
							float a = s / (float) n;
							float b = (s + 1) / (float) n;
							int col = switch (r.kind) {
								case HUE -> hsv(a * 360.0f, 1.0f);
								case SAT -> mixRgb(0xFFFFFFFF, hsv(r.hue, 1.0f), a);
								default -> tempColor(1500.0f + 8500.0f * a);
							};
							if (!r.enabled) {
								col = (col & 0xFFFFFF) | 0x40000000;
							}
							Ui.fill(gr, nx + (vx1 - nx) * a, cy - 4.0f, nx + (vx1 - nx) * b + 0.05f, cy + 4.0f, col);
						}
						if (r.enabled) {
							float kx = nx + (vx1 - nx) * r.t;
							Ui.tri(gr, kx - 3.0f, cy - 7.5f, kx + 3.0f, cy - 7.5f, kx, cy - 4.0f, VALUE);
							Ui.tri(gr, kx - 3.0f, cy + 7.5f, kx + 3.0f, cy + 7.5f, kx, cy + 4.0f, VALUE);
						}
					}
				}
				case BUTTON -> {
					float w1 = Ui.textW(r.value, fs) + 20.0f;
					float bx0 = buttonX(r, vx0, vx1, fs);
					boolean h1 = hov && mx >= bx0 && mx < bx0 + w1 && r.enabled;
					Ui.frame(gr, bx0, ry0 + 1.5f, bx0 + w1, ry1 - 1.5f, px, r.enabled ? 0x5AFFFFFF : 0x30FFFFFF);
					Ui.text(gr, r.value, bx0 + 10.0f, ty, fs, !r.enabled ? DIM : (h1 ? ACCENT : VALUE), false);
					if (r.text2 != null) {
						float w2 = Ui.textW(r.text2, fs) + 20.0f;
						float cx0 = bx0 + w1 + 6.0f;
						boolean h2 = hov && mx >= cx0 && mx < cx0 + w2 && r.enabled;
						Ui.frame(gr, cx0, ry0 + 1.5f, cx0 + w2, ry1 - 1.5f, px, 0x5AFFFFFF);
						Ui.text(gr, r.text2, cx0 + 10.0f, ty, fs, h2 ? 0xFFFF6E6E : VALUE, false);
					}
				}
				case CHECK -> {
					float s = fs * 0.95f;
					float bx0 = vx0 + 6.0f;
					float by0 = cy - s * 0.5f;
					Ui.frame(gr, bx0, by0, bx0 + s, by0 + s, 1.5f, r.enabled ? LABEL : DIM);
					if (r.on) {
						Ui.fill(gr, bx0 + 2.5f, by0 + 2.5f, bx0 + s - 2.5f, by0 + s - 2.5f, ACCENT);
					}
					if (r.on && r.value != null && !r.value.isEmpty()) {
						Ui.text(gr, r.value, bx0 + s + 6.0f, ty, fs, vc, false);
					}
				}
				default -> {
				}
			}
		}
		if (scrolls) {
			float tx0 = x1 - 7.0f;
			Ui.fill(gr, tx0, rowsTop, tx0 + 3.0f, rowsBottom, TRACK);
			float th = avail * avail / contentH;
			float ty0 = rowsTop + (avail - th) * (scroll / Math.max(1.0f, contentH - avail));
			Ui.fill(gr, tx0, ty0, tx0 + 3.0f, ty0 + th, ACCENT);
		}
		// resize grip
		for (int i = 0; i < 3; i++) {
			float o = 4.0f + i * 3.5f;
			Ui.line(gr, x1 - o, y1 - 2.0f, x1 - 2.0f, y1 - o, px, 0x66FFFFFF);
		}
		if (footer != null && !footer.isEmpty()) {
			float fw = Ui.textW(footer, fs * 0.92f);
			if (footerBox) {
				float fk = fw + 20.0f > width ? Math.max(0.6f, (width - 20.0f) / fw) : 1.0f;
				Ui.fill(gr, x0, y1, x1, y1 + 17.0f, WIN_BG);
				Ui.text(gr, footer, x0 + 10.0f, y1 + 3.0f, fs * 0.92f * fk, LABEL, false);
			} else {
				float fk = fw > width ? Math.max(0.6f, width / fw) : 1.0f;
				Ui.text(gr, footer, x0 + 2.0f, y1 + 4.0f, fs * 0.92f * fk, footerColor, true);
			}
		}

		drop = null;
		if (dropRow != null) {
			String[] o = dropRow.options;
			boolean bar = dropRow.searchPinned >= 0;
			int[] view = bar ? viewOf(dropRow) : null;
			int total = view == null ? o.length : view.length;
			int n = Math.min(16, total);
			float bh = bar ? BAR : 0.0f;
			float dh = bh + n * 15.0f + 2.0f;
			float dy0 = dropRowY + dh > sh - 2.0f ? dropRowY - 17.0f - dh : dropRowY;
			dropScroll = Math.max(0, Math.min(total - n, dropScroll));
			drop = new float[] {x0 + 6.0f, dy0, x1 - 6.0f, dy0 + dh};
			Ui.fill(gr, drop[0], drop[1], drop[2], drop[3], 0xF8101014);
			Ui.frame(gr, drop[0], drop[1], drop[2], drop[3], px, ACCENT);
			if (bar) {
				float bx0 = drop[0] + 4.0f, by0 = dy0 + 3.0f, bx1 = drop[2] - 4.0f, by1 = dy0 + BAR - 1.0f;
				Ui.fill(gr, bx0, by0, bx1, by1, 0xFF24242C);
				Ui.frame(gr, bx0, by0, bx1, by1, px, 0x5AFFFFFF);
				if (dropQuery.isEmpty()) {
					Ui.text(gr, "Search", bx0 + 5.0f, by0 + 0.5f, fs, DIM, false);
				} else {
					Ui.text(gr, dropQuery + ((System.currentTimeMillis() / 500) % 2 == 0 ? "_" : ""), bx0 + 5.0f, by0 + 0.5f, fs, VALUE, false);
				}
			}
			for (int i = 0; i < n; i++) {
				int oi = view == null ? dropScroll + i : view[dropScroll + i];
				float iy = dy0 + 1.0f + bh + i * 15.0f;
				boolean head = o[oi].startsWith("--- ");
				boolean hv = !head && mx >= drop[0] && mx < drop[2] && my >= iy && my < iy + 15.0f;
				if (hv) {
					Ui.fill(gr, drop[0] + 1.0f, iy, drop[2] - 1.0f, iy + 15.0f, 0x28FFE24D);
				}
				String txt = head ? o[oi].substring(4) : o[oi];
				Ui.text(gr, txt, drop[0] + 8.0f, iy + 1.5f, fs, head || oi == dropRow.index ? ACCENT : VALUE, false);
				if (head) {
					Ui.fill(gr, drop[0] + 8.0f, iy + 14.0f, drop[2] - 8.0f, iy + 14.0f + px, 0x50FFE24D);
				}
			}
		} else {
			dropLabel = null;
		}
	}

	// ------------------------------------------------------------------ input

	private int rowAt(float mx, float my) {
		if (folded || mx < x0 || mx >= x1 || my < rowsTop || my >= rowsBottom) {
			return -1;
		}
		for (int i = 0; i < rowY.size() && i < rows.size(); i++) {
			float[] ry = rowY.get(i);
			if (ry[0] >= 0.0f && my >= ry[0] && my < ry[1]) {
				return i;
			}
		}
		return -1;
	}

	/** @return 1 = handled, 2 = "back to Camera" clicked, 0 = not on the window. */
	public int click(float mx, float my, int button, boolean shift) {
		if (dropLabel != null) {
			boolean in = inDrop(mx, my);
			Row dr = null;
			for (Row r : rows) {
				if (r.label.equals(dropLabel)) {
					dr = r;
				}
			}
			String was = dropLabel;
			dropLabel = null;
			if (in && button == 0 && dr != null && dr.pick != null) {
				boolean bar = dr.searchPinned >= 0;
				if (bar && my < drop[1] + 1.0f + BAR) {
					dropLabel = was;   // a click on the search bar keeps the list open
					return 1;
				}
				int li = dropScroll + (int) ((my - drop[1] - 1.0f - (bar ? BAR : 0.0f)) / 15.0f);
				int[] view = bar ? viewOf(dr) : null;
				int oi = view == null ? li : li >= 0 && li < view.length ? view[li] : -1;
				if (oi >= 0 && oi < dr.options.length && !dr.options[oi].startsWith("--- ")) {
					dr.pick.accept(oi);
					PanelSounds.dialTick(0.5f);
				}
				return 1;
			}
			if (in) {
				return 1;
			}
			int ri = rowAt(mx, my);
			if (ri >= 0 && rows.get(ri).label.equals(was)) {
				return 1;   // a click on the same row only closes its list
			}
		}
		if (mx < x0 || mx >= x1 || my < y0 || my >= y1) {
			return 0;
		}
		long now = System.currentTimeMillis();
		if (my < y0 + 26.0f) {
			if (button != 0) {
				return 1;
			}
			if (mx >= backX0 - 3.0f && mx < backX1 + 3.0f) {
				return 2;
			}
			if (mx >= foldX0 && mx < foldX1) {
				folded = !folded;
				return 1;
			}
			if (plus && mx >= plusX0 - 2.0f && mx < plusX1 + 2.0f) {
				return 3;
			}
			if (lastClickLabel.equals("@title") && now - lastClickMs < 500) {
				fx = -1.0f;
				fy = -1.0f;
				width = defaultWidth;
				userH = -1.0f;
				lastClickLabel = "";
				writeLayout();
				return 1;
			}
			lastClickLabel = "@title";
			lastClickMs = now;
			moving = true;
			moveDx = mx - x0;
			moveDy = my - y0;
			return 1;
		}
		if (button == 0 && mx >= x1 - 13.0f && my >= y1 - 13.0f) {
			resizing = true;
			return 1;
		}
		int ri = rowAt(mx, my);
		if (ri < 0) {
			return 1;
		}
		Row r = rows.get(ri);
		selected = -1;
		if (!r.enabled) {
			return 1;
		}
		float vx0 = x0 + labelCol;
		float vx1 = valueRight;
		if (button == 2) {
			if (r.reset != null) {
				r.reset.run();
				PanelSounds.resetClick();
			} else if (r.set != null && (r.kind == SLIDER || r.kind == HUE || r.kind == SAT || r.kind == TEMP)) {
				r.set.accept(r.def);   // a slider with no own reset goes back to its default, as a double-click does
				PanelSounds.resetClick();
			} else if (r.kind == CUSTOM && r.mouse != null) {
				float[] ry = rowY.get(ri);
				r.mouse.at(3, mx, my, x0 + 10.0f, ry[0], vx1, ry[1]);   // the same as a double-click (tone curve ...)
				PanelSounds.resetClick();
			}
			return 1;
		}
		if (button != 0) {
			return 1;
		}
		boolean dbl = r.label.equals(lastClickLabel) && now - lastClickMs < 500 && Math.abs(mx - lastClickX) < 8.0f
				&& Math.abs(my - lastClickY) < 8.0f;
		lastClickLabel = r.label;
		lastClickMs = now;
		lastClickX = mx;
		lastClickY = my;
		switch (r.kind) {
			case CHOICE -> {
				if (dbl && mx < vx0 && r.reset != null) {
					r.reset.run();
				} else if (mx < vx0 + (r.options != null ? DROP_IN : 30.0f) && mx >= vx0 - 4.0f) {
					r.step.accept(-1);
				} else if (mx >= vx1 - (r.options != null ? DROP_IN : 30.0f)) {
					r.step.accept(1);
				} else if (mx >= vx0 && r.options != null) {
					dropLabel = r.label;
					dropScroll = Math.max(0, r.index - 8);
					dropQuery = "";
					typingWin = r.searchPinned >= 0 ? this : null;
				} else if (mx >= vx0) {
					r.step.accept(1);
				}
				PanelSounds.dialTick(0.5f);
			}
			case SLIDER, HUE, SAT, TEMP -> {
				float nx = vx0 + 40.0f;
				if (dbl) {
					if (r.reset != null) {
						r.reset.run();
					} else {
						r.set.accept(r.def);
					}
					lastClickLabel = "";
				} else if (mx >= nx - 4.0f) {
					dragLabel = r.label;
					dragRelative = shift;
					dragT = r.t;
					dragLastX = mx;
					if (!shift) {
						r.set.accept(clamp01((mx - nx) / Math.max(1.0f, vx1 - nx)));
					}
				}
			}
			case BUTTON -> {
				float w1 = Ui.textW(r.value, Ui.TEXT) + 20.0f;
				float bx = buttonX(r, vx0, vx1, Ui.TEXT);
				if (r.field) {
					r.press.run();
				} else if (r.text2 != null && mx >= bx + w1 + 3.0f) {
					r.press2.run();
				} else if (mx >= bx - 4.0f) {
					r.press.run();
					heldUp = r.letGo;
				}
				PanelSounds.dialTick(0.5f);
			}
			case CHECK -> {
				r.press.run();
				PanelSounds.dialTick(0.5f);
			}
			case HEADING -> {
				if (r.folding && r.press != null) {
					r.press.run();
				}
			}
			case CUSTOM -> {
				if (r.mouse != null) {
					float[] ry = rowY.get(ri);
					dragLabel = r.label;
					r.mouse.at(dbl ? 3 : 0, mx, my, x0 + 10.0f, ry[0], vx1, ry[1]);
					if (dbl) {
						lastClickLabel = "";
					}
				}
			}
			default -> {
			}
		}
		return 1;
	}

	public void drag(float mx, float my, boolean shift) {
		if (moving) {
			fx = (mx - moveDx) / Ui.w();
			fy = (my - moveDy) / Ui.h();
			fx = Math.max(0.0f, fx);
			fy = Math.max(0.0f, fy);
			return;
		}
		if (resizing) {
			width = Math.max(200.0f, Math.min(Ui.w() - 8.0f, mx - x0));
			userH = Math.max(34.0f, my - 6.0f - rowsTop);   // the corner follows the mouse both ways
			return;
		}
		if (dragLabel == null) {
			return;
		}
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			if (r.label.equals(dragLabel) && r.kind == CUSTOM && r.mouse != null) {
				float[] ry = rowY.get(i);
				r.mouse.at(1, mx, my, x0 + 10.0f, ry[0], x1 - 10.0f, ry[1]);
			}
			if (r.label.equals(dragLabel) && r.set != null && r.enabled) {
				float nx = x0 + labelCol + 40.0f;
				float vx1 = valueRight;
				if (shift && !dragRelative) {
					dragRelative = true;
					dragT = r.t;
				}
				if (dragRelative) {
					dragT = clamp01(dragT + (mx - dragLastX) / Math.max(1.0f, vx1 - nx) * (shift ? 0.12f : 1.0f));
					r.set.accept(dragT);
				} else {
					r.set.accept(clamp01((mx - nx) / Math.max(1.0f, vx1 - nx)));
				}
				dragLastX = mx;
			}
		}
	}

	/** @return true if a drag ended (one undo step). */
	private Runnable heldUp;

	public boolean release() {
		if (heldUp != null) {
			Runnable up = heldUp;
			heldUp = null;
			up.run();
		}
		boolean was = dragLabel != null;
		for (Row r : rows) {
			if (was && r.label.equals(dragLabel) && r.kind == CUSTOM && r.mouse != null) {
				r.mouse.at(2, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
			}
		}
		dragLabel = null;
		if (moving || resizing) {
			writeLayout();
		}
		moving = false;
		resizing = false;
		return was;
	}

	public boolean wheel(float mx, float my, int dir, boolean shift) {
		if (dropLabel != null && inDrop(mx, my)) {
			dropScroll -= dir * 3;
			return true;
		}
		if (mx < x0 || mx >= x1 || my < y0 || my >= y1 || folded) {
			return false;
		}
		float avail = rowsBottom - rowsTop;
		boolean scrolls = contentH > avail + 0.5f;
		int ri = rowAt(mx, my);
		if (scrolls && !shift) {
			scroll -= dir * 51.0f;
			return true;
		}
		if (ri >= 0) {
			stepRow(rows.get(ri), dir, shift);
		}
		return true;
	}

	private void stepRow(Row r, int dir, boolean shift) {
		if (!r.enabled) {
			return;
		}
		switch (r.kind) {
			case CHOICE -> r.step.accept(dir);
			case SLIDER, HUE, SAT, TEMP -> r.set.accept(clamp01(r.t + dir * Math.max(r.grid, shift ? 0.002f : 0.01f)));
			case CHECK -> r.press.run();
			default -> {
				return;
			}
		}
		PanelSounds.dialTick(dir > 0 ? 0.72f : 0.28f);
	}

	/** Up / Down / Left / Right / Enter: dir codes 0 up, 1 down, 2 left, 3 right, 4 enter. */
	public void key(int code) {
		if (rows.isEmpty() || folded) {
			return;
		}
		if (code == 0 || code == 1) {
			int n = rows.size();
			int s = selected;
			for (int i = 0; i < n; i++) {
				s = ((s < 0 ? (code == 1 ? -1 : 0) : s) + (code == 1 ? 1 : -1) + n) % n;
				if (rows.get(s).kind != HEADING) {
					break;
				}
			}
			selected = s;
			float[] ry = selected < rowY.size() ? rowY.get(selected) : null;
			if (ry != null && ry[0] < 0.0f) {
				float y = 0.0f;
				for (int i = 0; i < selected; i++) {
					y += rowH(rows.get(i));
				}
				scroll = Math.max(0.0f, y - (rowsBottom - rowsTop) * 0.5f);
			}
			return;
		}
		if (selected < 0 || selected >= rows.size()) {
			return;
		}
		Row r = rows.get(selected);
		if (code == 2 || code == 3) {
			stepRow(r, code == 3 ? 1 : -1, false);
		} else if (code == 4 && r.enabled && (r.kind == BUTTON || r.kind == CHECK) && r.press != null) {
			r.press.run();
		}
	}

	public void closeLists() {
		dropLabel = null;
	}

	// ---- the search bar of a drop-down (James 2026-12-18: typing in the open list narrows it; scrolling still works)

	/** A drop-down with a search bar is open: typed keys belong to it. */
	public static boolean typingInList() {
		return typingWin != null && typingWin.dropLabel != null;
	}

	public static SideWindow typingWindow() {
		return typingInList() ? typingWin : null;
	}

	/** The options to show for {@code r}'s open list: the first {@code searchPinned} always, then those whose name holds the
	 *  typed text. Cached for the same options array and text (the owner keeps its array between frames). */
	private int[] viewOf(Row r) {
		String q = dropQuery.toLowerCase(java.util.Locale.ROOT);
		if (q.isEmpty()) {
			return null;
		}
		if (viewOpts != r.options) {
			viewOpts = r.options;
			viewLower = new String[r.options.length];
			for (int i = 0; i < viewLower.length; i++) {
				viewLower[i] = r.options[i].toLowerCase(java.util.Locale.ROOT);
			}
			viewQ = null;
		}
		if (!q.equals(viewQ)) {
			viewQ = q;
			int[] tmp = new int[viewLower.length];
			int n = 0;
			for (int i = 0; i < viewLower.length; i++) {
				if (i < r.searchPinned || viewLower[i].contains(q)) {
					tmp[n++] = i;
				}
			}
			dropView = java.util.Arrays.copyOf(tmp, n);
		}
		return dropView;
	}

	private Row dropRowNow() {
		for (Row r : rows) {
			if (r.label.equals(dropLabel)) {
				return r;
			}
		}
		return null;
	}

	public void listChar(int c) {
		if (dropQuery.length() < 24 && c >= 32 && c != 127) {
			dropQuery += (char) c;
			dropScroll = 0;
		}
	}

	/** Backspace edits the text, Esc closes the list, Enter picks the first match (or closes when nothing is typed). */
	public void listKey(boolean esc, boolean backspace, boolean enter) {
		if (esc) {
			dropLabel = null;
		} else if (backspace) {
			dropQuery = dropQuery.substring(0, Math.max(0, dropQuery.length() - 1));
			dropScroll = 0;
		} else if (enter) {
			Row r = dropRowNow();
			int[] v = r == null ? null : viewOf(r);
			if (r != null && r.pick != null && v != null && v.length > r.searchPinned) {
				r.pick.accept(v[r.searchPinned]);
				PanelSounds.dialTick(0.5f);
			}
			dropLabel = null;
		}
	}

	/** Test: open the list of row {@code label} with text {@code q} typed (as if the player had typed it). */
	public void testOpenList(String label, String q) {
		dropLabel = label;
		dropScroll = 0;
		dropQuery = "";
		Row r = dropRowNow();
		typingWin = r != null && r.searchPinned >= 0 ? this : null;
		for (int i = 0; i < q.length(); i++) {
			listChar(q.charAt(i));
		}
	}

	/** Test: how many options the open list shows (pinned ones included), or -1 when none is open. */
	public int testListCount() {
		Row r = dropRowNow();
		if (r == null) {
			return -1;
		}
		int[] v = r.searchPinned >= 0 ? viewOf(r) : null;
		return v == null ? r.options.length : v.length;
	}

	public void testListKey(boolean esc, boolean backspace, boolean enter) {
		listKey(esc, backspace, enter);
	}

	public boolean listOpen() {
		return dropLabel != null;
	}

	// ------------------------------------------------------------------ colours

	static int hsv(float hueDeg, float sat) {
		float h = ((hueDeg % 360.0f) + 360.0f) % 360.0f / 60.0f;
		float x = 1.0f - Math.abs(h % 2.0f - 1.0f);
		float r, g, b;
		switch ((int) h) {
			case 0 -> { r = 1; g = x; b = 0; }
			case 1 -> { r = x; g = 1; b = 0; }
			case 2 -> { r = 0; g = 1; b = x; }
			case 3 -> { r = 0; g = x; b = 1; }
			case 4 -> { r = x; g = 0; b = 1; }
			default -> { r = 1; g = 0; b = x; }
		}
		r = 1.0f - sat + sat * r;
		g = 1.0f - sat + sat * g;
		b = 1.0f - sat + sat * b;
		return 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
	}

	static int mixRgb(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
		int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
		int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return 0xFF000000 | (r << 16) | (g << 8) | bl;
	}

	/** The temperature bar's stops (spec 6.1): 1500, 3000, 5600, 10000 K. */
	static int tempColor(float kelvin) {
		float[] ks = {1500, 3000, 5600, 10000};
		int[] cs = {0xFFFF7814, 0xFFFFBE78, 0xFFFFF5EB, 0xFFBED2FF};
		for (int i = 0; i < 3; i++) {
			if (kelvin <= ks[i + 1]) {
				return mixRgb(cs[i], cs[i + 1], clamp01((kelvin - ks[i]) / (ks[i + 1] - ks[i])));
			}
		}
		return cs[3];
	}

	public static String fmt(String f, Object... a) {
		return String.format(Locale.ROOT, f, a);
	}
}
