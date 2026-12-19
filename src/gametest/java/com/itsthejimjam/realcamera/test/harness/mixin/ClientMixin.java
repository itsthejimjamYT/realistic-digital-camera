package com.itsthejimjam.realcamera.test.harness.mixin;

import com.itsthejimjam.realcamera.test.harness.impl.Lockstep;
import com.itsthejimjam.realcamera.test.harness.impl.Mcx;
import com.itsthejimjam.realcamera.test.harness.impl.Runner;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;

/**
 * The client side of the lockstep: one tick per frame at most, and between the task queue and the tick the client
 * waits for the test thread's turn. Also starts the tests (first tick with no loading overlay).
 * World loading and leaving a world wait in a loop of their own: the test thread gets its turn there too, and they
 * are never started inside a task of the test thread (they would wait for it).
 */
@Mixin(Minecraft.class)
public class ClientMixin {
	@Unique
	private boolean pm$started;
	@Unique
	private Runnable pm$later;

	@WrapMethod(method = "run")
	private void pm$run(Operation<Void> original) throws Throwable {
		if (Lockstep.clientRunning) {
			throw new IllegalStateException("Client is already running");
		}
		Lockstep.clientRunning = true;
		Lockstep.register();
		try {
			original.call();
		} finally {
			Lockstep.clientEnded();
			if (Lockstep.testFailure != null) {
				throw Lockstep.testFailure;   // the game then ends with an error: the run is not green
			}
		}
	}

