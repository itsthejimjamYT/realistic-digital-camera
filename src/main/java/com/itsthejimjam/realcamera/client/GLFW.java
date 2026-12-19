//? if >=26.3 {
/*package com.itsthejimjam.realcamera.client;

/^*
 * Minecraft 26.3 went from GLFW to SDL. This mod keeps the GLFW numbers for keys, mouse buttons and modifiers on every
 * version (so saved hotkeys mean the same after an update); Input.java translates where they come in. The same names as
 * LWJGL's GLFW class, as far as the mod uses them.
 ^/
public final class GLFW {
	public static final int GLFW_KEY_UNKNOWN = -1;
	public static final int GLFW_MOUSE_BUTTON_LEFT = 0;
	public static final int GLFW_PRESS = 1;
	public static final int GLFW_MOD_SHIFT = 1;
	public static final int GLFW_MOUSE_BUTTON_RIGHT = 1;
	public static final int GLFW_MOD_CONTROL = 2;
	public static final int GLFW_MOUSE_BUTTON_MIDDLE = 2;
	public static final int GLFW_MOD_ALT = 4;
	public static final int GLFW_KEY_SPACE = 32;
	public static final int GLFW_KEY_PERIOD = 46;
	public static final int GLFW_KEY_0 = 48;
	public static final int GLFW_KEY_2 = 50;
	public static final int GLFW_KEY_4 = 52;
	public static final int GLFW_KEY_5 = 53;
	public static final int GLFW_KEY_6 = 54;
	public static final int GLFW_KEY_9 = 57;
	public static final int GLFW_KEY_SEMICOLON = 59;
	public static final int GLFW_KEY_A = 65;
	public static final int GLFW_KEY_B = 66;
	public static final int GLFW_KEY_C = 67;
	public static final int GLFW_KEY_D = 68;
	public static final int GLFW_KEY_E = 69;
	public static final int GLFW_KEY_F = 70;
	public static final int GLFW_KEY_G = 71;
	public static final int GLFW_KEY_H = 72;
	public static final int GLFW_KEY_I = 73;
	public static final int GLFW_KEY_J = 74;
	public static final int GLFW_KEY_K = 75;
	public static final int GLFW_KEY_L = 76;
	public static final int GLFW_KEY_O = 79;
	public static final int GLFW_KEY_P = 80;
	public static final int GLFW_KEY_Q = 81;
	public static final int GLFW_KEY_R = 82;
	public static final int GLFW_KEY_S = 83;
	public static final int GLFW_KEY_V = 86;
	public static final int GLFW_KEY_W = 87;
	public static final int GLFW_KEY_X = 88;
	public static final int GLFW_KEY_Y = 89;
	public static final int GLFW_KEY_Z = 90;
	public static final int GLFW_KEY_ESCAPE = 256;
	public static final int GLFW_KEY_ENTER = 257;
	public static final int GLFW_KEY_TAB = 258;
	public static final int GLFW_KEY_BACKSPACE = 259;
	public static final int GLFW_KEY_DELETE = 261;
	public static final int GLFW_KEY_RIGHT = 262;
	public static final int GLFW_KEY_LEFT = 263;
	public static final int GLFW_KEY_DOWN = 264;
	public static final int GLFW_KEY_UP = 265;
	public static final int GLFW_KEY_PAGE_UP = 266;
	public static final int GLFW_KEY_PAGE_DOWN = 267;
	public static final int GLFW_KEY_HOME = 268;
	public static final int GLFW_KEY_END = 269;
	public static final int GLFW_KEY_F4 = 293;
	public static final int GLFW_KEY_F6 = 295;
	public static final int GLFW_KEY_F8 = 297;
	public static final int GLFW_KEY_F9 = 298;
	public static final int GLFW_KEY_KP_0 = 320;
	public static final int GLFW_KEY_KP_9 = 329;
	public static final int GLFW_KEY_KP_DECIMAL = 330;
	public static final int GLFW_KEY_KP_ENTER = 335;
	public static final int GLFW_KEY_LEFT_SHIFT = 340;
	public static final int GLFW_KEY_LEFT_CONTROL = 341;
	public static final int GLFW_KEY_LEFT_ALT = 342;
	public static final int GLFW_KEY_LEFT_SUPER = 343;
	public static final int GLFW_KEY_RIGHT_SHIFT = 344;
	public static final int GLFW_KEY_RIGHT_CONTROL = 345;
	public static final int GLFW_KEY_RIGHT_ALT = 346;
	public static final int GLFW_KEY_RIGHT_SUPER = 347;
	public static final int GLFW_KEY_LAST = 348;

	/^* GLFW key, SDL scancode, ... ^/
	private static final int[] KEYS = {
			32, 44, 39, 52, 44, 54, 45, 45, 46, 55, 47, 56, 48, 39, 49, 30, 50, 31, 51, 32, 52, 33, 53, 34, 54,
			35, 55, 36, 56, 37, 57, 38, 59, 51, 61, 46, 65, 4, 66, 5, 67, 6, 68, 7, 69, 8, 70, 9, 71, 10, 72,
			11, 73, 12, 74, 13, 75, 14, 76, 15, 77, 16, 78, 17, 79, 18, 80, 19, 81, 20, 82, 21, 83, 22, 84, 23,
			85, 24, 86, 25, 87, 26, 88, 27, 89, 28, 90, 29, 91, 47, 92, 49, 93, 48, 96, 53, 162, 100, 256, 41,
			257, 40, 258, 43, 259, 42, 260, 73, 261, 76, 262, 79, 263, 80, 264, 81, 265, 82, 266, 75, 267, 78,
			268, 74, 269, 77, 280, 57, 281, 71, 282, 83, 283, 70, 284, 72, 290, 58, 291, 59, 292, 60, 293, 61,
			294, 62, 295, 63, 296, 64, 297, 65, 298, 66, 299, 67, 300, 68, 301, 69, 302, 104, 303, 105, 304,
			106, 305, 107, 306, 108, 307, 109, 308, 110, 309, 111, 310, 112, 311, 113, 312, 114, 313, 115, 320,
			98, 321, 89, 322, 90, 323, 91, 324, 92, 325, 93, 326, 94, 327, 95, 328, 96, 329, 97, 330, 99, 331,
			84, 332, 85, 333, 86, 334, 87, 335, 88, 336, 103, 340, 225, 341, 224, 342, 226, 343, 227, 344, 229,
			345, 228, 346, 230, 347, 231, 348, 101
	};
	private static final int[] TO_SDL = new int[GLFW_KEY_LAST + 1], FROM_SDL = new int[512];

	static {
		java.util.Arrays.fill(FROM_SDL, GLFW_KEY_UNKNOWN);
		for (int i = 0; i < KEYS.length; i += 2) {
			TO_SDL[KEYS[i]] = KEYS[i + 1];
			FROM_SDL[KEYS[i + 1]] = KEYS[i];
		}
	}

	private GLFW() {
	}

	static int toSdl(int key) {
		return key >= 0 && key <= GLFW_KEY_LAST ? TO_SDL[key] : 0;
	}

	static int fromSdl(int scancode) {
		return scancode >= 0 && scancode < FROM_SDL.length ? FROM_SDL[scancode] : GLFW_KEY_UNKNOWN;
	}

	public static int glfwGetKey(long window, int key) {
		int k = toSdl(key);
		return k != 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(k) ? 1 : 0;
	}

	public static int glfwGetMouseButton(long window, int button) {
		return org.lwjgl.sdl.SDLMouse.SDL_GetMouseState((java.nio.FloatBuffer) null, null) >> (Input.gameButton(button) - 1) & 1;
	}

	public static void glfwSetWindowSize(long window, int w, int h) {
		org.lwjgl.sdl.SDLVideo.SDL_SetWindowSize(window, w, h);
	}
}
*///?}
