package com.itsthejimjam.realcamera.client;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small helpers for calling Windows COM / Media Foundation from Java (java.lang.foreign, Java 22+). Arguments are typed by
 * their Java class: {@link MemorySegment} = pointer, {@link Integer} = 32-bit, {@link Long} = 64-bit; every call returns
 * the HRESULT / 32-bit result. Interface method numbers and GUIDs are taken from the Windows SDK 10.0.19041 headers
 * (mfreadwrite.h, mfobjects.h, mfapi.h, Audioclient.h, mmdeviceapi.h), checked 2026-12-15.
 */
final class Com {
	private Com() {
	}

	static final Linker LINKER = Linker.nativeLinker();
	private static final Map<String, MethodHandle> HANDLES = new ConcurrentHashMap<>();
	private static final Map<String, SymbolLookup> LIBS = new ConcurrentHashMap<>();

	static boolean windows() {
		return System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win");
	}

	private static MethodHandle handle(int argCount, Object[] args, boolean withThis) {
		StringBuilder key = new StringBuilder(withThis ? "T" : "F");
		MemoryLayout[] layouts = new MemoryLayout[args.length + (withThis ? 1 : 0)];
		int k = 0;
		if (withThis) {
			layouts[k++] = ValueLayout.ADDRESS;
		}
		for (Object a : args) {
			MemoryLayout l;
			if (a instanceof MemorySegment) {
				l = ValueLayout.ADDRESS;
				key.append('p');
			} else if (a instanceof Long) {
				l = ValueLayout.JAVA_LONG;
				key.append('j');
			} else {
				l = ValueLayout.JAVA_INT;
				key.append('i');
			}
			layouts[k++] = l;
		}
		return HANDLES.computeIfAbsent(key.toString(),
				s -> LINKER.downcallHandle(FunctionDescriptor.of(ValueLayout.JAVA_INT, layouts)));
	}

	/** Calls method {@code index} of the COM object {@code obj} (0 QueryInterface, 1 AddRef, 2 Release, ...). */
	static int call(MemorySegment obj, int index, Object... args) {
		MemorySegment vtbl = obj.reinterpret(8).get(ValueLayout.ADDRESS, 0).reinterpret(8L * (index + 1));
		MemorySegment fn = vtbl.getAtIndex(ValueLayout.ADDRESS, index);
		Object[] all = new Object[args.length + 2];
		all[0] = fn;
		all[1] = obj;
		System.arraycopy(args, 0, all, 2, args.length);
		try {
			return (int) handle(args.length, args, true).invokeWithArguments(all);
		} catch (Throwable t) {
			throw new IllegalStateException(t);
		}
	}

	/** Calls an exported function of a system DLL. */
	static int fn(String dll, String name, Object... args) {
		SymbolLookup lib = LIBS.computeIfAbsent(dll, d -> SymbolLookup.libraryLookup(d, Arena.global()));
		MemorySegment f = lib.find(name).orElseThrow(() -> new IllegalStateException(dll + "!" + name + " not found"));
		Object[] all = new Object[args.length + 1];
		all[0] = f;
		System.arraycopy(args, 0, all, 1, args.length);
		try {
			return (int) handle(args.length, args, false).invokeWithArguments(all);
		} catch (Throwable t) {
			throw new IllegalStateException(t);
		}
	}

	static void release(MemorySegment obj) {
		if (obj != null && !obj.equals(MemorySegment.NULL)) {
			call(obj, 2);
		}
	}

	/** Reads the pointer an out-parameter received. */
	static MemorySegment out(MemorySegment pp) {
		return pp.get(ValueLayout.ADDRESS, 0);
	}

	/** A GUID in native memory, from its text form {@code xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx}. */
	static MemorySegment guid(Arena a, String s) {
		String h = s.replace("-", "");
		MemorySegment g = a.allocate(16, 8);
		g.set(ValueLayout.JAVA_INT_UNALIGNED, 0, (int) Long.parseLong(h.substring(0, 8), 16));
		g.set(ValueLayout.JAVA_SHORT_UNALIGNED, 4, (short) Integer.parseInt(h.substring(8, 12), 16));
		g.set(ValueLayout.JAVA_SHORT_UNALIGNED, 6, (short) Integer.parseInt(h.substring(12, 16), 16));
		for (int i = 0; i < 8; i++) {
			g.set(ValueLayout.JAVA_BYTE, 8 + i, (byte) Integer.parseInt(h.substring(16 + i * 2, 18 + i * 2), 16));
		}
		return g;
	}

	/** A media-type GUID {@code XXXXXXXX-0000-0010-8000-00AA00389B71} (DEFINE_MEDIATYPE_GUID). */
	static MemorySegment mediaGuid(Arena a, int fourcc) {
		return guid(a, String.format("%08x-0000-0010-8000-00aa00389b71", fourcc));
	}

	static boolean sameGuid(MemorySegment a, MemorySegment b) {
		return MemorySegment.mismatch(a.reinterpret(16), 0, 16, b.reinterpret(16), 0, 16) < 0;
	}

	static MemorySegment wide(Arena a, String s) {
		byte[] b = (s + "\0").getBytes(StandardCharsets.UTF_16LE);
		MemorySegment m = a.allocate(b.length, 2);
		m.copyFrom(MemorySegment.ofArray(b));
		return m;
	}

	static String hr(int hr) {
		return String.format("0x%08X", hr);
	}
}