	@Inject(method = "emergencySave", at = @At("HEAD"))
	private void pm$crashed(CallbackInfo ci) {
		Lockstep.setCrashed();
		Lockstep.clientEnded();
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void pm$start(CallbackInfo ci) {
		if (!pm$started && Mcx.overlayGone((Minecraft) (Object) this)) {
			pm$started = true;
			Runner.start();
		}
	}

	/** At most one tick a frame: no catching up, so one test tick is one game tick. */
	//? if >=26.1 {
	@ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceGameTime(J)I"))
	//?} else if >=1.21 {
	/*@ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/DeltaTracker$Timer;advanceTime(JZ)I"))
	*///?} else
	/*@ModifyExpressionValue(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Timer;advanceTime(J)I"))*/
	private int pm$oneTick(int ticks, @Share("pm$ticks") LocalIntRef shared) {
		int one = Math.min(ticks, 1);
		shared.set(one);
		return one;
	}

	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runAllTasks()V", shift = At.Shift.AFTER))
	private void pm$afterTasks(CallbackInfo ci, @Share("pm$ticks") LocalIntRef shared) {
		if (shared.get() > 0) {
			pm$turn();
		}
	}

	// ---- loading a world: not inside a task; the test's turn comes in its wait loop ----

	//? if >=26.1 {
	@WrapMethod(method = "doWorldLoad")
	private void pm$deferWorldLoad(net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
			net.minecraft.server.packs.repository.PackRepository packs, net.minecraft.server.WorldStem stem,
			java.util.Optional<net.minecraft.world.level.gamerules.GameRules> rules, boolean newWorld, Operation<Void> original) {
		pm$deferInTask(() -> original.call(access, packs, stem, rules, newWorld));
	}
	//?} else if >=1.20.4 {
	/*@WrapMethod(method = "doWorldLoad")
	private void pm$deferWorldLoad(net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
			net.minecraft.server.packs.repository.PackRepository packs, net.minecraft.server.WorldStem stem, boolean newWorld,
			Operation<Void> original) {
		pm$deferInTask(() -> original.call(access, packs, stem, newWorld));
	}
	*///?} else if >=1.20 {
	/*@WrapMethod(method = "doWorldLoad")
	private void pm$deferWorldLoad(String name, net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
			net.minecraft.server.packs.repository.PackRepository packs, net.minecraft.server.WorldStem stem, boolean newWorld,
			Operation<Void> original) {
		pm$deferInTask(() -> original.call(name, access, packs, stem, newWorld));
	}
	*///?} else if >=1.19 {
	/*/^ 1.19 .. 1.19.2: no new-world flag (1.20.1 has it; 1.19.3 / 1.19.4 not built) ^/
	@WrapMethod(method = "doWorldLoad")
	private void pm$deferWorldLoad(String name, net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access,
			net.minecraft.server.packs.repository.PackRepository packs, net.minecraft.server.WorldStem stem, Operation<Void> original) {
		pm$deferInTask(() -> original.call(name, access, packs, stem));
	}
	*///?} else {
	/*/^ before 1.19 the loading is doLoadLevel, whose last parameter's type is not public: its two callers are deferred ^/
	@WrapMethod(method = "loadLevel")
	private void pm$deferLoadLevel(String name, Operation<Void> original) {
		pm$deferInTask(() -> original.call(name));
	}

	@WrapMethod(method = "createLevel")
	private void pm$deferCreateLevel(String name, net.minecraft.world.level.LevelSettings settings, net.minecraft.core.RegistryAccess registries,
			net.minecraft.world.level.levelgen.WorldGenSettings gen, Operation<Void> original) {
		if (com.itsthejimjam.realcamera.test.harness.impl.WorldBuilderImpl.saveLevelDataTo != null) {
			original.call(name, settings, registries, gen);   // a dedicated server's world: LevelDataMixin writes it, nothing loads
			return;
		}
		pm$deferInTask(() -> original.call(name, settings, registries, gen));
	}
	*///?}

	//? if >=1.21.9 {
	@Inject(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
	//?} else if >=1.19 {
	/*@Inject(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER))
	*///?} else
	/*@Inject(method = "doLoadLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER))*/
	private void pm$worldLoadWait(CallbackInfo ci) {
		pm$turn();
	}

	// ---- leaving a singleplayer world: the same ----

	//? if >=1.20.5 {
	@WrapMethod(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V")
	private void pm$deferDisconnect(net.minecraft.client.gui.screens.Screen screen, boolean transferring, Operation<Void> original) {
		if (Mcx.hasSingleplayerServer((Minecraft) (Object) this)) {
			pm$deferInTask(() -> original.call(screen, transferring));
		} else {
			original.call(screen, transferring);
		}
	}
	//?} else if >=1.20.4 {
	/*@WrapMethod(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;)V")
	private void pm$deferDisconnect(net.minecraft.client.gui.screens.Screen screen, Operation<Void> original) {
		if (Mcx.hasSingleplayerServer((Minecraft) (Object) this)) {
			pm$deferInTask(() -> original.call(screen));
		} else {
			original.call(screen);
		}
	}
	*///?} else {
	/*@WrapMethod(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V")
	private void pm$deferDisconnect(net.minecraft.client.gui.screens.Screen screen, Operation<Void> original) {
		if (Mcx.hasSingleplayerServer((Minecraft) (Object) this)) {
			pm$deferInTask(() -> original.call(screen));
		} else {
			original.call(screen);
		}
	}
	*///?}

	//? if >=26.1 {
	@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;renderFrame(Z)V", shift = At.Shift.AFTER))
	//?} else if >=1.21.11 {
	/*@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER))
	*///?} else if >=1.20.5 {
	/*@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER))
	*///?} else if >=1.20.4 {
	/*@Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER))
	*///?} else
	/*@Inject(method = "clearLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;runTick(Z)V", shift = At.Shift.AFTER))*/
	private void pm$disconnectWait(CallbackInfo ci) {
		pm$turn();
	}

	/** Runs {@code action} now, or, inside a task of the test thread, right after the client's next turn. */
	@Unique
	private void pm$deferInTask(Runnable action) {
		if (Lockstep.taskToRun != null) {
			pm$later = action;
		} else {
			action.run();
		}
	}

	@Unique
	private void pm$turn() {
		Lockstep.clientWaitsForTest();
		Runnable later = pm$later;
		pm$later = null;
		if (later != null) {
			later.run();
		}
	}

	@Inject(method = "getInstance", at = @At("HEAD"))
	private static void pm$notOnTestThread(CallbackInfoReturnable<Minecraft> cir) {
		if (Thread.currentThread() == Lockstep.testThread) {
			throw new IllegalStateException("Minecraft.getInstance() cannot be called from the test thread. Use runOnClient / computeOnClient");
		}
	}
}
