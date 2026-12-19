package com.itsthejimjam.realcamera.test.harness.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.itsthejimjam.realcamera.test.harness.TestInput;
import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.itsthejimjam.realcamera.test.harness.screenshot.TestScreenshotOptions;
import com.itsthejimjam.realcamera.test.harness.world.TestWorldBuilder;
import com.mojang.blaze3d.platform.NativeImage;

import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;
import org.apache.commons.lang3.mutable.MutableObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class ClientContextImpl implements ClientGameTestContext {
	private static int screenshotCounter = 0;

	private final InputImpl input = new InputImpl(this);

	@Override
	public void waitTick() {
		Lockstep.checkTestThread("waitTick");
		Lockstep.nextTick();
	}

	@Override
	public void waitTicks(int ticks) {
		Lockstep.checkTestThread("waitTicks");
		if (ticks < 0) {
			throw new IllegalArgumentException("ticks cannot be negative");
		}
		for (int i = 0; i < ticks; i++) {
			Lockstep.nextTick();
		}
	}

	@Override
	public int waitFor(Predicate<Minecraft> predicate) {
		return waitFor(predicate, DEFAULT_TIMEOUT);
	}

	@Override
	public int waitFor(Predicate<Minecraft> predicate, int timeout) {
		Lockstep.checkTestThread("waitFor");
		if (timeout == NO_TIMEOUT) {
			int waited = 0;
			while (!computeOnClient(predicate::test)) {
				waited++;
				Lockstep.nextTick();
			}
			return waited;
		}
		if (timeout <= 0) {
			throw new IllegalArgumentException("timeout must be positive");
		}
		for (int i = 0; i < timeout; i++) {
			if (computeOnClient(predicate::test)) {
				return i;
			}
			Lockstep.nextTick();
		}
		if (!computeOnClient(predicate::test)) {
			throw new AssertionError("Timed out waiting for predicate");
		}
		return timeout;
	}

	@Override
	public int waitForScreen(Class<? extends Screen> screenClass) {
		return screenClass == null
				? waitFor(mc -> Mcx.screen(mc) == null)
				: waitFor(mc -> screenClass.isInstance(Mcx.screen(mc)));
	}

	@Override
	public void setScreen(Supplier<Screen> screen) {
		runOnClient(mc -> Mcx.setScreen(mc, screen.get()));
	}

	@Override
	public void clickScreenButton(String translationKey) {
		runOnClient(mc -> {
			if (!Mcx.clickButton(Mcx.screen(mc), translationKey)) {
				Screen s = Mcx.screen(mc);
				throw new AssertionError("Could not find button '" + translationKey + "' in screen '"
						+ (s == null ? "null" : s.getClass().getName()) + "'");
			}
		});
	}

	@Override
	public boolean tryClickScreenButton(String translationKey) {
		return computeOnClient(mc -> Mcx.clickButton(Mcx.screen(mc), translationKey));
	}

	@Override
	public Path takeScreenshot(TestScreenshotOptions options) {
		Lockstep.checkTestThread("takeScreenshot");
		ScreenshotOptionsImpl o = (ScreenshotOptionsImpl) options;
		boolean resize = o.width > 0;
		int[] before = computeOnClient(mc -> {
			int[] prev = {Mcx.windowWidth(mc), Mcx.windowHeight(mc)};
			if (resize) {
				Mcx.resizeTarget(mc, o.width, o.height);
			}
			return prev;
		});
		try {
			CompletableFuture<Path> future = computeOnClient(mc -> {
				CompletableFuture<Path> out = new CompletableFuture<>();
				Mcx.screenshotFrame(mc, o.deltaTicks, image -> {
					try {
						out.complete(save(image, o));
					} catch (Throwable e) {
						out.completeExceptionally(e);
					}
				});
				return out;
			});
			while (!future.isDone()) {
				waitTick();   // the picture is read back some ticks later
			}
			return future.get();
		} catch (ExecutionException | InterruptedException e) {
			throw new RuntimeException(e);
		} finally {
			if (resize) {
				runOnClient(mc -> Mcx.resizeTarget(mc, before[0], before[1]));
			}
		}
	}

	private static Path save(NativeImage image, ScreenshotOptionsImpl o) {
		Path dir = o.destinationDir != null ? o.destinationDir : Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
		try {
			Files.createDirectories(dir);
		} catch (IOException e) {
			throw new AssertionError("Failed to create screenshots directory", e);
		}
		String prefix = o.counterPrefix ? String.format(Locale.ROOT, "%04d_", screenshotCounter++) : "";
		Path file = dir.resolve(prefix + o.name + ".png");
		try {
			image.writeToFile(file);
		} catch (IOException e) {
			throw new AssertionError("Failed to write screenshot file", e);
		}
		return file;
	}

	@Override
	public TestInput getInput() {
		return input;
	}

	public InputImpl input() {
		return input;
	}

	@Override
	public TestWorldBuilder worldBuilder() {
		return new WorldBuilderImpl(this);
	}

	@Override
	public void restoreDefaultGameOptions() {
		Lockstep.checkTestThread("restoreDefaultGameOptions");
		runOnClient(mc -> ((OptionsHooks) (Object) mc.options).pm$restoreDefaults());
	}

	@Override
	public <E extends Throwable> void runOnClient(FailableConsumer<Minecraft, E> action) throws E {
		Lockstep.checkTestThread("runOnClient");
		Lockstep.runOnClient(() -> action.accept(Minecraft.getInstance()));
	}

	@Override
	public <T, E extends Throwable> T computeOnClient(FailableFunction<Minecraft, T, E> function) throws E {
		Lockstep.checkTestThread("computeOnClient");
		MutableObject<T> result = new MutableObject<>();
		Lockstep.runOnClient(() -> result.setValue(function.apply(Minecraft.getInstance())));
		return result.getValue();
	}
}
