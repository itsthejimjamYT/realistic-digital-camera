package com.itsthejimjam.realcamera.test.harness.impl;

import java.util.function.Predicate;

import com.itsthejimjam.realcamera.test.harness.context.TestServerContext;

import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;
import org.apache.commons.lang3.mutable.MutableObject;

import net.minecraft.server.MinecraftServer;

public class ServerContextImpl implements TestServerContext {
	protected final MinecraftServer server;

	public ServerContextImpl(MinecraftServer server) {
		this.server = server;
	}

	@Override
	public void runCommand(String command) {
		Lockstep.checkTestThread("runCommand");
		//? if >=1.19 {
		runOnServer(s -> s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command));
		//?} else
		/*runOnServer(s -> s.getCommands().performCommand(s.createCommandSourceStack(), command));*/
	}

	@Override
	public <E extends Throwable> void runOnServer(FailableConsumer<MinecraftServer, E> action) throws E {
		if (server.isSameThread()) {
			action.accept(server);
		} else {
			Lockstep.checkTestThread("runOnServer");
			Lockstep.runOnServer(() -> action.accept(server));
		}
	}

	@Override
	public <T, E extends Throwable> T computeOnServer(FailableFunction<MinecraftServer, T, E> function) throws E {
		if (server.isSameThread()) {
			return function.apply(server);
		}
		Lockstep.checkTestThread("computeOnServer");
		MutableObject<T> result = new MutableObject<>();
		Lockstep.runOnServer(() -> result.setValue(function.apply(server)));
		return result.getValue();
	}

	@Override
	public int waitFor(Predicate<MinecraftServer> predicate) {
		return waitFor(predicate, 200);
	}

	@Override
	public int waitFor(Predicate<MinecraftServer> predicate, int timeout) {
		Lockstep.checkTestThread("waitFor");
		if (timeout == -1) {
			int waited = 0;
			while (!computeOnServer(predicate::test)) {
				waited++;
				Lockstep.nextTick();
			}
			return waited;
		}
		if (timeout <= 0) {
			throw new IllegalArgumentException("timeout must be positive");
		}
		for (int i = 0; i < timeout; i++) {
			if (computeOnServer(predicate::test)) {
				return i;
			}
			Lockstep.nextTick();
		}
		if (!computeOnServer(predicate::test)) {
			throw new AssertionError("Timed out waiting for predicate");
		}
		return timeout;
	}
}
