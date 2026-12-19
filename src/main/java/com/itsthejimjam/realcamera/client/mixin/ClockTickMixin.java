package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Before 26.1: the client world moves its clock on by reading the day time and storing it back plus one; that read
 * must be the world's own clock, not the time Time / Weather shows (ClockOffsetMixin), or the shown offset is stored
 * into the clock every tick and the time runs fast. The call is on ClientLevelData from 1.21.4 (read in 1.20.4 .. 1.21.10;
 * 1.21.2 / 1.21.3 not read), on WritableLevelData before.
 */
@Mixin(ClientLevel.class)
public abstract class ClockTickMixin {
	//? if <26.1 {
	/*@com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "tickTime", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			//? if >=1.21.4 {
			/^target = "Lnet/minecraft/client/multiplayer/ClientLevel$ClientLevelData;getDayTime()J"))
			private long realcamera$rawDayTime(ClientLevel.ClientLevelData data, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
			^///?} else {
			target = "Lnet/minecraft/world/level/storage/WritableLevelData;getDayTime()J"))
	private long realcamera$rawDayTime(net.minecraft.world.level.storage.WritableLevelData data,
			com.llamalad7.mixinextras.injector.wrapoperation.Operation<Long> original) {
			//?}
		return com.itsthejimjam.realcamera.client.TimeWeather.raw(() -> original.call(data));
	}
	*///?}
}
