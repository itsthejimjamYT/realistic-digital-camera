package com.itsthejimjam.realcamera.test.harness.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import com.itsthejimjam.realcamera.test.harness.TestInput;
import com.itsthejimjam.realcamera.test.harness.context.ClientGameTestContext;
import com.mojang.blaze3d.platform.InputConstants;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;

public final class InputImpl implements TestInput {
	private static final Set<InputConstants.Key> DOWN = new HashSet<>();
	private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac");

	private final ClientGameTestContext context;

	public InputImpl(ClientGameTestContext context) {
		this.context = context;
	}

	/** What the game's key-state query (InputConstants.isKeyDown) answers while tests run. */
	public static boolean isKeyDown(int keyCode) {
		return DOWN.contains(Mcx.keysym(keyCode));
	}

	public void clearKeysDown() {
		for (InputConstants.Key k : new ArrayList<>(DOWN)) {
			releaseKey(k);
		}
	}

	private static InputConstants.Key bound(KeyMapping m, String action) {
		InputConstants.Key k = Mcx.boundKey(m);
		if (k == InputConstants.UNKNOWN) {
			throw new AssertionError("Cannot " + action + " binding '" + m.getName() + "' because it isn't bound to a key");
		}
		return k;
	}

	private KeyMapping mapping(Function<Options, KeyMapping> getter) {
		return context.computeOnClient(mc -> getter.apply(mc.options));
	}

	@Override
	public void holdKey(KeyMapping m) {
		holdKey(bound(m, "hold"));
	}

	@Override
	public void holdKey(Function<Options, KeyMapping> g) {
		holdKey(mapping(g));
	}

	@Override
	public void holdKey(InputConstants.Key key) {
		Lockstep.checkTestThread("holdKey");
		if (DOWN.add(key)) {
			context.runOnClient(mc -> Mcx.keyEvent(mc, key, InputConstants.PRESS));
		}
	}

	@Override
	public void holdKey(int keyCode) {
		holdKey(Mcx.keysym(keyCode));
	}

	@Override
	public void holdMouse(int button) {
		holdKey(Mcx.mouse(button));
	}

	@Override
	public void holdControl() {
		holdKey(com.itsthejimjam.realcamera.client.Input.game(MAC ? GLFW.GLFW_KEY_RIGHT_SUPER : GLFW.GLFW_KEY_LEFT_CONTROL));   // (26.3+ has its own key numbers)
	}

	@Override
	public void holdShift() {
		holdKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_LEFT_SHIFT));   // (26.3+ has its own key numbers)
	}

	@Override
	public void holdAlt() {
		holdKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_LEFT_ALT));   // (26.3+ has its own key numbers)
	}

	@Override
	public void releaseKey(KeyMapping m) {
		releaseKey(bound(m, "release"));
	}

	@Override
	public void releaseKey(Function<Options, KeyMapping> g) {
		releaseKey(mapping(g));
	}

	@Override
	public void releaseKey(InputConstants.Key key) {
		Lockstep.checkTestThread("releaseKey");
		if (DOWN.remove(key)) {
			context.runOnClient(mc -> Mcx.keyEvent(mc, key, InputConstants.RELEASE));
		}
	}

	@Override
	public void releaseKey(int keyCode) {
		releaseKey(Mcx.keysym(keyCode));
	}

	@Override
	public void releaseMouse(int button) {
		releaseKey(Mcx.mouse(button));
	}

	@Override
	public void releaseControl() {
		releaseKey(com.itsthejimjam.realcamera.client.Input.game(MAC ? GLFW.GLFW_KEY_RIGHT_SUPER : GLFW.GLFW_KEY_LEFT_CONTROL));   // (26.3+ has its own key numbers)
	}

	@Override
	public void releaseShift() {
		releaseKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_LEFT_SHIFT));   // (26.3+ has its own key numbers)
	}

	@Override
	public void releaseAlt() {
		releaseKey(com.itsthejimjam.realcamera.client.Input.game(GLFW.GLFW_KEY_LEFT_ALT));   // (26.3+ has its own key numbers)
	}

	@Override
	public void pressKey(KeyMapping m) {
		pressKey(bound(m, "press"));
	}

	@Override
	public void pressKey(Function<Options, KeyMapping> g) {
		pressKey(mapping(g));
	}

	@Override
	public void pressKey(InputConstants.Key key) {
		holdKey(key);
		releaseKey(key);
		context.waitTick();
	}

	@Override
	public void pressKey(int keyCode) {
		pressKey(Mcx.keysym(keyCode));
	}

	@Override
	public void pressMouse(int button) {
		pressKey(Mcx.mouse(button));
	}

	@Override
	public void holdKeyFor(KeyMapping m, int ticks) {
		holdKeyFor(bound(m, "hold"), ticks);
	}

	@Override
	public void holdKeyFor(Function<Options, KeyMapping> g, int ticks) {
		holdKeyFor(mapping(g), ticks);
	}

	@Override
	public void holdKeyFor(InputConstants.Key key, int ticks) {
		if (ticks < 0) {
			throw new IllegalArgumentException("ticks cannot be negative");
		}
		holdKey(key);
		context.waitTicks(ticks);
		releaseKey(key);
	}

	@Override
	public void holdKeyFor(int keyCode, int ticks) {
		holdKeyFor(Mcx.keysym(keyCode), ticks);
	}

	@Override
	public void holdMouseFor(int button, int ticks) {
		holdKeyFor(Mcx.mouse(button), ticks);
	}

	@Override
	public void typeChar(int codePoint) {
		context.runOnClient(mc -> Mcx.typeChar(mc, codePoint));
	}

	@Override
	public void typeChars(String chars) {
		context.runOnClient(mc -> chars.chars().forEach(c -> Mcx.typeChar(mc, c)));
	}

	@Override
	public void scroll(double amount) {
		scroll(0, amount);
	}

	@Override
	public void scroll(double xAmount, double yAmount) {
		context.runOnClient(mc -> Mcx.scroll(mc, xAmount, yAmount));
	}

	@Override
	public void setCursorPos(double x, double y) {
		context.runOnClient(mc -> Mcx.cursor(mc, x, y));
	}

	@Override
	public void moveCursor(double dx, double dy) {
		context.runOnClient(mc -> Mcx.cursor(mc, Mcx.cursorX(mc) + dx, Mcx.cursorY(mc) + dy));
	}

	@Override
	public void resizeWindow(int width, int height) {
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException("size must be positive");
		}
		context.runOnClient(mc -> ((WindowHooks) (Object) mc.getWindow()).pm$resize(width, height));
	}
}
