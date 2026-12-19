package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.server.level.ServerChunkCache;

import org.spongepowered.asm.mixin.Mixin;

/** Minecraft before 1.20.3: no random ticks or spawning while the world is frozen (legacy/TickRateManager). */
@Mixin(ServerChunkCache.class)
public abstract class LegacyChunkTickMixin {
	//? if <1.20.3 {
	/*@com.llamalad7.mixinextras.injector.WrapWithCondition(method = "tickChunks", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerLevel;tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V"))
	private boolean realcamera$randomTicks(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk, int speed) {
		return PmTickRate.SERVER.runsNormally();
	}

	@com.llamalad7.mixinextras.injector.WrapWithCondition(method = "tickChunks", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/NaturalSpawner;spawnForChunk(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnState;ZZZ)V"))
	private boolean realcamera$spawning(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk,
			net.minecraft.world.level.NaturalSpawner.SpawnState state, boolean a, boolean b, boolean c) {
		return PmTickRate.SERVER.runsNormally();
	}
	*///?}
}
