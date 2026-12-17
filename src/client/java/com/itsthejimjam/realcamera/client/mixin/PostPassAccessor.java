package com.itsthejimjam.realcamera.client.mixin;

import java.util.Map;

import com.mojang.blaze3d.buffers.GpuBuffer;

import net.minecraft.client.renderer.PostPass;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Before 1.21.2 the mod's own stand-in (legacy.PostPass) implements this; no mixin there.
//? if >=1.21.2
@Mixin(PostPass.class)
public interface PostPassAccessor {
	@Accessor("customUniforms")
	Map<String, GpuBuffer> realcamera$customUniforms();
}
