package com.seismicsense.client;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;


/**
 * All the tuning knobs in one place.
 *
 * <p>The ones marked "In-game setting" can be changed from the settings screen
 * (default key: O). They take effect right away and are saved to
 * {@code .minecraft/config/seismicsense.json}. Everything else is a fixed default
 * you can still change here and rebuild.
 */
public final class SeismicConfig {
	private SeismicConfig() {
	}

	// ========================================================================
	// In-game settings (shown on the settings screen, saved to the config file)
	// ========================================================================

	/** In-game setting. Colour theme for the seismic picture (index into THEMES). */
	public static int THEME = 0;
	/** In-game setting. Blocks between ripple rings. */
	public static float RIPPLE_SPACING = 1.0f;
	/** In-game setting. How fast ripples flow outward (blocks/second). */
	public static float RIPPLE_SPEED = 2.5f;
	/** In-game setting. One-pixel block edges, like the block selection outline. */
	public static boolean PIXEL_EDGES = true;
	/** In-game setting. Dark fill on felt surfaces so objects read as solid shapes (0 = none). */
	public static float FILL_ALPHA = 0.35f;
	/** In-game setting. How dark seismic sense is (1.0 = pitch black). */
	public static float DARKNESS_ALPHA = 0.96f;

	/** In-game setting. Reach of a crouch-stomp, in blocks. */
	public static float STOMP_RADIUS = 24f;
	/** In-game setting. How fast vibrations travel through stone (blocks/second). */
	public static float PULSE_SPEED = 22f;
	/** In-game setting. How long felt blocks stay visible at full strength (ms). */
	public static long REVEAL_FADE_MS = 2200L;
	/** In-game setting. Constant faint pulse around your feet while standing on the ground. */
	public static boolean PASSIVE_SENSE = true;
	/** In-game setting. Creatures on the ground within this many blocks are detected. */
	public static double ENTITY_SENSE_RANGE = 20.0;
	/** In-game setting. Mob glow colour (index into MOB_GLOW_COLORS; 0 = match the theme). */
	public static int MOB_GLOW = 0;
	/** In-game setting. Crouching stomps. Turn off to stomp only with the stomp key (default G). */
	public static boolean CROUCH_STOMP = true;
	/** In-game setting. Give yourself the glowing outline too (visible in third-person view). */
	public static boolean SELF_OUTLINE = true;
	/** In-game setting. Your outline colour: false = your Locator Bar colour, true = SELF_COLOR below. */
	public static boolean SELF_CUSTOM_COLOR = false;
	/** In-game setting. Your custom outline colour (0xRRGGBB). */
	public static int SELF_COLOR = 0x6FF2E6;

	// ========================================================================
	// Colour themes
	// ========================================================================

	/** A look: ripple colours dimmest to brightest (one fade step each), plus the dark surface fill. */
	public record Theme(String name, int[] palette, int fill) {
	}

	public static final Theme[] THEMES = {
			new Theme("Sculk", new int[] {0x0A4A52, 0x0E7C80, 0x1FB8B5, 0x6FF2E6}, 0x031E22),
			new Theme("Moonlight", new int[] {0x404850, 0x7A8590, 0xB8C2CC, 0xF2F6FF}, 0x101418),
			new Theme("Ember", new int[] {0x4A1E0A, 0x8A3A10, 0xD9731F, 0xFFC46B}, 0x1E0C04),
			new Theme("Amethyst", new int[] {0x3A1050, 0x6A2090, 0xA94FD9, 0xE6B3FF}, 0x180626),
			new Theme("Earth", new int[] {0x1E3A12, 0x386B22, 0x63A83A, 0xB5F27A}, 0x0A1606),
	};

	public static Theme theme() {
		return THEMES[Math.floorMod(THEME, THEMES.length)];
	}

	public static int[] palette() {
		return theme().palette();
	}

	public static int fillColor() {
		return theme().fill();
	}

	/** Mob glow choices. Entry 0 means "brightest colour of the current theme". */
	public static final String[] MOB_GLOW_NAMES = {"Match theme", "White", "Red", "Gold", "Green", "Aqua"};
	private static final int[] MOB_GLOW_COLORS = {-1, 0xFFFFFF, 0xFF5555, 0xFFAA00, 0x55FF55, 0x55FFFF};

	public static int mobGlowColor() {
		int i = Math.floorMod(MOB_GLOW, MOB_GLOW_COLORS.length);
		if (MOB_GLOW_COLORS[i] >= 0) return MOB_GLOW_COLORS[i];
		int[] p = palette();
		return p[p.length - 1];
	}

	// ========================================================================
	// Fixed defaults (edit here and rebuild)
	// ========================================================================

	/** Fade time when toggling on/off. */
	public static final long FADE_MS = 600L;

