package com.itsthejimjam.realcamera.test.harness.impl;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.context.TestDedicatedServerContext;
import com.itsthejimjam.realcamera.test.harness.context.TestSingleplayerContext;
import com.itsthejimjam.realcamera.test.harness.world.TestWorldBuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//? if >=1.19.4 {
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
//?} else
/*import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;*/
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;

/** Worlds are made by driving the game's own "Create New World" screen, as a player would. */
public final class WorldBuilderImpl implements TestWorldBuilder {
	private static final Logger LOG = LoggerFactory.getLogger("realcamera-harness");

	/** Set while a dedicated server's world is made: the create screen then writes level.dat there and stops. */
	public static volatile Path saveLevelDataTo;
	public static volatile CompletableFuture<DedicatedServer> serverFuture;

	private final ClientGameTestContext context;
	private boolean consistent = true;
	//? if >=1.19.4 {
	private Consumer<WorldCreationUiState> adjust = s -> {
	//?} else
	/*private Consumer<CreateWorldScreen> adjust = s -> {*/
	};

	public WorldBuilderImpl(ClientGameTestContext context) {
		this.context = context;
	}

	@Override
	public TestWorldBuilder setUseConsistentSettings(boolean useConsistentSettings) {
		consistent = useConsistentSettings;
		return this;
	}

	@Override
	//? if >=1.19.4 {
	public TestWorldBuilder adjustSettings(Consumer<WorldCreationUiState> settingsAdjuster) {
	//?} else
	/*public TestWorldBuilder adjustSettings(Consumer<CreateWorldScreen> settingsAdjuster) {*/
		adjust = java.util.Objects.requireNonNull(settingsAdjuster, "settingsAdjuster");
		return this;
	}

	@Override
	public TestSingleplayerContext create() {
		Lockstep.checkTestThread("create");
		if (Lockstep.serverRunning) {
			throw new IllegalStateException("Cannot create a world when a server is running");
		}
		Path dir = navigateCreateWorldScreen();
		waitForWorldLoad(context);
		MinecraftServer server = context.computeOnClient(mc -> mc.getSingleplayerServer());
		return new SingleplayerContextImpl(context, new WorldSaveImpl(context, dir), server);
	}

	@Override
	public TestDedicatedServerContext createServer(Properties serverProperties) {
		Lockstep.checkTestThread("createServer");
		if (Lockstep.serverRunning) {
			throw new IllegalStateException("Cannot create a server when a server is running");
		}
		saveLevelDataTo = Path.of(serverProperties.getProperty("level-name", "world"));
		try {
			org.apache.commons.io.FileUtils.deleteDirectory(saveLevelDataTo.toFile());
		} catch (IOException e) {
			LOG.error("Failed to clean up old dedicated server world", e);
		}
		try {
			navigateCreateWorldScreen();
		} finally {
			saveLevelDataTo = null;
		}
		DedicatedServer server = startServer(serverProperties);
		return new DedicatedServerContextImpl(context, server);
	}

	private DedicatedServer startServer(Properties custom) {
		Properties p = new Properties();
		p.setProperty("online-mode", "false");   // connections from localhost without a login
		p.setProperty("server-ip", "127.0.0.1");   // this computer only (no other network, no firewall question)
		p.setProperty("white-list", "false");   // 26.3 turned the allow list on by default; the test player is on no list
		// a free port, not 25565: another test game's server may still be closing there, or a real server running
		try (java.net.ServerSocket free = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
			p.setProperty("server-port", String.valueOf(free.getLocalPort()));
		} catch (IOException e) {
			LOG.error("No free port found, using the default", e);
		}
		p.setProperty("sync-chunk-writes", String.valueOf(System.getProperty("os.name", "").startsWith("Windows")));
		p.setProperty("spawn-protection", "0");
		p.setProperty("max-players", "1");
		p.putAll(custom);
		try (BufferedWriter w = Files.newBufferedWriter(Path.of("server.properties"))) {
			p.store(w, null);
		} catch (IOException e) {
			LOG.error("Failed to write server properties", e);
		}
		// James accepted Minecraft's EULA for these local test servers (2026-12-17). Written here, in the test run
		// folder only, right before the server starts (Fabric's run gets the same file from Loom's eula = true).
		try {
			Files.writeString(Path.of("eula.txt"), "#Written by the photomode test harness for its local test server.\neula=true\n");
		} catch (IOException e) {
			LOG.error("Failed to write eula.txt", e);
		}
		serverFuture = new CompletableFuture<>();
		new Thread(() -> {
			try {
				net.minecraft.server.Main.main(new String[0]);
			} catch (Exception e) {   // NeoForge 21.1's Main.main is declared to throw
				throw new RuntimeException(e);
			}
		}).start();
		DedicatedServer server;
		try {
			server = serverFuture.get(10, TimeUnit.SECONDS);
		} catch (InterruptedException | ExecutionException | TimeoutException e) {
			throw new RuntimeException(e);
		} finally {
			serverFuture = null;
		}
		context.waitFor(mc -> Lockstep.serverRunning && Lockstep.serverCanTakeTasks);
		return server;
	}

	private Path navigateCreateWorldScreen() {
		Path dir = context.computeOnClient(mc -> Mcx.openCreateWorld(mc, consistent, adjust));
		context.clickScreenButton("selectWorld.create");
		return dir;
	}

	/** Until the world is in and the loading screen gone (the experimental / backup questions are answered). */
	public static void waitForWorldLoad(ClientGameTestContext context) {
		for (int i = 0; i < 1200; i++) {
			if (context.computeOnClient(Mcx::experimentalWarningShown)) {
				context.clickScreenButton("gui.yes");
			}
			if (context.computeOnClient(Mcx::backupQuestionShown)) {
				context.clickScreenButton("selectWorld.backupJoinSkipButton");
			}
			if (context.computeOnClient(Mcx::worldLoaded)) {
				return;
			}
			context.waitTick();
		}
		if (!context.computeOnClient(Mcx::worldLoaded)) {
			throw new AssertionError("Timeout loading world");
		}
	}
}
