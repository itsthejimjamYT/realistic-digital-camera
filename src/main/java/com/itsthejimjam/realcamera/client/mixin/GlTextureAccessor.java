//? if >=26.4 {
/*package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/^* The game's OpenGL texture class is closed to others since 26.4. ^/
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlTexture")
public interface GlTextureAccessor {
	@Accessor("id")
	int realcamera$id();
}
*///?}
