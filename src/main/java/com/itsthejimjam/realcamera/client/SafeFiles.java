package com.itsthejimjam.realcamera.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** The player's own files: a crash or a bad character in one must not cost what is in it. */
public final class SafeFiles {
	private SafeFiles() {
	}

	/** Written beside the file first and then put in its place, so the file is never half written. */
	public static void write(Path file, String text) throws IOException {
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path part = file.resolveSibling(file.getFileName() + ".part");
		Files.write(part, text.getBytes(StandardCharsets.UTF_8));
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
	}

	public static void write(Path file, List<String> lines) throws IOException {
		write(file, lines.isEmpty() ? "" : String.join("\n", lines) + "\n");
	}

	/** The text; a character that is not UTF-8 (a file saved in another encoding) becomes one odd sign, no more. */
	public static String read(Path file) throws IOException {
		String s = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
		return s.startsWith("\uFEFF") ? s.substring(1) : s;
	}

	/** A file that can't be understood is kept as "name.bad" before a new one takes its place. */
	public static void keepBad(Path file) {
		try {
			Files.copy(file, file.resolveSibling(file.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			PhotoControls.LOGGER.warn("[Photo Mode] no copy of {} could be kept: {}", file, e.toString());
		}
	}
}
