package com.itsthejimjam.realcamera.legacy;

import java.util.List;

/** Minecraft before 1.21.2: the mixin accessor's twin (classes in the mixin package can't be loaded as plain classes). */
public interface PostChainAccessor {
	List<PostPass> realcamera$passes();
}
