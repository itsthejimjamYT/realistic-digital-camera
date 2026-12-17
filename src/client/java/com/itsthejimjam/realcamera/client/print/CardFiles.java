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

	private static final LevelResource DIR = new LevelResource("realcamera/cards");

	private CardFiles() {
	}

	public static File dir() {
		Minecraft mc = Minecraft.getInstance();
		var server = mc.getSingleplayerServer();
		return server != null ? server.getWorldPath(DIR).toFile() : new File(mc.gameDirectory, "realcamera_cards");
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

	/** Copy the photo as it looks now (edited, if it was) to the photo folder, and its RAW file when it has one.
	 *  @return false when the same picture is there already */
	public static boolean export(File photo) throws IOException {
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
