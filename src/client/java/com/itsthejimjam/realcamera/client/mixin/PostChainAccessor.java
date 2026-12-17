package com.itsthejimjam.realcamera.client.mixin;

import java.util.List;

import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Before 1.21.2 the mod's own stand-in (legacy.PostChain) implements this; no mixin there.
//? if >=1.21.2
@Mixin(PostChain.class)
public interface PostChainAccessor {
	@Accessor("passes")
	List<PostPass> realcamera$passes();
}
