package com.itsthejimjam.realcamera.test.harness.world;

import java.util.Properties;
import java.util.function.Consumer;

import com.itsthejimjam.realcamera.test.harness.context.TestDedicatedServerContext;
import com.itsthejimjam.realcamera.test.harness.context.TestSingleplayerContext;

//? if >=1.19.4 {
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
//?} else
/*import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;*/

public interface TestWorldBuilder {
	/** Flat world, seed 1, no structures, no time / weather / mob spawning (default on). */
	TestWorldBuilder setUseConsistentSettings(boolean useConsistentSettings);
	//? if >=1.19.4 {
	TestWorldBuilder adjustSettings(Consumer<WorldCreationUiState> settingsAdjuster);
	//?} else
	/*TestWorldBuilder adjustSettings(Consumer<CreateWorldScreen> settingsAdjuster);*/
	TestSingleplayerContext create();

	default TestDedicatedServerContext createServer() {
		return createServer(new Properties());
	}

	TestDedicatedServerContext createServer(Properties serverProperties);
}
