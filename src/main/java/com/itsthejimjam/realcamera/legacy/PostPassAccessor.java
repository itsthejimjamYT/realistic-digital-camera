package com.itsthejimjam.realcamera.legacy;

import java.util.Map;

/** Minecraft before 1.21.2: the mixin accessor's twin (classes in the mixin package can't be loaded as plain classes). */
public interface PostPassAccessor {
	Map<String, GpuBuffer> realcamera$customUniforms();
}