	/** Smallest and largest reach of a single sound-made vibration, in blocks. */
	public static final float MIN_PULSE_RADIUS = 3f;
	public static final float MAX_PULSE_RADIUS = 22f;
	/** Sounds whose source is farther than this from you are ignored. */
	public static final double MAX_SOUND_DISTANCE = 48.0;
	/** Upper limit on vibrations alive at once (rain can make lots). */
	public static final int MAX_ACTIVE_PULSES = 24;
	/** Performance guards: blocks one vibration may visit in total, and per tick. */
	public static final int MAX_BLOCKS_PER_PULSE = 20000;
	public static final int MAX_BLOCKS_PER_TICK = 3000;

	/** How much each material dampens vibrations (stone = 1). Higher = shorter, fainter, blurrier. */
	public static final float SAND_SOFTNESS = 2.2f;   // sand, gravel, snow
	public static final float WOOL_SOFTNESS = 3.0f;
	public static final float LEAVES_SOFTNESS = 2.5f;

	public static final float STOMP_STRENGTH = 1.0f;
	public static final long STOMP_COOLDOWN_MS = 600L;

	public static final long HEARTBEAT_INTERVAL_MS = 1600L;
	public static final float HEARTBEAT_RADIUS = 4f;
	public static final float HEARTBEAT_STRENGTH = 0.35f;

	/** How fast your sense fades when your feet leave the ground, and returns when you land (per tick, 0-1). */
	public static final float GROUND_LOSS_PER_TICK = 0.12f;
	public static final float GROUND_REGAIN_PER_TICK = 0.3f;

	/** Upper limit on revealed blocks kept at once (performance guard). */
	public static final int MAX_REVEALED_BLOCKS = 14000;

	/** Edges are drawn this many palette steps dimmer than the ripples, at this relative opacity. */
	public static final int EDGE_STEPS_DIMMER = 2;
	public static final float EDGE_ALPHA = 0.8f;
	/** Thickness of creature rings (only used if ENTITY_RINGS is on), in blocks. */
	public static final float RIPPLE_THICKNESS = 0.05f;
	/** Grass, flowers, bushes: faint ripples only, no edges or fill. */
	public static final float PASSABLE_ALPHA_FACTOR = 0.5f;
	/** Water and lava: a deep blue so you can tell liquid from ground. */
	public static final int FLUID_COLOR = 0x3A7BD5;

	/** Once felt, creatures stay highlighted until farther than ENTITY_SENSE_RANGE x this factor. */
	public static final double DETECTED_KEEP_RANGE_FACTOR = 1.5;
	public static final float DETECTED_MIN_ALPHA = 0.35f;
	/** Detected creatures use Minecraft's own glowing outline. */
	public static final boolean ENTITY_GLOW_OUTLINE = true;

	/** The older "stacked rings" look for creatures. Off by default. */
	public static final boolean ENTITY_RINGS = false;
	public static final float ENTITY_R = 1.0f, ENTITY_G = 0.95f, ENTITY_B = 0.85f;
	public static final float ENTITY_RING_SPACING = 1f / 6f;
	public static final int ENTITY_RING_SEGMENTS = 16;
	public static final float HEARTBEAT_HZ = 1.1f;

	/** Clock start, so timestamps are always positive (System.nanoTime() can be negative). */
	private static final long CLOCK_START = System.nanoTime();

	/**
	 * Milliseconds since the game started, plus a large offset so that "never
	 * happened" timestamps left at 0 always count as long ago.
	 */
	public static long nowMs() {
		return (System.nanoTime() - CLOCK_START) / 1_000_000L + 1_000_000L;
	}

	// ========================================================================
	// Saving and loading the in-game settings
	// ========================================================================

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** The loader's config folder (.minecraft/config), given to us at startup. */
	private static Path configDir = Path.of("config");

	private static Path file() {
		return configDir.resolve("seismicsense.json");
	}

	/** Called once at startup by {@link SeismicCommon#init(Path)}. */
	static void setConfigDir(Path dir) {
		configDir = dir;
	}

	public static void resetToDefaults() {
		THEME = 0;
		RIPPLE_SPACING = 1.0f;
		RIPPLE_SPEED = 2.5f;
		PIXEL_EDGES = true;
		FILL_ALPHA = 0.35f;
		DARKNESS_ALPHA = 0.96f;
		STOMP_RADIUS = 24f;
		PULSE_SPEED = 22f;
		REVEAL_FADE_MS = 2200L;
		PASSIVE_SENSE = true;
		ENTITY_SENSE_RANGE = 20.0;
		MOB_GLOW = 0;
		CROUCH_STOMP = true;
		SELF_OUTLINE = true;
		SELF_CUSTOM_COLOR = false;
		SELF_COLOR = 0x6FF2E6;
	}

