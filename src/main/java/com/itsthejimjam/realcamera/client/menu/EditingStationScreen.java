package com.itsthejimjam.realcamera.client.menu;

import com.itsthejimjam.realcamera.client.Input;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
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

	// The look of the game's own menus (James 2026-12-18): its slot and button pictures on a panel in its inventory screens'
	// colours (those screens are one picture each, so the panel is drawn here).
	private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
	private static final Identifier BUTTON_HOT = Identifier.withDefaultNamespace("widget/button_highlighted");
	private static final Identifier BUTTON_OFF = Identifier.withDefaultNamespace("widget/button_disabled");
	/** The game's own label colour on its grey panels. */
	private static final int TEXT = 0xFF404040, LABEL = 0xFF404040, SHORT = 0xFFB02E26, PICKED = 0xFFFFFFFF, HOVER = 0xFF555555;
	private static final int WELL = 0xFF8B8B8B, PHOTO_BG = 0xFF202020;

	private static final int COLS = 4, ROWS = 4, CELL_W = 40, CELL_H = 27, GAP = 3;
	private static final int GRID_X = 8, GRID_Y = 18;
	private static final int SIDE = EditingStationMenu.SIDE_X, SIDE_W = 106;
	private static final int PREVIEW_H = 68;
	private static final int SIZES_Y = 90, SIZE_W = 25, BUTTON_H = 14;
	private static final int ACTION_Y = 131, ACTION_W = 52, PRINT_X = SIDE + SIDE_W - ACTION_W;
	private static final int CARD_X = SIDE + 4, CARD_Y = EditingStationMenu.INV_Y + 36, REMOVE_Y = CARD_Y + 22;
	private static final int FORMAT_W = 44, FORMAT_X = SIDE + SIDE_W - FORMAT_W, FORMAT_Y = CARD_Y + 1;
	private static final int SAVE_W = 64, DELETE_W = 40, DELETE_X = SIDE + SIDE_W - DELETE_W;
	private static final int SAID_MS = 2500;
	/** Open Folder (the card photos of this world), between the photos and the inventory. */
	private static final int OPEN_W = 68, OPEN_X = SIDE - 9 - OPEN_W, OPEN_Y = EditingStationMenu.INV_Y - 13, OPEN_H = 11;
	private static final int FOLDER_Y = REMOVE_Y + BUTTON_H + 2, FOLDER_H = 9;
	private static final String[] SIZE_NAMES = {"S", "M", "L", "XL"};
	/** Long edge in pixels of a print, for every block it is long. */
	private static final int PIXELS_PER_BLOCK = 384;

	/** One at a time and off the game's threads: reading a large photo takes a moment. */
	static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "RDC photo reader");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private final List<File> photos = new ArrayList<>();
	private final PhotoThumbs thumbs = new PhotoThumbs();
	private File picked;
	private int topRow;
	private int size = 2;
	private boolean busy;
	private boolean closed;
	/** What the list was made from: the card's photo names; {@code NOTHING} = no card to read. */
	private List<String> listed = NOTHING;
	private static final List<String> NOTHING = new ArrayList<>();
	private final FolderSize folderSize = new FolderSize();
	private boolean sureToRemove;
	private boolean sureToFormat;
	/** What the Save to PC button says for a moment after it was pressed (a text key). */
	private String said = "";
	private long saidAt;

	public EditingStationScreen(EditingStationMenu menu, Inventory inv, Component title) {
		//? if >=26.1 {
		super(menu, inv, title, EditingStationMenu.W, EditingStationMenu.H);
		//?} else {
		/*super(menu, inv, title);
		this.imageWidth = EditingStationMenu.W;
		this.imageHeight = EditingStationMenu.H;
		*///?}
		this.inventoryLabelY = EditingStationMenu.INV_Y - 11;
	}

	@Override
	protected void init() {
		//? if <1.20 {
		/*if (!shown) {   // before 1.20 a screen is not told it was put up: once per showing, as added() from 1.20
			shown = true;
			added();
		}
		*///?}
		super.init();
		refresh();
	}

	//? if <1.20
	/*private boolean shown;*/

	//? if >=1.20
	@Override
	public void added() {
		//? if >=1.20
		super.added();
		closed = false;        // back from the edit screen
		folderSize.look();
		thumbs.open();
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
		folderSize.look();
		photos.clear();
		sureToRemove = false;
		sureToFormat = false;
		for (String name : com.google.common.collect.Lists.reverse(now)) {   // (List.reversed is Java 21; old versions run 17)
			photos.add(CardFiles.find(name));
		}
		if (picked == null || !photos.contains(picked)) {
			picked = photos.isEmpty() ? null : photos.get(0);
		}
		topRow = com.itsthejimjam.realcamera.client.Mc.clamp(topRow, 0, Math.max(0, rows() - ROWS));
	}

	private boolean printing;

	private boolean onCard() {
		return listed != NOTHING;
	}

	private void edit() {
		PhotoThumbs.Thumb t = picked == null ? null : thumb(picked);
		if (t != null && t.w > 0 && !busy && picked.isFile()) {
			com.itsthejimjam.realcamera.client.McWorld.setScreen(new PhotoEditScreen(this, picked));
		}
	}

	/** Choose where Save to PC puts photos. */
	private void pickFolder() {
		if (!busy) {
			SystemFolder.pick(PhotoCapture.saveDir(), PhotoCapture::setSaveDir);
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
		sureToFormat = false;
	}

	/** Format the card: every photo off it, at the second press. Copies saved to the PC stay. */
	private void format() {
		if (!onCard() || photos.isEmpty()) {
			return;
		}
		if (sureToFormat) {
			ClientPlayNetworking.send(new CardPayloads.Remove(menu.containerId, ""));
			CardFiles.deleteAll(List.copyOf(photos));
		}
		sureToFormat = !sureToFormat;
		sureToRemove = false;
	}

	@Override
	public void removed() {
		super.removed();
		//? if <1.20
		/*shown = false;*/
		closed = true;
		thumbs.close();
	}

	private PhotoThumbs.Thumb thumb(File photo) {
		return thumbs.get(photo);
	}

	// ------------------------------------------------------------------ printing

	/** Pixels the picked photo would be printed with, or null while it is not read yet. */
	private int[] printPixels() {
		PhotoThumbs.Thumb t = picked == null ? null : thumb(picked);
		return t == null || t.w == 0 ? null : PhotoImages.fit(t.w, t.h, PIXELS_PER_BLOCK * size);
	}

	private boolean canPrint() {
		int[] px = printPixels();
		return px != null && !busy && menu.outputFree() && (free() || menu.paper() >= Print.paperFor(px[0], px[1], size)
				&& menu.frame() >= Print.frameFor(px[0], px[1], size));
	}

	private boolean free() {
		return this.minecraft.player != null && this.minecraft.player.hasInfiniteMaterials();
	}

	private void print() {
		if (!canPrint()) {
			return;
		}
		busy = true;
		printing = true;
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
				printing = false;
				if (!closed && ready != null) {
					com.itsthejimjam.realcamera.client.print.PrintLink.send(new PrintPayloads.Make(menu.containerId, wanted, ready));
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
		if (Input.button(event) == 0) {
			int i = photoAt(event.x(), event.y());
			if (i >= 0) {
				picked = photos.get(i);
				sureToRemove = false;
				sureToFormat = false;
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
			if (over(event.x(), event.y(), OPEN_X, OPEN_Y, OPEN_W, OPEN_H)) {
				CardFiles.openFolder();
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
			if (over(event.x(), event.y(), FORMAT_X, FORMAT_Y, FORMAT_W, BUTTON_H)) {
				format();
				return true;
			}
		}
		//? if >=1.21.9 {
		return super.mouseClicked(event, doubleClick);
		//?} else
		/*return super.mouseClicked(event.x(), event.y(), event.button());*/
	}

	@Override
	//? if >=1.20.2 {
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
	//?} else {
	/*public boolean mouseScrolled(double x, double y, double scrollY) {
		double scrollX = 0;
	*///?}
		if (over(x, y, 0, 0, SIDE, EditingStationMenu.INV_Y - 12)) {
			topRow = com.itsthejimjam.realcamera.client.Mc.clamp(topRow - (int) Math.signum(scrollY), 0, Math.max(0, rows() - ROWS));
			return true;
		}
		//? if >=1.20.2 {
		return super.mouseScrolled(x, y, scrollX, scrollY);
		//?} else
		/*return super.mouseScrolled(x, y, scrollY);*/
	}

	// ------------------------------------------------------------------ drawing

	@Override
	//? if >=26.4 {
	/*protected void extractLabels(GuiGraphicsExtractor g) {
		int mx = com.itsthejimjam.realcamera.client.Mc.guiMouseX(), my = com.itsthejimjam.realcamera.client.Mc.guiMouseY();
	*///?} else if >=26.1 {
	protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {
	//?} else if >=1.20 {
	/*protected void renderLabels(GuiGraphicsExtractor g, int mx, int my) {
	*///?} else {
	/*protected void renderLabels(com.mojang.blaze3d.vertex.PoseStack pose, int mx, int my) {
		GuiGraphicsExtractor g = new GuiGraphicsExtractor(pose);
	*///?}
		g.text(this.font, this.title, 8, 6, TEXT, false);
		g.text(this.font, this.playerInventoryTitle, EditingStationMenu.INV_X, this.inventoryLabelY, LABEL, false);
		if (rows() > ROWS) {
			String page = (topRow + 1) + "-" + Math.min(rows(), topRow + ROWS) + " / " + rows();
			g.text(this.font, page, SIDE - 8 - this.font.width(page), 6, LABEL, false);
		}
	}

	//? if >=1.20 && <26.1 {
	/*// before 26.1 the game leaves the item's tooltip to each screen (as its own ContainerScreen does), before 1.20.2 the dark background too
	@Override
	public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		//? if <1.20.2
		/^this.renderBackground(g);^/
		super.render(g, mouseX, mouseY, partialTick);
		this.renderTooltip(g, mouseX, mouseY);
	}
	*///?} else if <1.20 {
	/*@Override
	public void render(com.mojang.blaze3d.vertex.PoseStack pose, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(pose);
		super.render(pose, mouseX, mouseY, partialTick);
		this.renderTooltip(pose, mouseX, mouseY);
	}
	*///?}

	@Override
	//? if >=26.4 {
	/*public void extractBackground(GuiGraphicsExtractor g) {
		int mx = com.itsthejimjam.realcamera.client.Mc.guiMouseX(), my = com.itsthejimjam.realcamera.client.Mc.guiMouseY();
		float partialTick = 0.0f;
		super.extractBackground(g);
	*///?} else if >=26.1 {
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractBackground(g, mx, my, partialTick);
	//?} else if >=1.20 {
	/*protected void renderBg(GuiGraphicsExtractor g, float partialTick, int mx, int my) {
	*///?} else {
	/*protected void renderBg(com.mojang.blaze3d.vertex.PoseStack pose, float partialTick, int mx, int my) {
		GuiGraphicsExtractor g = new GuiGraphicsExtractor(pose);
	*///?}
		int x = leftPos;
		int y = topPos;
		MenuLook.panel(g, x, y, imageWidth, imageHeight);

		g.fill(x + GRID_X - 2, y + GRID_Y - 2, x + GRID_X + COLS * (CELL_W + GAP) - GAP + 2, y + GRID_Y + ROWS * (CELL_H + GAP) - GAP + 2, 0xFF373737);
		g.fill(x + GRID_X - 1, y + GRID_Y - 1, x + GRID_X + COLS * (CELL_W + GAP) - GAP + 2, y + GRID_Y + ROWS * (CELL_H + GAP) - GAP + 2, 0xFFFFFFFF);
		g.fill(x + GRID_X - 1, y + GRID_Y - 1, x + GRID_X + COLS * (CELL_W + GAP) - GAP + 1, y + GRID_Y + ROWS * (CELL_H + GAP) - GAP + 1, 0xFF6A6A6A);
		int hover = photoAt(mx, my);
		for (int n = 0; n < ROWS * COLS; n++) {
			int i = topRow * COLS + n;
			int cx = x + GRID_X + n % COLS * (CELL_W + GAP);
			int cy = y + GRID_Y + n / COLS * (CELL_H + GAP);
			if (i >= photos.size()) {
				g.fill(cx, cy, cx + CELL_W, cy + CELL_H, WELL);
				continue;
			}
			File file = photos.get(i);
			if (file.equals(picked) || i == hover) {
				g.fill(cx - 1, cy - 1, cx + CELL_W + 1, cy + CELL_H + 1, file.equals(picked) ? PICKED : HOVER);
			}
			PhotoThumbs.picture(g, this.font, thumb(file), cx, cy, CELL_W, CELL_H, PHOTO_BG, 0xFFA0A0A0);
		}
		if (photos.isEmpty()) {
			g.textWithWordWrap(this.font, Component.translatable(listed == NOTHING ? "gui.realcamera.station_empty"
					: "gui.realcamera.card_empty"), x + GRID_X + 8, y + GRID_Y + 48, 150, 0xFFFFFFFF);
		}

		int sx = x + SIDE;
		if (picked != null) {
			PhotoThumbs.picture(g, this.font, thumb(picked), sx, y + GRID_Y, SIDE_W, PREVIEW_H, PHOTO_BG, 0xFFA0A0A0);
		} else {
			g.fill(sx, y + GRID_Y, sx + SIDE_W, y + GRID_Y + PREVIEW_H, WELL);
		}
		for (int s = 1; s <= Print.MAX_SIZE; s++) {
			button(g, SIDE + (s - 1) * (SIZE_W + 2), SIZES_Y, SIZE_W, SIZE_NAMES[s - 1], s == size, true, mx, my);
		}
		int[] px = printPixels();
		if (px != null) {
			int paper = Print.paperFor(px[0], px[1], size);
			int dye = Print.frameFor(px[0], px[1], size);
			g.text(this.font, Component.translatable("item.realcamera.print.size", Print.blocksWide(px[0], px[1], size),
					Print.blocksHigh(px[0], px[1], size)), sx, y + 108, TEXT, false);
			Component p = Component.translatable("gui.realcamera.cost_paper", paper);
			g.text(this.font, p, sx, y + 119, free() || menu.paper() >= paper ? LABEL : SHORT, false);
			g.text(this.font, Component.translatable("gui.realcamera.cost_frame", dye), sx + this.font.width(p) + 8, y + 119,
					free() || menu.frame() >= dye ? LABEL : SHORT, false);
		}
		button(g, SIDE, ACTION_Y, ACTION_W, Component.translatable("gui.realcamera.edit").getString(), false, px != null && !busy, mx, my);
		button(g, PRINT_X, ACTION_Y, ACTION_W, Component.translatable(printing ? "gui.realcamera.printing" : "gui.realcamera.print").getString(),
				false, canPrint(), mx, my);
		slotBox(g, x + CARD_X, y + CARD_Y);
		ItemStack card = menu.card();
		if (!MemoryCard.is(card)) {
			g.text(this.font, Component.translatable("gui.realcamera.slot_card_or_camera"), x + CARD_X + 22, y + CARD_Y + 4, LABEL, false);
		} else {
			String count = MemoryCard.photos(card).size() + " / " + MemoryCard.capacity(card);
			float fit = Math.min(1.0f, (FORMAT_X - CARD_X - 24) / (float) this.font.width(count));   // "100 / 250" ran under the button
			com.itsthejimjam.realcamera.client.Ui.push(g);
			com.itsthejimjam.realcamera.client.Ui.translate(g, x + CARD_X + 22, y + CARD_Y + 8 - 4 * fit);
			com.itsthejimjam.realcamera.client.Ui.scale(g, fit, fit);
			g.text(this.font, count, 0, 0, MemoryCard.room(card) == 0 ? SHORT : TEXT, false);
			com.itsthejimjam.realcamera.client.Ui.pop(g);
			button(g, FORMAT_X, FORMAT_Y, FORMAT_W, Component.translatable(sureToFormat ? "gui.realcamera.remove_sure" : "gui.realcamera.format")
					.getString(), sureToFormat, !photos.isEmpty(), mx, my);
			button(g, SIDE, REMOVE_Y, SAVE_W, Component.translatable(System.currentTimeMillis() - saidAt < SAID_MS ? said
					: "gui.realcamera.save_pc").getString(), false, px != null && !busy, mx, my);
			button(g, DELETE_X, REMOVE_Y, DELETE_W, Component.translatable(sureToRemove ? "gui.realcamera.remove_sure" : "gui.realcamera.remove")
					.getString(), sureToRemove, picked != null, mx, my);
		}

		String to = Component.translatable("gui.realcamera.save_to").getString() + " ";
		g.text(this.font, to + FolderPickScreen.tail(this.font, PhotoCapture.saveDir().getAbsolutePath(), SIDE_W - this.font.width(to)),
				sx, y + FOLDER_Y, over(mx, my, SIDE, FOLDER_Y, SIDE_W, FOLDER_H) ? PICKED : LABEL, false);

		button(g, OPEN_X, OPEN_Y, OPEN_W, OPEN_H, Component.translatable("gui.realcamera.open_folder").getString(), false, true, mx, my);
		g.text(this.font, folderSize.number(), x + OPEN_X - 4 - this.font.width(folderSize.number()), y + OPEN_Y + 2, LABEL, false);

		String[] names = {"gui.realcamera.slot_paper", "gui.realcamera.slot_frame", "gui.realcamera.slot_print"};
		for (int i = 0; i < names.length; i++) {
			int at = x + EditingStationMenu.SLOT_X[i];
			slotBox(g, at, y + EditingStationMenu.INV_Y);
			// smaller: the three names do not fit side by side at full size
			String name = Component.translatable(names[i]).getString();
			com.itsthejimjam.realcamera.client.Ui.push(g);
			com.itsthejimjam.realcamera.client.Ui.translate(g, at + 8 - this.font.width(name) * 0.75f / 2.0f, y + EditingStationMenu.INV_Y + 21);
			com.itsthejimjam.realcamera.client.Ui.scale(g, 0.75f, 0.75f);
			g.text(this.font, name, 0, 0, LABEL, false);
			com.itsthejimjam.realcamera.client.Ui.pop(g);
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

	/** One of the game's own buttons; {@code on} = the one picked of a row. */
	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, boolean enabled, int mx, int my) {
		button(g, x, y, w, BUTTON_H, label, on, enabled, mx, my);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean on, boolean enabled, int mx, int my) {
		boolean hover = enabled && over(mx, my, x, y, w, h);
		MenuLook.sprite(g, !enabled ? BUTTON_OFF : on || hover ? BUTTON_HOT : BUTTON, leftPos + x, topPos + y, w, h);
		g.text(this.font, label, leftPos + x + (w - this.font.width(label)) / 2, topPos + y + (h - 8) / 2,
				!enabled ? 0xFFA0A0A0 : on ? 0xFFFFFFA0 : 0xFFFFFFFF, true);
	}

	private static void slotBox(GuiGraphicsExtractor g, int sx, int sy) {
		MenuLook.slot(g, sx, sy);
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

	/** Press Format twice. */
	public void testFormat() {
		format();
		format();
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
