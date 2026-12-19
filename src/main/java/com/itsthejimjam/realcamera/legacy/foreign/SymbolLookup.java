package com.itsthejimjam.realcamera.legacy.foreign;

import java.util.Optional;

import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;

/** A system DLL's exports (see {@link MemoryLayout}). */
public final class SymbolLookup {
	private final NativeLibrary lib;

	private SymbolLookup(NativeLibrary lib) {
		this.lib = lib;
	}

	public static SymbolLookup libraryLookup(String name, Arena arena) {
		return new SymbolLookup(NativeLibrary.getInstance(name));
	}

	public Optional<MemorySegment> find(String name) {
		try {
			return Optional.of(MemorySegment.at(Pointer.nativeValue(lib.getFunction(name)), 0));
		} catch (UnsatisfiedLinkError e) {
			return Optional.empty();
		}
	}
}
