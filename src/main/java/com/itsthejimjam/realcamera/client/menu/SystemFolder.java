package com.itsthejimjam.realcamera.client.menu;

import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.PhotoMode;
import com.itsthejimjam.realcamera.client.Dialogs;
import com.itsthejimjam.realcamera.client.Mc;
import com.itsthejimjam.realcamera.client.McWorld;
import com.itsthejimjam.realcamera.client.Toast;

import net.minecraft.client.Minecraft;

/**
 * The system's own folder and file window. On Windows it is a program of its own ({@link FileWindow}, run with the Java and LWJGL the
 * game runs on): inside the game it runs other programs' shell add-ons there too, and one of them took the whole game down
 * (2026-12-17, fault in SHELL32.dll). Elsewhere LWJGL's own picker ({@link Dialogs}). Where no such window can be opened, the game's own
 * list of folders ({@link FolderPickScreen}).
 */
public final class SystemFolder {
	/** The game tests switch it off: no window on the screen. */
	public static boolean use = true;
	private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
	private static volatile boolean open;

	private SystemFolder() {
	}

	/**
	 * One file, in the system's own window as {@link #pick} does it. {@code start}: the folder to begin in, or for {@code save} the
	 * file offered. {@code ends}: "pmrecipe", "cube". {@code otherwise} runs on the game's thread when there is no such window.
	 */
	public static void pickFile(boolean save, String title, String label, File start, Consumer<File> got, Runnable otherwise, String... ends) {
		if (open) {
			return;
		}
		if (!use || !WINDOWS) {
			otherwise.run();
			return;
		}
		File at = start.getAbsoluteFile().toPath().normalize().toFile();
		window(Map.of("FW_KIND", save ? "save" : "open", "FW_TITLE", title, "FW_FOLDER", (save ? at.getParentFile() : at).getPath(),
				"FW_NAME", save ? at.getName() : "", "FW_LABEL", label, "FW_FILES", "*." + String.join(";*.", ends), "FW_END", ends[0]), got, otherwise);
	}

	/** {@code got} hears of the folder on the game's thread, and nothing when the window was closed. */
	public static void pick(File start, Consumer<File> got) {
		if (open) {
			return;
		}
		File from = start.getAbsoluteFile().toPath().normalize().toFile();
		from.mkdirs();
		if (!use) {
			inGame(from, got);
			return;
		}
		Toast.show("Pick a folder in the window that opens");
		if (WINDOWS) {
			window(Map.of("FW_KIND", "folder", "FW_TITLE", "Save photos to", "FW_FOLDER", from.getPath()), got, () -> inGame(from, got));
		} else {
			Dialogs.folder("Save photos to", from, got, () -> inGame(from, got));
		}
	}

	private static void window(Map<String, String> told, Consumer<File> got, Runnable otherwise) {
		open = true;
		Thread t = new Thread(() -> {
			String path = null;   // "" = closed without picking
			try {
				path = run(told);
			} catch (IOException | RuntimeException e) {
				PhotoMode.LOGGER.warn("[Photo Mode] the system's file window did not open", e);
			} catch (InterruptedException e) {
				path = "";
			}
			String answer = path;
			Minecraft.getInstance().execute(() -> {
				open = false;
				if (answer == null) {
					otherwise.run();
				} else if (!answer.isEmpty()) {
					got.accept(new File(answer));
				}
			});
		}, "RDC file window");
		t.setDaemon(true);
		t.start();
	}

	private static void inGame(File from, Consumer<File> got) {
		McWorld.setScreen(new FolderPickScreen(Mc.screen(), from, got));
	}

	/** {@link FileWindow} with the game's Java; only the mod's jar (for that one class) and LWJGL are given to it. */
	private static List<String> command() throws IOException {
		File java = new File(System.getProperty("java.home"), "bin/javaw.exe");
		if (!java.isFile()) {
			throw new IOException("no " + java);
		}
		List<String> c = new ArrayList<>(List.of(java.getPath(), "-Xmx64m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1"));
		// where the launcher put LWJGL's Windows files, if it did
		for (String p : List.of("java.library.path", "org.lwjgl.librarypath", "org.lwjgl.system.SharedLibraryExtractPath")) {
			String v = System.getProperty(p);
			if (v != null && !v.isEmpty()) {
				c.add("-D" + p + "=" + v);
			}
		}
		List<String> from = new ArrayList<>();
		from.add(place(FileWindow.class));
		for (String s : System.getProperty("java.class.path", "").split(File.pathSeparator)) {
			String n = new File(s).getName();
			if (n.matches("lwjgl-(\\d|natives-windows).*\\.jar")) {
				from.add(new File(s).getAbsolutePath());
			}
		}
		String lwjgl = place(org.lwjgl.system.JNI.class);
		if (!from.contains(lwjgl)) {
			from.add(lwjgl);
		}
		c.add("-cp");
		c.add(String.join(File.pathSeparator, from));
		c.add(FileWindow.class.getName());
		return c;
	}

	/** The jar (or folder) a class came from. Forge and NeoForge write "union:/E:/mods/a.jar%23123!/", the rest "file:/E:/mods/a.jar". */
	private static String place(Class<?> c) throws IOException {
		String s;
		try {
			s = c.getProtectionDomain().getCodeSource().getLocation().toString();
		} catch (RuntimeException e) {
			throw new IOException("no place for " + c, e);
		}
		s = URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
		int end = s.lastIndexOf("!/");
		s = (end < 0 ? s : s.substring(0, end)).replaceFirst("^(jar:|union:|file:)+/*", "");
		File f = new File(s);
		if (!f.exists()) {
			f = new File(s.replaceFirst("#\\d+$", ""));
		}
		if (!f.exists()) {
			throw new IOException(c.getSimpleName() + " is not at " + s);
		}
		return f.getAbsolutePath();
	}

	/** The picked path, "" when the window was closed; throws when there was no window. */
	public static String run(Map<String, String> told) throws IOException, InterruptedException {
		ProcessBuilder b = new ProcessBuilder(command()).directory(new File(System.getProperty("java.io.tmpdir")))
				.redirectError(ProcessBuilder.Redirect.DISCARD);
		b.environment().putAll(told);
		Process p = b.start();   // its input stays open: when the game ends, so does the window
		String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
		int code = p.waitFor();
		p.getOutputStream().close();
		if (code != 0) {
			throw new IOException("exit code " + code);
		}
		return out;
	}
}
