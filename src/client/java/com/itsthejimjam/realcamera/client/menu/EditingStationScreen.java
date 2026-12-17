package com.itsthejimjam.realcamera.client.menu;

import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.card.CardPayloads;
import com.itsthejimjam.realcamera.card.MemoryCard;
import com.itsthejimjam.realcamera.client.PhotoCapture;
import com.itsthejimjam.realcamera.client.print.CardFiles;
import com.itsthejimjam.realcamera.client.print.PhotoEdit;
import com.itsthejimjam.realcamera.client.print.PhotoImages;
import com.itsthejimjam.realcamera.menu.EditingStationMenu;
import com.itsthejimjam.realcamera.print.Print;
import com.itsthejimjam.realcamera.print.PrintPayloads;
import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The editing station: the photos of the memory card in it on the left; the picked one, its print size and what that costs on the right. */
public class EditingStationScreen extends AbstractContainerScreen<EditingStationMenu> {

	private static final int BORDER = 0xFF000000, PANEL = 0xF01C1C1C, SLOT_EDGE = 0xFF555555, SLOT_BG = 0xFF2A2A2A;
	private static final int TEXT = 0xFFE0E0E0, LABEL = 0xFF9A9A9A, SHORT = 0xFFE06C5A, PICKED = 0xFFFFC94D, HOVER = 0xFF8A8A8A;

	private static final int COLS = 4, ROWS = 4, CELL_W = 40, CELL_H = 27, GAP = 3;
	private static final int GRID_X = 8, GRID_Y = 18;
	private static final int SIDE = EditingStationMenu.SIDE_X, SIDE_W = 106;
	private static final int PREVIEW_H = 68;
	private static final int SIZES_Y = 90, SIZE_W = 25, BUTTON_H = 14;
	private static final int ACTION_Y = 131, ACTION_W = 52, PRINT_X = SIDE + SIDE_W - ACTION_W;
	private static final int CARD_X = SIDE + 4, CARD_Y = EditingStationMenu.INV_Y + 36, REMOVE_Y = CARD_Y + 22;
	private static final int SAVE_W = 64, DELETE_W = 40, DELETE_X = SIDE + SIDE_W - DELETE_W;
	private static final int SAID_MS = 2500;
	private static final int FOLDER_Y = REMOVE_Y + BUTTON_H + 2, FOLDER_H = 9;
	private static final String[] SIZE_NAMES = {"S", "M", "L", "XL"};
	/** Long edge in pixels of a print, for every block it is long. */
	private static final int PIXELS_PER_BLOCK = 384;
	private static final int THUMB_EDGE = 320, THUMBS_KEPT = 64;

