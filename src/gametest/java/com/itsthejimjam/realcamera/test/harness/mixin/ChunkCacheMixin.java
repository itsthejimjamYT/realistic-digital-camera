package com.itsthejimjam.realcamera.test.harness.mixin;

import com.itsthejimjam.realcamera.test.harness.impl.Mcx;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.multiplayer.ClientChunkCache;

/** Notes the chunk the server centres the client's chunks on (what "all chunks downloaded" is measured around). */
@Mixin(ClientChunkCache.class)
public class ChunkCacheMixin {
	@Inject(method = "updateViewCenter", at = @At("HEAD"))
	private void pm$center(int x, int z, CallbackInfo ci) {
		Mcx.viewCenterX = x;
		Mcx.viewCenterZ = z;
	}
}
