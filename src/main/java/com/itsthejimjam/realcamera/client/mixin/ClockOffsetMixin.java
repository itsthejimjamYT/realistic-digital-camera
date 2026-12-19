package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.TimeWeather;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

//? if >=26.1
import net.minecraft.client.ClientClockManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Time / Weather: DAY TIME moves the clock this client shows, not the world's. */
//? if >=26.3 {
/*@Mixin(ClientClockManager.ClientClockInstance.class)
*///?} else if >=26.1 {
@Mixin(ClientClockManager.class)
//?} else
/*@Mixin(net.minecraft.client.multiplayer.ClientLevel.ClientLevelData.class)*/
public abstract class ClockOffsetMixin {
	//? if >=26.3 {
	/*@ModifyReturnValue(method = "totalTicks", at = @At("RETURN"))
	*///?} else if >=26.1 {
	@ModifyReturnValue(method = "getTotalTicks", at = @At("RETURN"))
	//?} else
	/*@ModifyReturnValue(method = "getDayTime", at = @At("RETURN"))*/
	private long realcamera$dayTime(long ticks) {
		return TimeWeather.shownTicks(ticks);
	}
}
