package com.itsthejimjam.realcamera.test.harness.mixin;

import java.util.Map;
import java.util.Set;

import com.itsthejimjam.realcamera.test.harness.impl.Lockstep;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * NeoForge only (@Pseudo: left out where the class does not exist). On joining a server, NeoForge's client applies the
 * server's registry ids to BuiltInRegistries (unfreeze, clear, register again). With the test server in the client's
 * own process those ARE the server's registries, so that wipes the server's block tags right before it sends them, and
 * the client then fails on "Missing tag: 'minecraft:infiniburn_overworld'". The ids are the same objects: nothing to apply.
 */
@Pseudo
@Mixin(targets = "net.neoforged.neoforge.client.network.ClientPayloadHandler")
public class NeoRegistrySyncMixin {
	@WrapOperation(method = "handle(Lnet/neoforged/neoforge/network/payload/FrozenRegistrySyncCompletedPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
			at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/registries/RegistryManager;applySnapshot(Ljava/util/Map;Z)Ljava/util/Set;"))
	private static Set<?> pm$sameProcessServer(Map<?, ?> snapshots, boolean isLocalWorld, Operation<Set<?>> original) {
		return Lockstep.serverRunning ? Set.of() : original.call(snapshots, isLocalWorld);
	}
}
