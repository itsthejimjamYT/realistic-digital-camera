package com.itsthejimjam.realcamera.legacy.foreign;

/** A native function's shape (see {@link MemoryLayout}): its result and its arguments. */
public final class FunctionDescriptor {
	final MemoryLayout result;
	final MemoryLayout[] args;

	private FunctionDescriptor(MemoryLayout result, MemoryLayout[] args) {
		this.result = result;
		this.args = args.clone();
	}

	public static FunctionDescriptor of(MemoryLayout result, MemoryLayout... args) {
		return new FunctionDescriptor(result, args);
	}
}
