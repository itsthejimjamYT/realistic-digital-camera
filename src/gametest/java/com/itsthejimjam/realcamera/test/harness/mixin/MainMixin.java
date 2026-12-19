package com.itsthejimjam.realcamera.test.harness.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.Main;

/** A dedicated server started inside the client must not start the timer-hack thread a second time. */
@Mixin(Main.class)
public class MainMixin {
	//? if >=1.21.11 {
	@WrapWithCondition(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;startTimerHackThread()V"))
	//?} else
	/*@WrapWithCondition(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;startTimerHackThread()V"))*/
	private static boolean pm$noSecondTimerHack() {
		return false;
	}

	/** NeoForge / Forge: the server's Main loads every mod again (ServerModLoader), which fails inside a client that
	 *  has loaded them already (NeoForge: "Cannot register new entries to DeferredRegister after RegisterEvent").
	 *  The client's loaded mods serve the server, as on Fabric. */
	//? if neoforge && >=1.21.10 {
	/*@WrapWithCondition(method = "main", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/server/loading/ServerModLoader;load(Z)V"))
	private static boolean pm$noSecondModLoading(boolean gameTestServer) {
		return false;
	}
	*///?} else if neoforge {
	/*@WrapWithCondition(method = "main", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/server/loading/ServerModLoader;load()V"))
	private static boolean pm$noSecondModLoading() {
		return false;
	}
	*///?} else if forge {
	/*@WrapWithCondition(method = "main", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/server/loading/ServerModLoader;load()V"))
	private static boolean pm$noSecondModLoading() {
		return false;
	}
	*///?}
}
