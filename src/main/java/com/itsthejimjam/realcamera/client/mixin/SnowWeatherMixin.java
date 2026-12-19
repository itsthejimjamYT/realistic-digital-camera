//? if >=1.21.2 {
package com.itsthejimjam.realcamera.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.itsthejimjam.realcamera.client.TimeWeather;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;

/** GAME WEATHER "Snow": this client draws snow everywhere (picture only, the world is untouched). */
//? if >=26.2 {
@Mixin(ClientLevel.class)
//?} else
/*@Mixin(net.minecraft.client.renderer.WeatherEffectRenderer.class)*/
public abstract class SnowWeatherMixin {
	@Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
	private void realcamera$snow(/*? if <26.2 {*//*net.minecraft.world.level.Level level, *//*?}*/BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
		if (TimeWeather.forceSnow()) {
			cir.setReturnValue(Biome.Precipitation.SNOW);
		}
	}
}
//?} else {
/*package com.itsthejimjam.realcamera.client.mixin;

import com.itsthejimjam.realcamera.client.TimeWeather;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/^*
 * GAME WEATHER "Snow": this client draws snow everywhere (picture only, the world is untouched). Before 1.21.2 the
 * level renderer asks each biome itself, whether it has weather at all first.
 ^/
@Mixin(LevelRenderer.class)
public abstract class SnowWeatherMixin {
	//? if >=1.19.4 {
	@WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;hasPrecipitation()Z"))
	private boolean realcamera$any(Biome biome, Operation<Boolean> original) {
		return TimeWeather.forceSnow() || original.call(biome);
	}

	@WrapOperation(method = {"renderSnowAndRain", "tickRain"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation realcamera$snow(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
		return TimeWeather.forceSnow() ? Biome.Precipitation.SNOW : original.call(biome, pos);
	}
	//?} else {
	/^// before 1.19.4: the biome's one kind of weather, then rain where it is warm enough, else snow
	@WrapOperation(method = {"renderSnowAndRain", "tickRain"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitation()Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
	private Biome.Precipitation realcamera$snow(Biome biome, Operation<Biome.Precipitation> original) {
		return TimeWeather.forceSnow() ? Biome.Precipitation.SNOW : original.call(biome);
	}

	@WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;warmEnoughToRain(Lnet/minecraft/core/BlockPos;)Z"))
	private boolean realcamera$cold(Biome biome, BlockPos pos, Operation<Boolean> original) {
		return !TimeWeather.forceSnow() && original.call(biome, pos);
	}
	^///?}
}
*///?}
