package com.itsthejimjam.realcamera.legacy;

/** Minecraft before 1.21.2: stand-in for a frame-graph resource: here just the thing itself. */
public final class ResourceHandle<T> {
	private T value;

	public ResourceHandle(T value) {
		this.value = value;
	}

	public T get() {
		return value;
	}
}
