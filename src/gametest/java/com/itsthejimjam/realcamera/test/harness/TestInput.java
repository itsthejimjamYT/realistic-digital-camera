package com.itsthejimjam.realcamera.test.harness;

import java.util.function.Function;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

/** Keys, mouse and the cursor, fed to the game's own handlers (never to the OS). Same names as Fabric's TestInput. */
public interface TestInput {
	void holdKey(KeyMapping keyMapping);
	void holdKey(Function<Options, KeyMapping> keyMappingGetter);
	void holdKey(InputConstants.Key key);
	void holdKey(int keyCode);
	void holdMouse(int button);
	void holdControl();
	void holdShift();
	void holdAlt();

	void releaseKey(KeyMapping keyMapping);
	void releaseKey(Function<Options, KeyMapping> keyMappingGetter);
	void releaseKey(InputConstants.Key key);
	void releaseKey(int keyCode);
	void releaseMouse(int button);
	void releaseControl();
	void releaseShift();
	void releaseAlt();

	void pressKey(KeyMapping keyMapping);
	void pressKey(Function<Options, KeyMapping> keyMappingGetter);
	void pressKey(InputConstants.Key key);
	void pressKey(int keyCode);
	void pressMouse(int button);

	void holdKeyFor(KeyMapping keyMapping, int ticks);
	void holdKeyFor(Function<Options, KeyMapping> keyMappingGetter, int ticks);
	void holdKeyFor(InputConstants.Key key, int ticks);
	void holdKeyFor(int keyCode, int ticks);
	void holdMouseFor(int button, int ticks);

	void typeChar(int codePoint);
	void typeChars(String chars);
	void scroll(double amount);
	void scroll(double xAmount, double yAmount);
	void setCursorPos(double x, double y);
	void moveCursor(double deltaX, double deltaY);
	void resizeWindow(int width, int height);
}
