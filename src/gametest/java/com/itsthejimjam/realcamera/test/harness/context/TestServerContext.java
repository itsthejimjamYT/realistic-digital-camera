package com.itsthejimjam.realcamera.test.harness.context;

import java.util.function.Predicate;

import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import net.minecraft.server.MinecraftServer;

/** The server's own thread, reached from the test thread. */
public interface TestServerContext {
	void runCommand(String command);
	<E extends Throwable> void runOnServer(FailableConsumer<MinecraftServer, E> action) throws E;
	<T, E extends Throwable> T computeOnServer(FailableFunction<MinecraftServer, T, E> function) throws E;
	int waitFor(Predicate<MinecraftServer> predicate);
	int waitFor(Predicate<MinecraftServer> predicate, int timeout);
}
