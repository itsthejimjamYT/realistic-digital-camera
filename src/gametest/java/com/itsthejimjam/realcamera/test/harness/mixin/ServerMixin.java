package com.itsthejimjam.realcamera.test.harness.mixin;

import com.itsthejimjam.realcamera.test.harness.impl.Lockstep;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

/** The server side of the lockstep: after each wait for the next tick, its turn for the test thread. */
@Mixin(MinecraftServer.class)
public class ServerMixin {
	@WrapMethod(method = "runServer")
	private void pm$run(Operation<Void> original) {
		if (Lockstep.serverRunning) {
			throw new IllegalStateException("Server is already running");
		}
		Lockstep.serverRunning = true;
		Lockstep.register();
		try {
			original.call();
		} finally {
			Lockstep.serverEnded();
		}
	}

	@Inject(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;onServerCrash(Lnet/minecraft/CrashReport;)V", shift = At.Shift.AFTER))
	private void pm$crashed(CallbackInfo ci) {
		if (Lockstep.testFailure == null) {
			Lockstep.testFailure = new Throwable("The server crashed");
		}
		Minecraft.getInstance().stop();
		Lockstep.setCrashed();
		Lockstep.serverEnded();
	}

	@Inject(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;waitUntilNextTick()V", shift = At.Shift.AFTER))
	private void pm$afterWait(CallbackInfo ci) {
		Lockstep.serverWaitsForTest();
	}
}