	public static void load() {
		Path path = file();
		if (!Files.exists(path)) {
			save(); // write the defaults so the file exists
			return;
		}
		try (Reader reader = Files.newBufferedReader(path)) {
			JsonObject j = GSON.fromJson(reader, JsonObject.class);
			if (j == null) return;
			if (j.has("theme")) THEME = j.get("theme").getAsInt();
			if (j.has("rippleSpacing")) RIPPLE_SPACING = j.get("rippleSpacing").getAsFloat();
			if (j.has("rippleSpeed")) RIPPLE_SPEED = j.get("rippleSpeed").getAsFloat();
			if (j.has("pixelEdges")) PIXEL_EDGES = j.get("pixelEdges").getAsBoolean();
			if (j.has("surfaceFill")) FILL_ALPHA = j.get("surfaceFill").getAsFloat();
			if (j.has("darkness")) DARKNESS_ALPHA = j.get("darkness").getAsFloat();
			if (j.has("stompReach")) STOMP_RADIUS = j.get("stompReach").getAsFloat();
			if (j.has("vibrationSpeed")) PULSE_SPEED = j.get("vibrationSpeed").getAsFloat();
			if (j.has("fadeTimeMs")) REVEAL_FADE_MS = j.get("fadeTimeMs").getAsLong();
			if (j.has("passiveSense")) PASSIVE_SENSE = j.get("passiveSense").getAsBoolean();
			if (j.has("creatureRange")) ENTITY_SENSE_RANGE = j.get("creatureRange").getAsDouble();
			if (j.has("mobGlow")) MOB_GLOW = j.get("mobGlow").getAsInt();
			if (j.has("crouchStomp")) CROUCH_STOMP = j.get("crouchStomp").getAsBoolean();
			if (j.has("outlineSelf")) SELF_OUTLINE = j.get("outlineSelf").getAsBoolean();
			if (j.has("selfCustomColor")) SELF_CUSTOM_COLOR = j.get("selfCustomColor").getAsBoolean();
			if (j.has("selfColor")) {
				var c = j.get("selfColor").getAsJsonPrimitive();
				SELF_COLOR = (c.isNumber() ? c.getAsInt() : Integer.parseInt(c.getAsString().replace("#", "").trim(), 16)) & 0xFFFFFF;
			}
		} catch (Exception e) {
			System.err.println("[Seismic Sense] Couldn't read config, using defaults: " + e);
			resetToDefaults();
		}
		clampAll();
	}

	/** Keep hand-edited config values in a safe range (e.g. a ring spacing of 0 would freeze the game). */
	private static void clampAll() {
		THEME = Math.floorMod(THEME, THEMES.length);
		MOB_GLOW = Math.floorMod(MOB_GLOW, MOB_GLOW_NAMES.length);
		RIPPLE_SPACING = clamp(RIPPLE_SPACING, 0.25f, 3f);
		RIPPLE_SPEED = clamp(RIPPLE_SPEED, 0f, 8f);
		FILL_ALPHA = clamp(FILL_ALPHA, 0f, 1f);
		DARKNESS_ALPHA = clamp(DARKNESS_ALPHA, 0.5f, 1f);
		STOMP_RADIUS = clamp(STOMP_RADIUS, 6f, 48f);
		PULSE_SPEED = clamp(PULSE_SPEED, 5f, 60f);
		REVEAL_FADE_MS = Math.max(500L, Math.min(8000L, REVEAL_FADE_MS));
		ENTITY_SENSE_RANGE = Math.max(6.0, Math.min(48.0, ENTITY_SENSE_RANGE));
		SELF_COLOR &= 0xFFFFFF;
	}

	private static float clamp(float v, float min, float max) {
		return Float.isNaN(v) ? min : Math.max(min, Math.min(max, v));
	}

	public static void save() {
		JsonObject j = new JsonObject();
		j.addProperty("theme", THEME);
		j.addProperty("rippleSpacing", RIPPLE_SPACING);
		j.addProperty("rippleSpeed", RIPPLE_SPEED);
		j.addProperty("pixelEdges", PIXEL_EDGES);
		j.addProperty("surfaceFill", FILL_ALPHA);
		j.addProperty("darkness", DARKNESS_ALPHA);
		j.addProperty("stompReach", STOMP_RADIUS);
		j.addProperty("vibrationSpeed", PULSE_SPEED);
		j.addProperty("fadeTimeMs", REVEAL_FADE_MS);
		j.addProperty("passiveSense", PASSIVE_SENSE);
		j.addProperty("creatureRange", ENTITY_SENSE_RANGE);
		j.addProperty("mobGlow", MOB_GLOW);
		j.addProperty("crouchStomp", CROUCH_STOMP);
		j.addProperty("outlineSelf", SELF_OUTLINE);
		j.addProperty("selfCustomColor", SELF_CUSTOM_COLOR);
		j.addProperty("selfColor", String.format("#%06X", SELF_COLOR & 0xFFFFFF));
		try {
			Files.createDirectories(file().getParent());
			try (Writer writer = Files.newBufferedWriter(file())) {
				GSON.toJson(j, writer);
			}
		} catch (Exception e) {
			System.err.println("[Seismic Sense] Couldn't save config: " + e);
		}
	}
}
