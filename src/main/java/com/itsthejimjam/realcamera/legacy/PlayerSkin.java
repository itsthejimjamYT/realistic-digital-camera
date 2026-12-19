package com.itsthejimjam.realcamera.legacy;

import net.minecraft.resources.ResourceLocation;

/** Minecraft before 1.20.2: a player's skin was a texture and a model name ("default" / "slim"), not a record. */
public record PlayerSkin(ResourceLocation texture, String model) {
}
