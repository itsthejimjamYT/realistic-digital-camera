package com.itsthejimjam.realcamera.legacy.foreign;

/** The value layouts the recorder uses (see {@link MemoryLayout}). Alignment is not checked (JNA reads any address). */
public class ValueLayout extends MemoryLayout {
	ValueLayout(long size) {
		super(size);
	}

	public static final AddressLayout ADDRESS = new AddressLayout();
	public static final OfInt JAVA_INT = new OfInt(), JAVA_INT_UNALIGNED = JAVA_INT;
	public static final OfLong JAVA_LONG = new OfLong();
	public static final OfShort JAVA_SHORT = new OfShort(), JAVA_SHORT_UNALIGNED = JAVA_SHORT;
	public static final OfByte JAVA_BYTE = new OfByte();

	public static final class OfInt extends ValueLayout {
		OfInt() {
			super(4);
		}
	}

	public static final class OfLong extends ValueLayout {
		OfLong() {
			super(8);
		}
	}

	public static final class OfShort extends ValueLayout {
		OfShort() {
			super(2);
		}
	}

	public static final class OfByte extends ValueLayout {
		OfByte() {
			super(1);
		}
	}
}
