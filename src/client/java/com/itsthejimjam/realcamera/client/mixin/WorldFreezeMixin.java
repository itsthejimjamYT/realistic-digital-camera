package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.FilterSession;
import com.itsthejimjam.realcamera.client.Freeze;

//? if >=26.4 {
/*import net.minecraft.client.resources.model.sprite.AtlasManager;
*///?} else
import net.minecraft.client.renderer.texture.TextureManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freeze Time: the game's moving textures (water, lava, fire) stand still too. */
//? if >=26.4 {
/*@Mixin(AtlasManager.class)
*///?} else
@Mixin(TextureManager.class)
public class WorldFreezeMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void realcamera$holdTextures(CallbackInfo ci) {
		if (FilterSession.isActive() && Freeze.worldFrozen()) {
			ci.cancel();
		}
	}
}
