package com.itsthejimjam.realcamera.test.harness.context;

import java.nio.file.Path;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.itsthejimjam.realcamera.test.harness.TestInput;
import com.itsthejimjam.realcamera.test.harness.screenshot.TestScreenshotOptions;
import com.itsthejimjam.realcamera.test.harness.world.TestWorldBuilder;

import org.apache.commons.lang3.function.FailableConsumer;
import org.apache.commons.lang3.function.FailableFunction;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** What a test sees: the lockstep with the client (one call = one tick) and the client's own thread. */
public interface ClientGameTestContext {
	int NO_TIMEOUT = -1;
	int DEFAULT_TIMEOUT = 200;

	void waitTick();
	void waitTicks(int ticks);
	int waitFor(Predicate<Minecraft> predicate);
	int waitFor(Predicate<Minecraft> predicate, int timeout);
	int waitForScreen(Class<? extends Screen> screenClass);
	void setScreen(Supplier<Screen> screen);
	void clickScreenButton(String translationKey);
	boolean tryClickScreenButton(String translationKey);

	default Path takeScreenshot(String name) {
		return takeScreenshot(TestScreenshotOptions.of(name));
	}

	Path takeScreenshot(TestScreenshotOptions options);

	TestInput getInput();
	TestWorldBuilder worldBuilder();
	void restoreDefaultGameOptions();

	<E extends Throwable> void runOnClient(FailableConsumer<Minecraft, E> action) throws E;
	<T, E extends Throwable> T computeOnClient(FailableFunction<Minecraft, T, E> function) throws E;
}
