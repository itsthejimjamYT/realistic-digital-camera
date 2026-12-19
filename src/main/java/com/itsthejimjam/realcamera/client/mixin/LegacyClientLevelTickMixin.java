package com.itsthejimjam.realcamera.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;

import org.spongepowered.asm.mixin.Mixin;

/** Minecraft before 1.20.3: this client's world stands still when frozen, as the game's own freeze makes it later. */
@Mixin(ClientLevel.class)
public abstract class LegacyClientLevelTickMixin {
	//? if <1.20.3 {
	/*// Where the game later calls its tick rate manager's tick(): once a tick while not paused, before entities and time
	// (Minecraft.tick calls tickEntities only then, and before ClientLevel.tick; checked in 1.20.1's Minecraft.tick).
	@org.spongepowered.asm.mixin.injection.Inject(method = "tickEntities", at = @org.spongepowered.asm.mixin.injection.At("HEAD"))
	private void realcamera$stepUsed(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		PmTickRate.CLIENT.tick();
	}

	@com.llamalad7.mixinextras.injector.WrapWithCondition(method = "tick", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;tickTime()V"))
	private boolean realcamera$time(ClientLevel level) {
		return PmTickRate.CLIENT.runsNormally();
	}

	@com.llamalad7.mixinextras.injector.WrapWithCondition(method = "tickEntities", at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE",
			target = "Lnet/minecraft/client/multiplayer/ClientLevel;tickBlockEntities()V"))
	private boolean realcamera$blockEntities(ClientLevel level) {
		return PmTickRate.CLIENT.runsNormally();
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = "tickNonPassenger", at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true)
	private void realcamera$frozen(net.minecraft.world.entity.Entity e, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (PmTickRate.CLIENT.isEntityFrozen(e)) {
			ci.cancel();
		}
	}
	*///?}
	//? if <1.20.2 {
	/*/^* Before 1.20.2 a chunk that arrives is only drawn once the game rebuilds what the camera sees, which it does when the
	 *  camera enters another chunk (1.20.2 added LevelRenderer.onChunkLoaded, which queues the chunk for that; 1.20.1's
	 *  LevelRenderer has none: LOOK's riding pictures showed sky only). A floating camera (the drone) stays put while the player travels and comes back, so the chunks
	 *  around it came back unseen (1.19.2: none drawn 80 ticks after); have it rebuild for every chunk that arrives. ^/
	@org.spongepowered.asm.mixin.injection.Inject(method = "onChunkLoaded", at = @org.spongepowered.asm.mixin.injection.At("TAIL"))
	private void realcamera$chunkArrived(net.minecraft.world.level.ChunkPos pos, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (com.itsthejimjam.realcamera.client.PhotoModeSession.isDrone()) {   // the drone, away from the player
			net.minecraft.client.Minecraft.getInstance().levelRenderer.needsUpdate();
		}
	}
	*///?}
}
