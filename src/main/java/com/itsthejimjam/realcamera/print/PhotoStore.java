package com.itsthejimjam.realcamera.print;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * The pictures on prints, kept with the world as {@code realcamera/photos/<id>.jpg}. The id is made from the picture
 * itself, so printing one photo twice keeps one file. The player's own full-size photo is never touched.
 */
public final class PhotoStore {

	public static final int MAX_EDGE = 1536;
	public static final int MAX_BYTES = 2 * 1024 * 1024;
	private static final String DIR = "realcamera/photos";   // under the world folder

	private PhotoStore() {
	}

	/** Where a picture is kept. Ask on the server's own thread only: the game's look-up of the world folder is not safe from others. */
	public static Path file(MinecraftServer server, UUID id) {
		return server.getWorldPath(LevelResource.ROOT).resolve(DIR).normalize().resolve(id + ".jpg");
	}

	public static UUID idOf(byte[] jpeg) {
		return UUID.nameUUIDFromBytes(jpeg);
	}

	public static void save(MinecraftServer server, UUID id, byte[] jpeg) throws IOException {
		Path file = file(server, id);
		if (Files.exists(file)) {
			return;
		}
		Files.createDirectories(file.getParent());
		Path part = file.resolveSibling(id + ".part");
		Files.write(part, jpeg);
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** The stored picture, or null. */
	public static byte[] load(MinecraftServer server, UUID id) throws IOException {
		return load(file(server, id));
	}

	/** The picture in a file from {@link #file}; this part may run on any thread. */
	public static byte[] load(Path file) throws IOException {
		return Files.isRegularFile(file) && Files.size(file) <= MAX_BYTES ? Files.readAllBytes(file) : null;
	}

	/** {width, height} of a JPEG small enough to store, read from its header only; null for anything else. */
	public static int[] checkedSize(byte[] data) {
		if (data.length < 4 || data.length > MAX_BYTES || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) {
			return null;
		}
		Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("jpg");
		if (!readers.hasNext()) {
			return null;
		}
		ImageReader reader = readers.next();
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
			reader.setInput(in, true, true);
			int w = reader.getWidth(0);
			int h = reader.getHeight(0);
			return w >= 1 && h >= 1 && w <= MAX_EDGE && h <= MAX_EDGE ? new int[] {w, h} : null;
		} catch (IOException | RuntimeException e) {
			return null;
		} finally {
			reader.dispose();
		}
	}
}
