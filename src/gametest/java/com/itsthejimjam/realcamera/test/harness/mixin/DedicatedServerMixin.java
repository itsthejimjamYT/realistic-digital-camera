package com.itsthejimjam.realcamera.test.harness.mixin;

import java.util.concurrent.CompletableFuture;

import com.itsthejimjam.realcamera.test.harness.impl.WorldBuilderImpl;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.dedicated.DedicatedServer;

@Mixin(DedicatedServer.class)
public abstract class DedicatedServerMixin {
	@Inject(method = "initServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/dedicated/DedicatedServer;loadLevel()V"))
	private void pm$captured(CallbackInfoReturnable<Boolean> cir) {
		CompletableFuture<DedicatedServer> future = WorldBuilderImpl.serverFuture;
		if (future != null) {
			future.complete((DedicatedServer) (Object) this);
		}
	}

	/** The server runs inside the client's process: its executors are the client's too. */
	//? if >=1.21.11 {
	@WrapOperation(method = "stopServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;shutdownExecutors()V"))
	//?} else
	/*@WrapOperation(method = "stopServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;shutdownExecutors()V"))*/
	private void pm$keepExecutors(Operation<Void> original) {
	}
}
