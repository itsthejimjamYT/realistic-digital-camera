package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;

/** Minecraft before 1.20.3: the server follows photo mode's tick rate stand-in (legacy/TickRateManager). */
@Mixin(MinecraftServer.class)
public abstract class LegacyServerTickMixin {
	//? if <1.20.3 {
	/*/^* A tick took 50 ms everywhere in the server's loop; now as long as the tick rate says. Not a ModifyConstant: Photomode has one
	 * here, only one of them can be, and the game did not start with both mods. At the usual rate the value is left as it comes. ^/
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "runServer",
			at = @org.spongepowered.asm.mixin.injection.At(value = "CONSTANT", args = "longValue=50"))
	private long realcamera$tickLength(long ms) {
		long ours = PmTickRate.SERVER.millisPerTick();
		return ours == 50L ? ms : ours;
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = "tickServer", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
	private void realcamera$stepUsed(java.util.function.BooleanSupplier keepTicking, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		PmTickRate.SERVER.tick();
	}
	*///?}
}
