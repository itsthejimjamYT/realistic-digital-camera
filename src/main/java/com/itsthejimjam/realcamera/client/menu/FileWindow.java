package com.itsthejimjam.realcamera.client.menu;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.windows.WindowsLibrary;

/**
 * File Explorer's window for a folder or a file, as a small program of its own: {@link SystemFolder} starts it with the game's own
 * Java and LWJGL, and nothing of the game or the mod is loaded here. Explorer runs other programs' add-ons inside this window, and
 * one of them has taken the whole game down (2026-12-17): here it can only take down this window.
 * What to ask comes in the environment (FW_*), the picked path goes to the output, nothing when the window was closed.
 * Interface numbers and ids: ShObjIdl_core.h of the Windows SDK 10.0.19041. Every argument goes as 64 bits, which is how 64-bit
 * Windows passes numbers as well as pointers.
 */
public final class FileWindow {
	private static final int CANCELLED = 0x800704C7;
	private static final long FILE_SYSTEM_PATH = 0x80058000L;

	private FileWindow() {
	}

	public static void main(String[] args) throws IOException {
		if (!System.getProperty("os.arch", "").contains("64")) {
			System.exit(2);
		}
		Thread game = new Thread(() -> {   // the game holds the other end: when it is gone, so is this window
			try {
				while (System.in.read() >= 0) {
				}
			} catch (IOException e) {
				// the same
			}
			Runtime.getRuntime().halt(3);
		});
		game.setDaemon(true);
		game.start();
		String path = pick(told("FW_KIND"), told("FW_TITLE"), told("FW_FOLDER"), told("FW_NAME"), told("FW_LABEL"), told("FW_FILES"), told("FW_END"));
		System.out.write(path.getBytes(StandardCharsets.UTF_8));
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}

	private static String told(String name) {
		String s = System.getenv(name);
		return s == null ? "" : s;
	}

	private static String pick(String kind, String title, String folder, String name, String label, String files, String end) {
		WindowsLibrary ole = new WindowsLibrary("ole32"), shell = new WindowsLibrary("shell32"), user = new WindowsLibrary("user32");
		boolean save = kind.startsWith("save"), folders = kind.startsWith("folder");
		must(JNI.invokePPI(0L, 0x6L, ole.getFunctionAddress("CoInitializeEx")), "CoInitializeEx");   // a single thread, no DDE
		long p = zeros(8);
		must(JNI.invokePPPPPI(id(save ? "C0B4E2F3-BA21-4773-8DBA-335EC946EB8B" : "DC1C5A9C-E88A-4DDE-A5A1-60F82A20AEF7"), 0L, 1L,
				id("42F85136-DB7E-439C-85F1-E4075D135FC8"), p, ole.getFunctionAddress("CoCreateInstance")), "file window");
		long d = MemoryUtil.memGetAddress(p);
		must(JNI.invokePPI(d, p, method(d, 10)), "GetOptions");
		long options = MemoryUtil.memGetInt(p) & 0xFFFFFFFFL;
		must(JNI.invokePPI(d, options | 0x40 | 0x8 | (folders ? 0x20 : 0), method(d, 9)), "SetOptions");   // real files, keep the working folder
		must(JNI.invokePPI(d, wide(title), method(d, 17)), "SetTitle");
		if (!folders) {
			long filter = zeros(16);
			MemoryUtil.memPutAddress(filter, wide(label));
			MemoryUtil.memPutAddress(filter + 8, wide(files));
			must(JNI.invokePPPI(d, 1L, filter, method(d, 4)), "SetFileTypes");
			if (save) {
				must(JNI.invokePPI(d, wide(name), method(d, 15)), "SetFileName");
				must(JNI.invokePPI(d, wide(end), method(d, 22)), "SetDefaultExtension");
			}
		}
		if (JNI.invokePPPPI(wide(folder), 0L, id("43826D1E-E718-42EE-BC55-A1E261C37BFE"), p, shell.getFunctionAddress("SHCreateItemFromParsingName")) >= 0) {
			JNI.invokePPI(d, MemoryUtil.memGetAddress(p), method(d, 12));   // where to begin: SetFolder
		}
		if (kind.endsWith("-check")) {   // everything but showing it: which folder it would begin in
			must(JNI.invokePPI(d, p, method(d, 13)), "GetFolder");
			return path(MemoryUtil.memGetAddress(p));
		}
		front(user, title);
		int r = JNI.invokePPI(d, 0L, method(d, 3));   // stays here while the window is open
		if (r == CANCELLED) {
			return "";
		}
		must(r, "Show");
		must(JNI.invokePPI(d, p, method(d, 20)), "GetResult");
		return path(MemoryUtil.memGetAddress(p));
	}

	private static String path(long item) {
		long p = zeros(8);
		must(JNI.invokePPPI(item, FILE_SYSTEM_PATH, p, method(item, 5)), "GetDisplayName");
		return MemoryUtil.memUTF16(MemoryUtil.memGetAddress(p));
	}

	/** Brings the window before the game's, once it is there. */
	private static void front(WindowsLibrary user, String title) {
		long name = wide(title);
		long find = user.getFunctionAddress("FindWindowW"), front = user.getFunctionAddress("SetForegroundWindow");
		Thread t = new Thread(() -> {
			for (int i = 0; i < 100; i++) {
				long w = JNI.invokePPP(0L, name, find);
				if (w != 0L) {
					JNI.invokePI(w, front);
					return;
				}
				try {
					Thread.sleep(50);
				} catch (InterruptedException e) {
					return;
				}
			}
		});
		t.setDaemon(true);
		t.start();
	}

	private static long method(long object, int number) {
		return MemoryUtil.memGetAddress(MemoryUtil.memGetAddress(object) + 8L * number);
	}

	private static void must(int result, String what) {
		if (result < 0) {
			throw new IllegalStateException(what + String.format(" 0x%08X", result));
		}
	}

	// Memory is not given back: the program ends with the answer.
	private static long zeros(int bytes) {
		return MemoryUtil.memAddress(MemoryUtil.memCalloc(bytes));
	}

	private static long wide(String s) {
		return MemoryUtil.memAddress(MemoryUtil.memUTF16(s));
	}

	private static long id(String s) {
		String h = s.replace("-", "");
		ByteBuffer b = MemoryUtil.memAlloc(16).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(0, (int) Long.parseLong(h.substring(0, 8), 16));
		b.putShort(4, (short) Integer.parseInt(h.substring(8, 12), 16));
		b.putShort(6, (short) Integer.parseInt(h.substring(12, 16), 16));
		for (int i = 0; i < 8; i++) {
			b.put(8 + i, (byte) Integer.parseInt(h.substring(16 + i * 2, 18 + i * 2), 16));
		}
		return MemoryUtil.memAddress(b);
	}
}
