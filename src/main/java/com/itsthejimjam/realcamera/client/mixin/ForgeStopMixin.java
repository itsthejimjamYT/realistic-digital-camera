package com.itsthejimjam.realcamera.client.mixin;

//? if forge || (neoforge && <1.21.11) {
/*import com.itsthejimjam.realcamera.client.Loader;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/^* Forge, and NeoForge before 1.21.11 (left out of the other mixin lists): the client-stopping moment the others have as an event. ^/
@Mixin(Minecraft.class)
public class ForgeStopMixin {
	// Fabric's CLIENT_STOPPING comes right at the start of this method too (its "Stopping!" log line)
	//? if >=26.2 {
	@Inject(method = "exitWorldAndClose", at = @At("HEAD"))
	//?} else
	/^@Inject(method = "destroy", at = @At("HEAD"))^/
	private void realcamera$stopping(CallbackInfo ci) {
		Loader.stoppingNow();
	}
}
*///?}
