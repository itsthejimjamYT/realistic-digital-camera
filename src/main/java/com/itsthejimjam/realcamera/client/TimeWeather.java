package com.itsthejimjam.realcamera.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * The Time / Weather window (docs/zelda-ui-spec.md 3.11), the rows Minecraft can do.
 * Day time and weather are changed in the PICTURE only (this client's clock and rain
 * level): the world itself, its save and other players are untouched, and both go back
 * when photo mode closes (spec 1.4: weather back to the game's).
 */
public final class TimeWeather {
	private TimeWeather() {
	}

	/** The kinds Minecraft has (Zelda's Cloudy, Dark Clouds, Dark Rain and Ash have no Minecraft weather: hidden). */
	public static final String[] WEATHER = {"Game's", "Clear", "Rain", "Thunderstorm", "Snow"};

	// Weather effects drawn by this mod over the picture from depth (spec 3.11 defaults); session only, as in Zelda
	public static float fog, fogBright = 0.75f, fogSat, rain, snow, wind, lightning, clouds;
	public static float fogDist = 3.5f, seed = 1.0f, tintDeg = 32.0f;
	/** World direction (radians, from +X toward +Z) the camera faced when Lightning went up. */
	public static float boltAngle;
	/** Seconds of weather animation; stands still while the world is frozen. */
	private static double clock;
	private static long lastNs;

	/** Ticks added to every clock this client shows (0 = the game's own time). */
	private static long offset;
	/** HOLD DAYTIME: the shown time of day stands still. Off until asked for: the sky has to turn in a long exposure. */
	private static boolean hold = false;
	private static long heldTicks, openTicks;
	/** The time being typed (digits and one ':'), or null. */
	private static String typed;
	/** SLOW MOTION: the live world's speeds . */
	private static final String[] SLOWS = {"Off", "0.75x", "0.5x", "0.25x", "0.1x"};
	private static final float[] SLOW_RATES = {1.0f, 0.75f, 0.5f, 0.25f, 0.1f};
	private static int slow;
	private static boolean rateChanged;
	private static float rateBefore = 20.0f;
	private static int weather;
	private static float savedRain, savedThunder;

	public static long clockOffset() {
		return FilterSession.isActive() ? offset : 0L;
	}

	/** The clock this client shows for the game's {@code ticks}. */
	public static long shownTicks(long ticks) {
		if (raw) {
			return ticks;
		}
		if (hold && FilterSession.isActive()) {   // the held time of day, on the day nearest to the game's
			long t = ticks + offset;
			return t + Math.floorMod(heldTicks - t + 12000L, 24000L) - 12000L;
		}
		return ticks + clockOffset();
	}

	/** Set while the game's own clock is asked for. */
	private static boolean raw;

	/** The world's own clock, read through the shown-time hook (the game's clock tick before 26.1). */
	public static long raw(java.util.function.LongSupplier read) {
		boolean was = raw;
		raw = true;
		try {
			return read.getAsLong();
		} finally {
			raw = was;
		}
	}

	private static long gameTicks() {
		raw = true;
		try {
			return Mc.dayTime(Minecraft.getInstance().level);
		} finally {
			raw = false;
		}
	}

	static long dayTicks() {
		ClientLevel l = Minecraft.getInstance().level;
		return l == null ? 0L : Math.floorMod(Mc.dayTime(l), 24000L);
	}

	/** The game's day starts at 06:00 (tick 0). */
	public static int hour() {
		return (int) ((dayTicks() / 1000L + 6L) % 24L);
	}

	public static int minute() {
		return (int) (dayTicks() % 1000L * 60L / 1000L);
	}

	public static void setHour(int h) {
		setShown(Math.floorMod(h + 18, 24) * 1000L);
	}

	/** Shows this tick of the day (0 = 06:00). */
	private static void setShown(long want) {
		want = Math.floorMod(want, 24000L);
		offset = Math.floorMod(offset + want - dayTicks(), 24000L);
		heldTicks = Math.floorMod(want, 24000L);
	}

	/** Camera raised: the game's own time (the DAY TIME reset goes back to it). */
	public static void onOpen() {
		offset = 0L;
		hold = false;
		openTicks = dayTicks();
		heldTicks = openTicks;
		typed = null;
	}

	public static boolean holding() {
		return hold;
	}

	public static void setHold(boolean on) {
		long now = dayTicks();   // the time shown stays
		hold = on;
		setShown(now);
	}

	// ---- typing a time (spec 3.11: digits and one ':', at most 5; Enter applies HH:MM, HHMM, HMM or HH; Esc cancels)

	public static boolean typing() {
		return typed != null;
	}

	/** A key while the Time / Weather window is up; {@code overDayTime} = the pointer is on the DAY TIME row. */
	public static boolean typeKey(int key, boolean shift, boolean overDayTime) {
		boolean digit = key >= org.lwjgl.glfw.GLFW.GLFW_KEY_0 && key <= org.lwjgl.glfw.GLFW.GLFW_KEY_9
				|| key >= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0 && key <= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_9;
		boolean colon = key == org.lwjgl.glfw.GLFW.GLFW_KEY_SEMICOLON && shift;
		if (typed == null) {
			if (!(digit && overDayTime)) {
				return false;
			}
			typed = "";
		}
		if (digit || colon) {
			char c = colon ? ':' : (char) ('0' + (key >= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0 ? key - org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0
					: key - org.lwjgl.glfw.GLFW.GLFW_KEY_0));
			if (typed.length() < 5 && !(c == ':' && typed.contains(":"))) {
				typed += c;
			}
		} else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
			typed = typed.isEmpty() ? "" : typed.substring(0, typed.length() - 1);
		} else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
			applyTyped(typed);
			typed = null;
		} else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
			typed = null;
		}
		return true;
	}

	/** "18:30" for a tick of the day. */
	static String hhmm(long ticks) {
		long m = Math.floorMod(ticks, 24000L) * 60 / 1000 + 6 * 60;
		return String.format(java.util.Locale.ROOT, "%02d:%02d", m / 60 % 24, m % 60);
	}

	/** HH:MM, HHMM, HMM or HH; true when it was a time. */
	public static boolean applyTyped(String t) {
		int ticks = ticksOf(t);
		if (ticks < 0) {
			return false;
		}
		setShown(ticks);
		Toast.show("Time set to " + hhmm(ticks));
		return true;
	}

	/** The tick of the day for a typed time; -1 = not a time (said to the user). */
	static int ticksOf(String t) {
		int h = -1, m = 0;
		try {
			if (t.contains(":")) {
				String[] p = t.split(":", -1);
				h = Integer.parseInt(p[0]);
				m = p[1].isEmpty() ? 0 : Integer.parseInt(p[1]);
			} else if (t.length() == 4 || t.length() == 3) {
				h = Integer.parseInt(t.substring(0, t.length() - 2));
				m = Integer.parseInt(t.substring(t.length() - 2));
			} else if (t.length() >= 1 && t.length() <= 2) {
				h = Integer.parseInt(t);
			}
		} catch (NumberFormatException e) {
			h = -1;
		}
		if (h < 0 || h > 23 || m < 0 || m > 59) {
			Toast.show("Enter HHMM (e.g. 0530, 1234) or HH:MM");
			return -1;
		}
		// the game's day starts at 06:00 (tick 0); 1000 ticks an hour
		return Math.floorMod(h - 6, 24) * 1000 + (int) Math.ceil(m * 1000.0 / 60.0);
	}

	// ---- STEP FRAME / SLOW MOTION (single player: the server's tick manager)

	public static void step() {
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null && Freeze.worldFrozen()) {
			server.execute(() -> server.tickRateManager().stepGameIfPaused(1));
		}
	}

	/** HOLD TO UNFREEZE (James 2026-12-16, in place of STEP FRAME): time runs only while the button is held. */
	private static boolean runHeld;

	public static boolean runHeld() {
		return runHeld;
	}

	public static void holdRun(boolean down) {
		if (down && Freeze.worldFrozen()) {
			runHeld = true;
			Freeze.setWorldFrozen(false);
		} else if (!down && runHeld) {
			runHeld = false;
			Freeze.setWorldFrozen(true);
		}
	}

	public static boolean slowMotion() {
		return slow > 0;
	}

	public static void setSlowMotion(int i) {
		slow = Math.floorMod(i, SLOWS.length);
		applyRate();
	}

	private static void applyRate() {
		var server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) {
			rateChanged = false;
			//? if <1.20.3
			/*PmTickRate.forget();*/
			return;
		}
		double f = SLOW_RATES[slow];
		if (f == 1.0 && !rateChanged) {
			return;
		}
		if (!rateChanged) {
			rateBefore = server.tickRateManager().tickrate();
		}
		rateChanged = f != 1.0;
		float rate = f == 1.0 ? rateBefore : Math.max(1.0f, Math.min(10000.0f, (float) (20.0 * f)));   // the game's own lowest and highest
		server.execute(() -> server.tickRateManager().setTickRate(rate));
	}

	public static void stepHour(int dir) {
		setHour(Math.floorMod(hour() + dir, 24));
	}

	/** DAY TIME's reset: the time when the camera opened. */
	public static void resetTime() {
		setShown(openTicks);
	}

	public static int weatherIndex() {
		return weather;
	}

	public static void setWeatherIndex(int i) {
		ClientLevel l = Minecraft.getInstance().level;
		i = Math.floorMod(i, WEATHER.length);
		if (l != null && weather == 0 && i != 0) {
			savedRain = l.getRainLevel(1.0f);
			savedThunder = l.getThunderLevel(1.0f);
		}
		if (l != null && weather != 0 && i == 0) {
			var server = Minecraft.getInstance().getSingleplayerServer();
			var world = server == null ? null : server.getLevel(l.dimension());
			if (world != null) {   // the rain may have stopped or begun meanwhile
				savedRain = world.getRainLevel(1.0f);
				savedThunder = savedRain > 0.0f ? world.getThunderLevel(1.0f) / savedRain : savedThunder;   // the game's own answer is thunder x rain
			}
			l.setRainLevel(savedRain);
			l.setThunderLevel(savedThunder);
		}
		weather = i;
	}

	/** Every client tick while photo mode is up: hold the chosen weather. */
	public static void tick(Minecraft mc) {
		if (runHeld && (!FilterSession.isActive() || !SettingsPanelScreen.isOpen())) {
			holdRun(false);   // the release never reached the window (menu or photo mode closed)
		}
		if (mc.level != null && hold && FilterSession.isActive()) {
			offset = Math.floorMod(heldTicks - gameTicks(), 24000L);
		}
		if (mc.level != null && weather != 0 && FilterSession.isActive()) {
			mc.level.setRainLevel(weather >= 2 ? 1.0f : 0.0f);   // Snow: falls as rain does, drawn as snow (SnowWeatherMixin)
			mc.level.setThunderLevel(weather == 3 ? 1.0f : 0.0f);
		}
	}

	public static boolean forceSnow() {
		return weather == 4 && FilterSession.isActive();
	}

	public static void onClose() {
		runHeld = false;   // else the next tick would freeze the world with no camera up to let it go
		setWeatherIndex(0);
		offset = 0L;
		typed = null;
		setSlowMotion(0);
	}

	public static void resetPage() {
		if (Freeze.worldFrozen()) {
			Freeze.setWorldFrozen(false);
		}
		onClose();
		setShown(openTicks);
		hold = false;
		fogBright = 0.75f;
		fogDist = 3.5f;
		seed = 1.0f;
		tintDeg = 32.0f;
		clearWeather();
		fogSat = 0;
	}

	/** CLEAR WEATHER: fog, rain, snow, wind, lightning and clouds to 0. */
	public static void clearWeather() {
		fog = rain = snow = wind = lightning = clouds = 0;
	}

	public static boolean anyEffect() {
		return PhotoModeSession.studioTools() && (fog > 0.001f || rain > 0.001f || snow > 0.001f || lightning > 0.001f || clouds > 0.001f);
	}

	/** Once a frame from WeatherParams: the animation clock. */
	public static float clock() {
		long now = System.nanoTime();
		double dt = lastNs == 0 ? 0 : Math.min((now - lastNs) * 1e-9, 0.25);
		lastNs = now;
		if (!Freeze.worldFrozen()) {
			clock = (clock + dt) % 100000.0;
		}
		return (float) clock;
	}

	/** The tint's pure hue as display RGB. */
	public static float[] hueRgb() {
		float h = ((tintDeg % 360f) + 360f) % 360f / 60f;
		float x = 1f - Math.abs(h % 2f - 1f);
		return h < 1 ? new float[] {1, x, 0} : h < 2 ? new float[] {x, 1, 0} : h < 3 ? new float[] {0, 1, x}
				: h < 4 ? new float[] {0, x, 1} : h < 5 ? new float[] {x, 0, 1} : new float[] {1, 0, x};
	}

	private static void setLightning(float v) {
		if (lightning <= 0.001f && v > 0.001f) {
			var cam = Mc.camera();
			if (cam != null) {
				var f = McWorld.camForward(cam);
				boltAngle = (float) Math.atan2(f.z(), f.x());   // the shader's second axis is world +Z (view space is left-handed)
			}
		}
		lightning = v;
	}

	private static String pct(float v) {
		return SideWindow.fmt("%.0f%%", v * 100f);
	}

	/** Spec 3.11: two section tabs, Time Controls | Weather Effects. */
	private static final String[] SECTIONS = {"Time Controls", "Weather Effects"};
	private static int section;

	public static void setSection(int i) {
		section = Math.floorMod(i, SECTIONS.length);
	}

	public static List<SideWindow.Row> rows() {
		List<SideWindow.Row> r = new ArrayList<>();
		r.add(SideWindow.tabs(SECTIONS, section, TimeWeather::setSection));
		if (section == 0) {
			timeRows(r);
		} else {
			weatherRows(r);
		}
		return r;
	}

	private static void timeRows(List<SideWindow.Row> r) {
		if (Freeze.canFreeze()) {
			r.add(SideWindow.choice("FREEZE TIME", Freeze.worldFrozen() ? "Frozen" : "Running",
					d -> Freeze.setWorldFrozen(!Freeze.worldFrozen())));
		}
		boolean server = Minecraft.getInstance().getSingleplayerServer() != null;
		if (server) {
			r.add(SideWindow.button("HOLD TO UNFREEZE", runHeld ? "Running" : "Hold", () -> holdRun(true))
					.whileHeld(() -> holdRun(false)).enabled(Freeze.worldFrozen() || runHeld));
			r.add(SideWindow.choice("SLOW MOTION", SLOWS[slow], d -> setSlowMotion(slow + d))
					.options(SLOWS, slow, TimeWeather::setSlowMotion).reset(() -> setSlowMotion(0)));
		}
		String shownTime = typed != null ? (typed.isEmpty() ? "__:00" : typed + "_") : SideWindow.fmt("%02d:%02d", hour(), minute());
		r.add(SideWindow.slider(SideWindow.SLIDER, "DAY TIME", shownTime, hour() / 23.0f,
				Math.floorMod(openTicks / 1000L + 6L, 24L) / 23.0f, t -> setHour(Math.round(t * 23.0f))).grid(1.0f / 23.0f).reset(TimeWeather::resetTime));
		r.add(SideWindow.choice("HOLD DAYTIME", hold ? "On" : "Off", d -> setHold(!hold)).reset(() -> setHold(true)));
	}

	private static void weatherRows(List<SideWindow.Row> r) {
		r.add(SideWindow.choice("GAME WEATHER", WEATHER[weather], d -> setWeatherIndex(weather + d))
				.options(WEATHER, weather, TimeWeather::setWeatherIndex).reset(() -> setWeatherIndex(0)));
		r.add(SideWindow.slider(SideWindow.SLIDER, "ATMOS FOG", pct(fog), fog, 0f, v -> fog = v));
		r.add(SideWindow.slider(SideWindow.SLIDER, "FOG BRIGHTNESS", pct(fogBright), fogBright, 0.75f, v -> fogBright = v)
				.enabled(fog > 0.001f));
		r.add(SideWindow.slider(SideWindow.SLIDER, "FOG SATURATION", pct(fogSat), fogSat, 0f, v -> fogSat = v)
				.enabled(fog > 0.001f));
		r.add(SideWindow.slider(SideWindow.SLIDER, "RAIN", pct(rain), rain, 0f, v -> rain = v));
		r.add(SideWindow.slider(SideWindow.SLIDER, "SNOW", pct(snow), snow, 0f, v -> snow = v));
		r.add(SideWindow.slider(SideWindow.SLIDER, "WIND", SideWindow.fmt("%+.0f%%", wind * 100f), (wind + 1f) / 2f, 0.5f,
				v -> wind = Math.round(v * 200f) / 100f - 1f).grid(0.005f).enabled(rain > 0.001f || snow > 0.001f));
		r.add(SideWindow.slider(SideWindow.SLIDER, "LIGHTNING", pct(lightning), lightning, 0f, TimeWeather::setLightning));
		r.add(SideWindow.slider(SideWindow.SLIDER, "STORM CLOUDS", pct(clouds), clouds, 0f, v -> clouds = v));
		boolean any = anyEffect();
		r.add(SideWindow.slider(SideWindow.SLIDER, "FOG DISTANCE", SideWindow.fmt("%.1f m", fogDist), (fogDist - 0.5f) / 14.5f,
				3.0f / 14.5f, v -> fogDist = Math.round((0.5f + v * 14.5f) * 10f) / 10f).grid(0.1f / 14.5f).enabled(any));
		r.add(SideWindow.slider(SideWindow.SLIDER, "WEATHER SEED", SideWindow.fmt("%.1f", seed), seed / 20f, 1f / 20f,
				v -> seed = Math.round(v * 200f) / 10f).grid(0.005f).enabled(any));
		r.add(SideWindow.slider(SideWindow.HUE, "WEATHER TINT", SideWindow.fmt("%.0f\u00B0", tintDeg), tintDeg / 360f,
				32f / 360f, v -> tintDeg = Math.round(v * 360f)).grid(1f / 360f).enabled(any));
		r.add(SideWindow.button("CLEAR WEATHER", "Clear", TimeWeather::clearWeather).enabled(any));
	}
}
