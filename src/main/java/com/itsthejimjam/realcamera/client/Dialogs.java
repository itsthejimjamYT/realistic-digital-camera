package com.itsthejimjam.realcamera.client;

import java.io.File;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;

import org.lwjgl.system.MemoryStack;
//? if >=26.3 {
/*import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;
*///?} else
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * The system's file pickers. The answer comes on the game's own thread; nothing comes when the picker was closed. In a program
 * of its own on Windows ({@link com.itsthejimjam.realcamera.client.menu.SystemFolder}), else in the game's.
 */
public final class Dialogs {
	private Dialogs() {
	}

	/** ends: "pmrecipe", "cube"; label: what they are. */
	static void open(String title, String label, File start, Consumer<File> got, String... ends) {
		com.itsthejimjam.realcamera.client.menu.SystemFolder.pickFile(false, title, label, start, got,
				() -> openInside(title, label, start, got, ends), ends);
	}

	static void save(String title, String label, File start, Consumer<File> got, String... ends) {
		com.itsthejimjam.realcamera.client.menu.SystemFolder.pickFile(true, title, label, start, got,
				() -> saveInside(title, label, start, got, ends), ends);
	}

	private static void openInside(String title, String label, File start, Consumer<File> got, String... ends) {
		//? if >=26.3 {
		/*show(0, label, start, got, ends);
		*///?} else {
		aside(() -> {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				return TinyFileDialogs.tinyfd_openFileDialog(title, start.getAbsolutePath() + File.separator, patterns(stack, ends), label, false);
			}
		}, got, null);
		//?}
	}

	private static void saveInside(String title, String label, File start, Consumer<File> got, String... ends) {
		//? if >=26.3 {
		/*show(1, label, start, got, ends);
		*///?} else {
		aside(() -> {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				return TinyFileDialogs.tinyfd_saveFileDialog(title, start.getAbsolutePath(), patterns(stack, ends), label);
			}
		}, got, null);
		//?}
	}

	/** Not for Windows. {@code otherwise}: no window came. */
	public static void folder(String title, File start, Consumer<File> got, Runnable otherwise) {
		//? if >=26.3 {
		/*noWindow = otherwise;
		show(2, null, start, got);
		*///?} else
		aside(() -> TinyFileDialogs.tinyfd_selectFolderDialog(title, start.getAbsolutePath()), got, otherwise);
	}

	//? if <26.3 {
	private static boolean asking;

	/** The picker waits for the answer: the game must not. */
	private static void aside(java.util.function.Supplier<String> picker, Consumer<File> got, Runnable otherwise) {
		if (asking) {
			return;
		}
		asking = true;
		Thread t = new Thread(() -> {
			long began = System.nanoTime();
			String path = picker.get();
			// null both for "closed" and "there is no such window here"; nobody closes one within 0.3 s (our choice)
			boolean none = path == null && System.nanoTime() - began < 300_000_000L;
			Minecraft.getInstance().execute(() -> {
				asking = false;
				if (none && otherwise != null) {
					otherwise.run();
				} else {
					answer(path, got);
				}
			});
		}, "RDC file picker");
		t.setDaemon(true);
		t.start();
	}
	//?}

	//? if >=26.3 {
	/*// Kept until the next picker: SDL reads them while its picker is open, and calls back from its own thread.
	private static SDL_DialogFileCallback callback;
	private static SDL_DialogFileFilter.Buffer filters;
	private static java.nio.ByteBuffer label8, pattern8;
	private static boolean shown;
	private static Runnable noWindow;

	private static void show(int kind, String label, File start, Consumer<File> got, String... ends) {
		if (shown) {
			return;
		}
		if (callback != null) {
			callback.free();
		}
		MemoryUtil.memFree(label8);
		MemoryUtil.memFree(pattern8);
		label8 = pattern8 = null;
		callback = SDL_DialogFileCallback.create((user, files, filter) -> {
			String path = null;
			if (files != 0L) {
				long first = MemoryUtil.memGetAddress(files);
				path = first == 0L ? null : MemoryUtil.memUTF8(first);
			} else {
				PhotoControls.LOGGER.warn("[Photo Mode] file picker failed");
			}
			String p = path;
			boolean failed = files == 0L;
			Minecraft.getInstance().execute(() -> {
				shown = false;
				Runnable otherwise = noWindow;
				noWindow = null;
				if (failed && otherwise != null) {
					otherwise.run();
					return;
				}
				answer(p, got);
			});
		});
		shown = true;
		long window = Minecraft.getInstance().getWindow().handle();
		if (kind == 2) {
			SDLDialog.SDL_ShowOpenFolderDialog(callback, 0L, window, start.getAbsolutePath(), false);
			return;
		}
		if (filters == null) {
			filters = SDL_DialogFileFilter.create(1);
		}
		label8 = MemoryUtil.memUTF8(label);
		pattern8 = MemoryUtil.memUTF8(String.join(";", ends));
		filters.get(0).name(label8).pattern(pattern8);
		if (kind == 0) {
			SDLDialog.SDL_ShowOpenFileDialog(callback, 0L, window, filters, start.getAbsolutePath() + File.separator, false);
		} else {
			SDLDialog.SDL_ShowSaveFileDialog(callback, 0L, window, filters, start.getAbsolutePath());
		}
	}
	*///?} else {
	private static org.lwjgl.PointerBuffer patterns(MemoryStack stack, String... ends) {
		org.lwjgl.PointerBuffer b = stack.mallocPointer(ends.length);
		for (String e : ends) {
			b.put(stack.UTF8("*." + e));
		}
		return b.flip();
	}
	//?}

	private static void answer(String path, Consumer<File> got) {
		if (path != null && !path.isEmpty()) {
			got.accept(new File(path));
		}
	}
}
