package com.itsthejimjam.realcamera.legacy;

import java.util.Set;

import com.mojang.blaze3d.pipeline.RenderTarget;

import net.minecraft.resources.ResourceLocation;

/** Minecraft before 1.21.2: stand-in for the level's named pictures, of which the mod's chains use only the main one. */
public final class LevelTargetBundle implements PostChain.TargetBundle {
	public static final ResourceLocation MAIN_TARGET_ID = PostChain.MAIN_TARGET_ID;
	public static final Set<ResourceLocation> MAIN_TARGETS = Set.of(MAIN_TARGET_ID);

	public ResourceHandle<RenderTarget> main;

	public LevelTargetBundle(ResourceHandle<RenderTarget> main) {
		this.main = main;
	}

	@Override
	public void replace(ResourceLocation id, ResourceHandle<RenderTarget> handle) {
		if (!MAIN_TARGET_ID.equals(id)) {
			throw new IllegalArgumentException("no target " + id);
		}
		main = handle;
	}

	@Override
	public ResourceHandle<RenderTarget> get(ResourceLocation id) {
		return MAIN_TARGET_ID.equals(id) ? main : null;
	}
}