	/** One at a time and off the game's threads: reading a large photo takes a moment. */
	static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "RDC photo reader");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private static final class Thumb {
		Identifier texture;
		int w, h;             // of the picture as saved
		boolean failed;
	}

	private final List<File> photos = new ArrayList<>();
	/** Per photo what to show of it: its edited picture when it has one. */
	private final Map<File, File> shown = new java.util.HashMap<>();
	private final Map<File, Thumb> thumbs = new LinkedHashMap<>(32, 0.75f, true);
	private static int nextThumb;
	private File picked;
	private int topRow;
	private int size = 2;
	private boolean busy;
	private boolean closed;
	/** What the list was made from: the card's photo names; {@code NOTHING} = no card to read. */
	private List<String> listed = NOTHING;
	private static final List<String> NOTHING = new ArrayList<>();
	private boolean sureToRemove;
	/** What the Save to PC button says for a moment after it was pressed (a text key). */
	private String said = "";
	private long saidAt;

	public EditingStationScreen(EditingStationMenu menu, Inventory inv, Component title) {
		super(menu, inv, title, EditingStationMenu.W, EditingStationMenu.H);
		this.inventoryLabelY = EditingStationMenu.INV_Y - 11;
	}

	@Override
	protected void init() {
		super.init();
		refresh();
	}

	@Override
	public void added() {
		super.added();
		closed = false;        // back from the edit screen
		shown.clear();
	}

	@Override
	protected void containerTick() {
		super.containerTick();
		refresh();
	}

	/** List the photos again when the card in the station is another one or has other photos on it. */
	private void refresh() {
		ItemStack card = menu.card();
		List<String> now = MemoryCard.is(card) ? MemoryCard.photos(card) : NOTHING;
		if (now == listed || now != NOTHING && listed != NOTHING && now.equals(listed)) {
			return;
		}
		listed = now;
		photos.clear();
		sureToRemove = false;
		for (String name : now.reversed()) {
			photos.add(CardFiles.find(name));
		}
		if (picked == null || !photos.contains(picked)) {
			picked = photos.isEmpty() ? null : photos.getFirst();
		}
		topRow = Math.clamp(topRow, 0, Math.max(0, rows() - ROWS));
	}

	private boolean onCard() {
		return listed != NOTHING;
	}

	private void edit() {
		Thumb t = picked == null ? null : thumb(picked);
		if (t != null && t.w > 0 && !busy && picked.isFile()) {
			this.minecraft.gui.setScreen(new PhotoEditScreen(this, picked));
		}
	}

	/** Choose where Save to PC puts photos. */
	private void pickFolder() {
		if (!busy) {
			this.minecraft.gui.setScreen(new FolderPickScreen(this, PhotoCapture.saveDir(), PhotoCapture::setSaveDir));
		}
	}

	/** Copy the picked photo, as edited, to the player's photo folder. */
	private void saveToPc() {
		if (busy || picked == null || !picked.isFile()) {
			return;
		}
		busy = true;
		File photo = picked;
		READER.execute(() -> {
			String result;
			try {
				result = CardFiles.export(photo) ? "gui.realcamera.saved" : "gui.realcamera.saved_before";
			} catch (Exception e) {
				PhotoMode.LOGGER.error("[Photo Mode] could not save {} to the photo folder", photo.getName(), e);
				result = "gui.realcamera.save_failed";
			}
			String what = result;
			this.minecraft.execute(() -> {
				busy = false;
				said = what;
				saidAt = System.currentTimeMillis();
			});
		});
	}

	/** Delete the picked photo from the card, at the second press. A copy saved to the PC stays. */
	private void remove() {
		if (!onCard() || picked == null) {
			return;
		}
		if (sureToRemove) {
			ClientPlayNetworking.send(new CardPayloads.Remove(menu.containerId, picked.getName()));
			File photo = picked;
			READER.execute(() -> {
				try {
					CardFiles.delete(photo);
				} catch (Exception e) {
					PhotoMode.LOGGER.warn("[Photo Mode] could not delete {}", photo.getName(), e);
				}
			});
		}
		sureToRemove = !sureToRemove;
	}

	@Override
	public void removed() {
		super.removed();
		closed = true;
		thumbs.values().forEach(this::release);
		thumbs.clear();
	}

	private void release(Thumb t) {
		if (t.texture != null) {
			this.minecraft.getTextureManager().release(t.texture);
			t.texture = null;
		}
	}

	/** The small picture of a photo; asked for the first time it is drawn. */
	private Thumb thumb(File photo) {
		File file = shown.computeIfAbsent(photo, PhotoEdit::shown);
		Thumb known = thumbs.get(file);
		if (known != null) {
			return known;
		}
		Thumb t = new Thumb();
		thumbs.put(file, t);
		if (thumbs.size() > THUMBS_KEPT) {
			Iterator<Map.Entry<File, Thumb>> it = thumbs.entrySet().iterator();
			release(it.next().getValue());
			it.remove();
		}
		READER.execute(() -> {
			if (closed) {
				return;
			}
			if (!file.isFile()) {   // on the card, but its file is gone or on another PC
				this.minecraft.execute(() -> t.failed = true);
				return;
			}
			try {
				PhotoImages.Loaded loaded = PhotoImages.read(file, THUMB_EDGE);
				NativeImage[] mips = PhotoImages.mips(loaded.image());
				this.minecraft.execute(() -> {
					if (closed || thumbs.get(file) != t) {
						for (NativeImage level : mips) {
							level.close();
						}
						return;
					}
					Identifier id = PhotoMode.id("thumb/" + nextThumb++);
					this.minecraft.getTextureManager().register(id, new PhotoImages.PhotoTexture(id.toString(), mips));
					t.texture = id;
					t.w = loaded.fullW();
					t.h = loaded.fullH();
				});
			} catch (Exception e) {
				PhotoMode.LOGGER.warn("[Photo Mode] could not read {}", file.getName(), e);
				this.minecraft.execute(() -> t.failed = true);
			}
		});
		return t;
	}

	// ------------------------------------------------------------------ printing

	/** Pixels the picked photo would be printed with, or null while it is not read yet. */
	private int[] printPixels() {
		Thumb t = picked == null ? null : thumb(picked);
		return t == null || t.w == 0 ? null : PhotoImages.fit(t.w, t.h, PIXELS_PER_BLOCK * size);
	}

	private boolean canPrint() {
		int[] px = printPixels();
		return px != null && !busy && menu.outputFree() && (free() || menu.paper() >= Print.paperFor(px[0], px[1], size)
				&& menu.dye() >= Print.dyeFor(px[0], px[1], size));
	}

	private boolean free() {
		return this.minecraft.player != null && this.minecraft.player.hasInfiniteMaterials();
	}

	private void print() {
		if (!canPrint()) {
			return;
		}
		busy = true;
		File file = PhotoEdit.shown(picked);
		int wanted = size;
		READER.execute(() -> {
			byte[] jpeg = null;
			try {
				jpeg = PhotoImages.jpeg(PhotoImages.read(file, PIXELS_PER_BLOCK * wanted).image());
			} catch (Exception e) {
				PhotoMode.LOGGER.error("[Photo Mode] could not print {}", file.getName(), e);
			}
			byte[] ready = jpeg;
			this.minecraft.execute(() -> {
				busy = false;
				if (!closed && ready != null) {
					ClientPlayNetworking.send(new PrintPayloads.Make(menu.containerId, wanted, ready));
				}
			});
		});
	}

	// ------------------------------------------------------------------ input

	private int rows() {
		return (photos.size() + COLS - 1) / COLS;
	}

	private int photoAt(double mx, double my) {
		double x = mx - leftPos - GRID_X;
		double y = my - topPos - GRID_Y;
		int c = (int) Math.floor(x / (CELL_W + GAP));
		int r = (int) Math.floor(y / (CELL_H + GAP));
		if (c < 0 || c >= COLS || r < 0 || r >= ROWS || x - c * (CELL_W + GAP) >= CELL_W || y - r * (CELL_H + GAP) >= CELL_H) {
			return -1;
		}
		int i = (topRow + r) * COLS + c;
		return i < photos.size() ? i : -1;
	}

	private boolean over(double mx, double my, int x, int y, int w, int h) {
		return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			int i = photoAt(event.x(), event.y());
			if (i >= 0) {
				picked = photos.get(i);
				sureToRemove = false;
				return true;
			}
			for (int s = 1; s <= Print.MAX_SIZE; s++) {
				if (over(event.x(), event.y(), SIDE + (s - 1) * (SIZE_W + 2), SIZES_Y, SIZE_W, BUTTON_H)) {
					size = s;
					return true;
				}
			}
			if (over(event.x(), event.y(), PRINT_X, ACTION_Y, ACTION_W, BUTTON_H)) {
				print();
				return true;
			}
			if (over(event.x(), event.y(), SIDE, ACTION_Y, ACTION_W, BUTTON_H)) {
				edit();
				return true;
			}
			if (over(event.x(), event.y(), SIDE, FOLDER_Y, SIDE_W, FOLDER_H)) {
				pickFolder();
				return true;
			}
			if (over(event.x(), event.y(), SIDE, REMOVE_Y, SAVE_W, BUTTON_H)) {
				saveToPc();
				return true;
			}
			if (over(event.x(), event.y(), DELETE_X, REMOVE_Y, DELETE_W, BUTTON_H)) {
				remove();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (over(x, y, 0, 0, SIDE, EditingStationMenu.INV_Y - 12)) {
			topRow = Math.clamp(topRow - (int) Math.signum(scrollY), 0, Math.max(0, rows() - ROWS));
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	// ------------------------------------------------------------------ drawing

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
		g.text(this.font, this.title, 8, 6, TEXT, false);
		g.text(this.font, this.playerInventoryTitle, EditingStationMenu.INV_X, this.inventoryLabelY, LABEL, false);
		if (rows() > ROWS) {
			String page = (topRow + 1) + "-" + Math.min(rows(), topRow + ROWS) + " / " + rows();
			g.text(this.font, page, SIDE - 8 - this.font.width(page), 6, LABEL, false);
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractBackground(g, mx, my, partialTick);
		int x = leftPos;
		int y = topPos;
		g.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, BORDER);
		g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);

		int hover = photoAt(mx, my);
		for (int n = 0; n < ROWS * COLS; n++) {
			int i = topRow * COLS + n;
			int cx = x + GRID_X + n % COLS * (CELL_W + GAP);
			int cy = y + GRID_Y + n / COLS * (CELL_H + GAP);
			if (i >= photos.size()) {
				g.fill(cx, cy, cx + CELL_W, cy + CELL_H, 0xFF242424);
				continue;
			}
			File file = photos.get(i);
			if (file.equals(picked) || i == hover) {
				g.fill(cx - 1, cy - 1, cx + CELL_W + 1, cy + CELL_H + 1, file.equals(picked) ? PICKED : HOVER);
			}
			picture(g, thumb(file), cx, cy, CELL_W, CELL_H);
		}
		if (photos.isEmpty()) {
			g.textWithWordWrap(this.font, Component.translatable(listed == NOTHING ? "gui.realcamera.no_card"
					: "gui.realcamera.card_empty"), x + GRID_X + 8, y + GRID_Y + 48, 150, TEXT);
		}

		int sx = x + SIDE;
		if (picked != null) {
			picture(g, thumb(picked), sx, y + GRID_Y, SIDE_W, PREVIEW_H);
		} else {
			g.fill(sx, y + GRID_Y, sx + SIDE_W, y + GRID_Y + PREVIEW_H, SLOT_BG);
		}
		for (int s = 1; s <= Print.MAX_SIZE; s++) {
			button(g, SIDE + (s - 1) * (SIZE_W + 2), SIZES_Y, SIZE_W, SIZE_NAMES[s - 1], s == size, true, mx, my);
		}
		int[] px = printPixels();
		if (px != null) {
			int paper = Print.paperFor(px[0], px[1], size);
			int dye = Print.dyeFor(px[0], px[1], size);
			g.text(this.font, Component.translatable("item.realcamera.print.size", Print.blocksWide(px[0], px[1], size),
					Print.blocksHigh(px[0], px[1], size)), sx, y + 108, TEXT, false);
			Component p = Component.translatable("gui.realcamera.cost_paper", paper);
			g.text(this.font, p, sx, y + 119, free() || menu.paper() >= paper ? LABEL : SHORT, false);
			g.text(this.font, Component.translatable("gui.realcamera.cost_dye", dye), sx + this.font.width(p) + 8, y + 119,
					free() || menu.dye() >= dye ? LABEL : SHORT, false);
		}
		button(g, SIDE, ACTION_Y, ACTION_W, Component.translatable("gui.realcamera.edit").getString(), false, px != null && !busy, mx, my);
		button(g, PRINT_X, ACTION_Y, ACTION_W, Component.translatable(busy ? "gui.realcamera.printing" : "gui.realcamera.print").getString(),
				false, canPrint(), mx, my);
		slotBox(g, x + CARD_X, y + CARD_Y);
		ItemStack card = menu.card();
		g.text(this.font, Component.translatable("gui.realcamera.slot_card"), x + CARD_X + 22, y + CARD_Y, LABEL, false);
		if (MemoryCard.is(card)) {
			g.text(this.font, Component.literal(MemoryCard.photos(card).size() + " / " + MemoryCard.capacity(card)), x + CARD_X + 22,
					y + CARD_Y + 9, MemoryCard.room(card) == 0 ? SHORT : TEXT, false);
			button(g, SIDE, REMOVE_Y, SAVE_W, Component.translatable(System.currentTimeMillis() - saidAt < SAID_MS ? said
					: "gui.realcamera.save_pc").getString(), false, px != null && !busy, mx, my);
			button(g, DELETE_X, REMOVE_Y, DELETE_W, Component.translatable(sureToRemove ? "gui.realcamera.remove_sure" : "gui.realcamera.remove")
					.getString(), sureToRemove, picked != null, mx, my);
		}

		String to = Component.translatable("gui.realcamera.save_to").getString() + " ";
		g.text(this.font, to + FolderPickScreen.tail(this.font, PhotoCapture.saveDir().getAbsolutePath(), SIDE_W - this.font.width(to)),
				sx, y + FOLDER_Y, over(mx, my, SIDE, FOLDER_Y, SIDE_W, FOLDER_H) ? PICKED : LABEL, false);

		String[] names = {"gui.realcamera.slot_paper", "gui.realcamera.slot_dye", "gui.realcamera.slot_print"};
		for (int i = 0; i < names.length; i++) {
			int at = x + EditingStationMenu.SLOT_X[i];
			slotBox(g, at, y + EditingStationMenu.INV_Y);
			String name = Component.translatable(names[i]).getString();
			g.text(this.font, name, at + 8 - this.font.width(name) / 2, y + EditingStationMenu.INV_Y + 20, LABEL, false);
		}
		for (int r = 0; r < 3; r++) {
			for (int c = 0; c < 9; c++) {
				slotBox(g, x + EditingStationMenu.INV_X + c * 18, y + EditingStationMenu.INV_Y + r * 18);
			}
		}
		for (int c = 0; c < 9; c++) {
			slotBox(g, x + EditingStationMenu.INV_X + c * 18, y + EditingStationMenu.INV_Y + 58);
		}
	}

	/** A photo whole inside a box, in its own shape. */
	private void picture(GuiGraphicsExtractor g, Thumb t, int x, int y, int w, int h) {
		g.fill(x, y, x + w, y + h, 0xFF0E0E0E);
		if (t.texture == null) {
			String s = t.failed ? "?" : "...";
			g.text(this.font, s, x + (w - this.font.width(s)) / 2, y + h / 2 - 4, LABEL, false);
			return;
		}
		float fit = Math.min((float) w / t.w, (float) h / t.h);
		int pw = Math.max(1, Math.round(t.w * fit));
		int ph = Math.max(1, Math.round(t.h * fit));
		int px = x + (w - pw) / 2;
		int py = y + (h - ph) / 2;
		g.blit(t.texture, px, py, px + pw, py + ph, 0, 1, 0, 1);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, boolean enabled, int mx, int my) {
		boolean hover = enabled && over(mx, my, x, y, w, BUTTON_H);
		g.fill(leftPos + x, topPos + y, leftPos + x + w, topPos + y + BUTTON_H, on ? PICKED : hover ? 0xFF4A4A4A : 0xFF343434);
		g.text(this.font, label, leftPos + x + (w - this.font.width(label)) / 2, topPos + y + 3,
				on ? 0xFF1C1C1C : enabled ? TEXT : 0xFF6A6A6A, false);
	}

	private static void slotBox(GuiGraphicsExtractor g, int sx, int sy) {
		g.fill(sx - 1, sy - 1, sx + 17, sy + 17, SLOT_EDGE);
		g.fill(sx, sy, sx + 16, sy + 16, SLOT_BG);
	}

	// ------------------------------------------------------------------ for the game test

	/** Photos listed, or -1 while the picked one is still being read. */
	public int testReady() {
		return printPixels() == null ? -1 : photos.size();
	}

	public void testEdit() {
		edit();
	}

	public void testPickFolder() {
		pickFolder();
	}

	public void testSave() {
		saveToPc();
	}

	/** Press Delete twice. */
	public void testRemove() {
		remove();
		remove();
	}

	/** Pick the newest photo with this in its name. */
	public void testPick(String part) {
		photos.stream().filter(f -> f.getName().contains(part)).findFirst().ifPresent(f -> picked = f);
	}

	/** Press Print with this size; false when the button is off. */
	public boolean testPrint(int wanted) {
		size = wanted;
		boolean can = canPrint();
		print();
		return can;
	}
}
