package com.itsthejimjam.realcamera.client.print;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.itsthejimjam.realcamera.client.PhotoCapture;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The photos on memory cards. They are kept with the world ({@code <world>/realcamera/cards}), full size, and reach the
 * player's photo folder only through "Save to PC" at the editing station.
 */
public final class CardFiles {

	private static final String DIR = "realcamera/cards";   // under the world folder (LevelResource's constructor is private before 26.1)

	private CardFiles() {
	}

	public static File dir() {
		Minecraft mc = Minecraft.getInstance();
		var server = mc.getSingleplayerServer();
		return server != null ? server.getWorldPath(LevelResource.ROOT).resolve(DIR).normalize().toFile() : new File(mc.gameDirectory, "realcamera_cards");
	}

	/** The folder in the system's file browser, made first when there is none yet. */
	public static void openFolder() {
		File dir = dir();
		dir.mkdirs();
		com.itsthejimjam.realcamera.client.Mc.openFolder(dir);
	}

	/** Bytes in the folder: every photo of this world, with edits and small copies. Reads the disk: not on the game's thread. */
	public static long bytes(File dir) {
		long sum = 0;
		File[] inside = dir.listFiles();
		for (File f : inside == null ? new File[0] : inside) {
			sum += f.isDirectory() ? bytes(f) : f.length();
		}
		return sum;
	}

	/** "84 MB". */
	public static String sizeText(long bytes) {
		return bytes >= 1L << 30 ? String.format(java.util.Locale.ROOT, "%.1f GB", bytes / (double) (1L << 30))
				: bytes == 0 ? "0 MB" : Math.max(1, Math.round(bytes / (double) (1L << 20))) + " MB";
	}

	/** The file of a photo on a card. Cards from before 2026-12-17 have theirs in the photo folder. */
	public static File find(String name) {
		File own = new File(dir(), name);
		if (!own.isFile()) {
			for (File folder : new File[] {PhotoCapture.saveDir(), PhotoCapture.defaultDir(),
					new File(Minecraft.getInstance().gameDirectory, "photos")}) {
				File there = new File(folder, name);
				if (there.isFile()) {
					return there;
				}
			}
		}
		return own;
	}

	private static File small(File picture) {
		return new File(new File(dir(), "thumbs"), picture.getName() + ".jpg");
	}

	/** A picture file for the station's list. Its small copy is kept in {@code cards/thumbs}, so a large photo is read whole only once;
	 *  a copy older than its picture (edited again since) is made anew. */
	public static PhotoImages.Loaded thumb(File picture, int edge) throws IOException {
		PhotoCapture.awaitWritten(picture);
		File small = small(picture);
		if (small.isFile() && small.lastModified() >= picture.lastModified()) {
			try {
				java.awt.image.BufferedImage kept = javax.imageio.ImageIO.read(small);
				if (kept != null && Math.max(kept.getWidth(), kept.getHeight()) <= edge) {
					int[] full = PhotoImages.size(picture);
					return new PhotoImages.Loaded(kept, full[0], full[1]);
				}
			} catch (IOException | RuntimeException e) {
				// unreadable: made anew below
			}
		}
		PhotoImages.Loaded loaded = PhotoImages.read(picture, edge);
		try {
			Files.createDirectories(small.getParentFile().toPath());
			Path part = small.toPath().resolveSibling(small.getName() + ".part");
			Files.write(part, PhotoImages.jpeg(loaded.image()));
			Files.move(part, small.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | RuntimeException e) {
			// no small copy: the photo is read again next time
		}
		return loaded;
	}

	/** Delete these photos of a card, off the game's thread (the card was formatted). */
	public static void deleteAll(java.util.List<File> photos) {
		net.minecraft.util.Util.ioPool().execute(() -> {
			for (File photo : photos) {
				try {
					delete(photo);
				} catch (Exception e) {
					com.itsthejimjam.realcamera.PhotoMode.LOGGER.warn("[Photo Mode] could not delete {}", photo.getName(), e);
				}
			}
		});
	}

	/** Copy the photo as it looks now (edited, if it was) to the photo folder, and its RAW file when it has one.
	 *  @return false when the same picture is there already */
	public static boolean export(File photo) throws IOException {
		PhotoCapture.awaitWritten(photo);
		boolean copied = copy(PhotoEdit.shown(photo));
		File raw = raw(photo);
		if (raw.isFile()) {
			copied |= copy(raw);
		}
		return copied;
	}

	private static boolean copy(File from) throws IOException {
		File folder = PhotoCapture.saveDir();
		Files.createDirectories(folder.toPath());
		String name = from.getName();
		int dot = name.lastIndexOf('.');
		Path to = new File(folder, name).toPath();
		for (int n = 2; Files.exists(to); n++) {   // another edit of it: kept beside the first
			if (Files.mismatch(from.toPath(), to) == -1) {
				return false;
			}
			to = new File(folder, name.substring(0, dot) + "_" + n + name.substring(dot)).toPath();
		}
		Path part = to.resolveSibling(to.getFileName() + ".part");
		try {
			Files.copy(from.toPath(), part, StandardCopyOption.REPLACE_EXISTING);
			Files.move(part, to);
		} finally {
			Files.deleteIfExists(part);
		}
		return true;
	}

	/** Delete a photo taken off its card, with its edit and RAW file. Files in the player's photo folder are never touched. */
	public static void delete(File photo) throws IOException {
		PhotoCapture.awaitWritten(photo);
		Files.deleteIfExists(small(photo).toPath());
		Files.deleteIfExists(small(PhotoEdit.picture(photo)).toPath());
		if (dir().equals(photo.getParentFile())) {
			PhotoEdit.forget(photo);
			Files.deleteIfExists(raw(photo).toPath());
			Files.deleteIfExists(photo.toPath());
		}
	}

	private static File raw(File photo) {
		String name = photo.getName();
		int dot = name.lastIndexOf('.');
		return new File(photo.getParentFile(), (dot < 0 ? name : name.substring(0, dot)) + "_RAW.png");
	}
}
