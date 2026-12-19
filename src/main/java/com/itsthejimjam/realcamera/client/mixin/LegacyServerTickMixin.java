package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.server.MinecraftServer;

import org.spongepowered.asm.mixin.Mixin;

/** Minecraft before 1.20.3: the server follows photo mode's tick rate stand-in (legacy/TickRateManager). */
@Mixin(MinecraftServer.class)
public abstract class LegacyServerTickMixin {
	//? if <1.20.3 {
	/*/^* A tick took 50 ms everywhere in the server's loop; now as long as the tick rate says. ^/
	@org.spongepowered.asm.mixin.injection.ModifyConstant(method = "runServer", constant = @org.spongepowered.asm.mixin.injection.Constant(longValue = 50L))
	private long realcamera$tickLength(long ms) {
		return PmTickRate.SERVER.millisPerTick();
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = "tickServer", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
	private void realcamera$stepUsed(java.util.function.BooleanSupplier keepTicking, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		PmTickRate.SERVER.tick();
	}
	*///?}
}
