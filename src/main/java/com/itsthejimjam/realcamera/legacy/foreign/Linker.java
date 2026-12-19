package com.itsthejimjam.realcamera.legacy.foreign;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;

import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.Function;
import com.sun.jna.Pointer;

/**
 * Calls into native code and back (see {@link MemoryLayout}), through JNA. Only what the recorder needs: functions that
 * return a 32-bit int (HRESULTs) with pointer, int and long arguments, and callbacks of one to three pointers returning
 * an int (the sound activation handler). 64-bit Windows has one calling convention, so none is chosen.
 */
public final class Linker {
	private static final Linker NATIVE = new Linker();
	/** Callbacks JNA must not lose: the recorder's are global and never freed. */
	private static final List<Callback> KEPT = new ArrayList<>();

	private Linker() {
	}

	public static Linker nativeLinker() {
		return NATIVE;
	}

	/** A handle taking the function's address and then its arguments, returning the int result. */
	public MethodHandle downcallHandle(FunctionDescriptor d) {
		if (!(d.result instanceof ValueLayout.OfInt)) {
			throw new UnsupportedOperationException("only int results");
		}
		try {
			return MethodHandles.lookup().findStatic(Linker.class, "call", MethodType.methodType(Object.class, Object[].class))
					.asVarargsCollector(Object[].class);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object call(Object[] all) {
		Function f = Function.getFunction(((MemorySegment) all[0]).pointer());
		Object[] args = new Object[all.length - 1];
		for (int i = 1; i < all.length; i++) {
			args[i - 1] = all[i] instanceof MemorySegment m ? m.pointer() : all[i];
		}
		return f.invokeInt(args);
	}

	public interface Up1 extends Callback {
		int callback(Pointer a);
	}

	public interface Up2 extends Callback {
		int callback(Pointer a, Pointer b);
	}

	public interface Up3 extends Callback {
		int callback(Pointer a, Pointer b, Pointer c);
	}

	/** A native function pointer that runs {@code target} (its arguments: segments; its result: int). */
	public MemorySegment upcallStub(MethodHandle target, FunctionDescriptor d, Arena arena) {
		for (MemoryLayout l : d.args) {
			if (!(l instanceof AddressLayout)) {
				throw new UnsupportedOperationException("only pointer arguments");
			}
		}
		Callback cb = switch (d.args.length) {
			case 1 -> new Up1() {
				@Override
				public int callback(Pointer a) {
					return run(target, a);
				}
			};
			case 2 -> new Up2() {
				@Override
				public int callback(Pointer a, Pointer b) {
					return run(target, a, b);
				}
			};
			case 3 -> new Up3() {
				@Override
				public int callback(Pointer a, Pointer b, Pointer c) {
					return run(target, a, b, c);
				}
			};
			default -> throw new UnsupportedOperationException(d.args.length + " arguments");
		};
		synchronized (KEPT) {
			KEPT.add(cb);
		}
		return MemorySegment.of(CallbackReference.getFunctionPointer(cb));
	}

	private static int run(MethodHandle target, Pointer... ps) {
		Object[] segs = new Object[ps.length];
		for (int i = 0; i < ps.length; i++) {
			segs[i] = MemorySegment.of(ps[i]);
		}
		try {
			return (int) target.invokeWithArguments(segs);
		} catch (Throwable t) {
			return 0x80004005;   // E_FAIL
		}
	}
}
