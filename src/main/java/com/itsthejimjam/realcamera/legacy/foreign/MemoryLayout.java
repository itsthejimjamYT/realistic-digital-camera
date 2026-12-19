package com.itsthejimjam.realcamera.legacy.foreign;

/**
 * Minecraft before 1.20.5 runs on Java 17, which has no java.lang.foreign: these stand-ins give the video recorder's
 * Windows calls (Com, VideoRecorder) the part of that API they use, on JNA, which every one of those Minecraft versions
 * ships (1.18.2 / 1.19.2: 5.10.0, 1.20.1: 5.12.1, 1.20.4: 5.13.0; their version json). Stonecutter points the
 * recorder's imports here before 1.20.5; from 1.20.5 these files are not built.
 */
public class MemoryLayout {
	final long size;

	MemoryLayout(long size) {
		this.size = size;
	}

	public long byteSize() {
		return size;
	}
}
