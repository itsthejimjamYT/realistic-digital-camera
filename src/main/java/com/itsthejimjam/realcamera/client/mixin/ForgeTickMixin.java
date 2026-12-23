package com.itsthejimjam.realcamera.client.mixin;

//? if forge {
/*import com.itsthejimjam.realcamera.client.Loader;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Forge only (left out of the other loaders' mixin list): the client tick start and end where Fabric's API has them
 (the start and end of Minecraft.tick). Forge's own ClientTickEvent listeners stopped being called once the game left
 its loading screen in the test client, so the mod does not rely on them. ^/
@Mixin(Minecraft.class)
public class ForgeTickMixin {
	@Inject(method = "tick", at = @At("HEAD"))
	private void realcamera$tickStart(CallbackInfo ci) {
		Loader.tickStartNow();
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private void realcamera$tickEnd(CallbackInfo ci) {
		Loader.tickEndNow();
	}
}
*///?}
