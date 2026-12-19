package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;

/**
 * Minecraft before 1.20.3 (no tick rate manager): the client's tick length, as Minecraft.getTickTargetMillis gives
 * it later: at least the client's tick rate (legacy/TickRateManager). From Photomode, without its replay timeline.
 */
@Mixin(targets = "net.minecraft.client.Timer")
public abstract class LegacyTimerMixin {
	//? if <1.20.3 {
	/*@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "advanceTime", at = @org.spongepowered.asm.mixin.injection.At(value = "FIELD",
			target = "Lnet/minecraft/client/Timer;msPerTick:F"))
	private float realcamera$tickLength(float ms) {
		var rate = PmTickRate.CLIENT;
		if (net.minecraft.client.Minecraft.getInstance().level != null && rate.runsNormally()) {
			ms = Math.max(ms, rate.millisPerTick());
		}
		return ms;
	}
	*///?}
}
