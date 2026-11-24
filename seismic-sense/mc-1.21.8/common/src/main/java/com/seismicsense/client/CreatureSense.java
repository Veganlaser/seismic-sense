package com.seismicsense.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.PlayerTeam;

/**
 * Which creatures you can sense, and how they're coloured.
 *
 * <p>A creature is <b>detected</b> the first time you feel it, which means
 * both of you are on the ground within range. After that it <b>stays
 * highlighted</b>, even if it jumps, flies, swims or you lose ground contact,
 * until it leaves the area, dies, or you switch seismic sense off.
 *
 * <p>Detected creatures get Minecraft's own glowing outline (like the Glowing
 * effect, visible through walls, only on your screen). Players glow in their
 * Locator Bar colour, the same colour as their dot on the bar above the
 * hotbar; mobs glow in the normal glow colour.
 */
public final class CreatureSense {
	/** Entity id -> when it was first detected (ms). */
	private static final Int2LongOpenHashMap DETECTED = new Int2LongOpenHashMap();
	/** Entity id -> glow colour (0xRRGGBB), refreshed every tick for detected creatures. */
	private static final Int2IntOpenHashMap GLOW_COLORS = new Int2IntOpenHashMap();
	/** True while we're asking the game for a team colour, so our own mixin doesn't answer itself. */
	private static boolean computingColor = false;
	private static net.minecraft.client.multiplayer.ClientLevel lastLevel = null;

	private CreatureSense() {
	}

	public static void clear() {
		DETECTED.clear();
		GLOW_COLORS.clear();
	}

	// ------------------------------------------------------------------------
	// Detection (runs every client tick)
	// ------------------------------------------------------------------------

	public static void tick(Minecraft mc) {
		if (!SeismicState.isActive() || mc.level == null || mc.player == null) {
			if (!DETECTED.isEmpty()) clear();
			return;
		}

		// Entity ids are only meaningful within one world.
		if (mc.level != lastLevel) {
			clear();
			lastLevel = mc.level;
		}

		double range = SeismicConfig.ENTITY_SENSE_RANGE;
		double keepRange = range * SeismicConfig.DETECTED_KEEP_RANGE_FACTOR;
		long now = SeismicConfig.nowMs();

		// New detections: you and they are both touching the ground.
		if (PulseTracker.feelsGround(mc.player)) {
			List<LivingEntity> found = mc.level.getEntitiesOfClass(LivingEntity.class,
					mc.player.getBoundingBox().inflate(range),
					e -> e != mc.player && e.isAlive() && PulseTracker.feelsGround(e)
							&& e.distanceToSqr(mc.player) <= range * range);
			for (LivingEntity e : found) {
				if (!DETECTED.containsKey(e.getId())) DETECTED.put(e.getId(), now);
			}
		}

		// Forget creatures that died, unloaded, or left the area.
		IntArrayList gone = new IntArrayList();
		for (int id : DETECTED.keySet()) {
			Entity e = mc.level.getEntity(id);
			if (!(e instanceof LivingEntity living) || !living.isAlive()
					|| e.distanceToSqr(mc.player) > keepRange * keepRange) {
				gone.add(id);
			}
		}
		for (int i = 0; i < gone.size(); i++) DETECTED.remove(gone.getInt(i));

		// Work out each detected creature's glow colour once per tick (not every frame).
		GLOW_COLORS.clear();
		if (DETECTED.isEmpty() && !SeismicConfig.SELF_OUTLINE) return;
		Map<UUID, Integer> locatorColors = readLocatorColors(mc);
		if (SeismicConfig.SELF_OUTLINE) {
			// You, in your own Locator Bar colour (team colour or the automatic one;
			// the server doesn't send you your own custom /waypoint colour).
			int self = SeismicConfig.SELF_CUSTOM_COLOR
					? SeismicConfig.SELF_COLOR
					: playerColor(mc.player, locatorColors);
			GLOW_COLORS.put(mc.player.getId(), self & 0xFFFFFF);
		}
		for (int id : DETECTED.keySet()) {
			Entity e = mc.level.getEntity(id);
			int rgb = e instanceof Player player
					? playerColor(player, locatorColors)
					: SeismicConfig.mobGlowColor();
			GLOW_COLORS.put(id, rgb & 0xFFFFFF);
		}
	}

	/** Should this entity get Minecraft's glowing outline right now? (Used by MinecraftMixin.) */
	public static boolean isSensed(Entity entity) {
		if (!SeismicConfig.ENTITY_GLOW_OUTLINE || !SeismicState.isActive()) return false;
		if (SeismicConfig.SELF_OUTLINE && entity == Minecraft.getInstance().player) return true;
		return DETECTED.containsKey(entity.getId());
	}

	/** Outline colour for a sensed entity. (Used by EntityMixin.) */
	public static int glowColor(Entity entity) {
		return GLOW_COLORS.getOrDefault(entity.getId(), SeismicConfig.mobGlowColor() & 0xFFFFFF);
	}

	/** While true, EntityMixin must leave team colours alone (we're reading the real one). */
	public static boolean isComputingColor() {
		return computingColor;
	}

	// ------------------------------------------------------------------------
	// Snapshot for the renderer
	// ------------------------------------------------------------------------

	/** Floats per creature: minX, minY, minZ, maxX, maxY, maxZ, alpha, r, g, b. */
	public static final int STRIDE = 10;

	public static float[] snapshotEntities() {
		if (!SeismicConfig.ENTITY_RINGS) return new float[0];
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || !SeismicState.isActive() || DETECTED.isEmpty()) return new float[0];

		Map<UUID, Integer> locatorColors = readLocatorColors(mc);
		double keepRange = SeismicConfig.ENTITY_SENSE_RANGE * SeismicConfig.DETECTED_KEEP_RANGE_FACTOR;
		long now = SeismicConfig.nowMs();
		double seconds = now / 1000.0;
		float beat = 0.7f + 0.3f * (float) Math.sin(seconds * Math.PI * 2 * SeismicConfig.HEARTBEAT_HZ);

		float[] out = new float[DETECTED.size() * STRIDE];
		int n = 0;
		for (var entry : DETECTED.int2LongEntrySet()) {
			Entity e = mc.level.getEntity(entry.getIntKey());
			if (!(e instanceof LivingEntity)) continue;

			double dist = Math.sqrt(e.distanceToSqr(mc.player));
			float closeness = (float) Math.max(0.0, 1.0 - dist / keepRange);
			// Fade in over a moment when first detected.
			float appear = Math.min(1f, (now - entry.getLongValue()) / 300f);
			float alpha = (SeismicConfig.DETECTED_MIN_ALPHA + (1f - SeismicConfig.DETECTED_MIN_ALPHA) * closeness) * beat * appear;

			int rgb;
			if (e instanceof Player player) {
				rgb = playerColor(player, locatorColors);
			} else {
				rgb = 0;
			}

			AABB bb = e.getBoundingBox();
			out[n++] = (float) bb.minX;
			out[n++] = (float) bb.minY;
			out[n++] = (float) bb.minZ;
			out[n++] = (float) bb.maxX;
			out[n++] = (float) bb.maxY;
			out[n++] = (float) bb.maxZ;
			out[n++] = alpha;
			if (e instanceof Player) {
				out[n++] = ((rgb >> 16) & 0xFF) / 255f;
				out[n++] = ((rgb >> 8) & 0xFF) / 255f;
				out[n++] = (rgb & 0xFF) / 255f;
			} else {
				out[n++] = SeismicConfig.ENTITY_R;
				out[n++] = SeismicConfig.ENTITY_G;
				out[n++] = SeismicConfig.ENTITY_B;
			}
		}

		if (n == out.length) return out;
		float[] trimmed = new float[n];
		System.arraycopy(out, 0, trimmed, 0, n);
		return trimmed;
	}

	// ------------------------------------------------------------------------
	// Locator Bar colours
	// ------------------------------------------------------------------------

	/**
	 * Custom Locator Bar colours the server has sent us (set with
	 * {@code /waypoint modify <player> color ...}), keyed by player UUID.
	 */
	private static Map<UUID, Integer> readLocatorColors(Minecraft mc) {
		Map<UUID, Integer> colors = new HashMap<>();
		ClientPacketListener connection = mc.getConnection();
		if (connection == null) return colors;
		try {
			connection.getWaypointManager().forEachWaypoint(mc.player, waypoint ->
					waypoint.id().left().ifPresent(uuid ->
							waypoint.icon().color.ifPresent(color -> colors.put(uuid, color))));
		} catch (RuntimeException ignored) {
			// If the waypoint system isn't available, everyone just gets their default colour.
		}
		return colors;
	}

	/**
	 * A player's Locator Bar colour, worked out the same way the game does:
	 * a custom /waypoint colour if one is set, otherwise their team colour,
	 * otherwise the automatic colour made from their UUID.
	 */
	private static int playerColor(Player player, Map<UUID, Integer> locatorColors) {
		Integer custom = locatorColors.get(player.getUUID());
		if (custom != null) return custom & 0xFFFFFF;

		// In 26.1 a team's colour is a ChatFormatting; RESET (no colour) has a null RGB.
		// Only use it if the team actually has one; getTeamColor() then gives it as RGB.
		PlayerTeam team = player.getTeam();
		if (team != null && team.getColor().getColor() != null) {
			computingColor = true;
			try {
				return player.getTeamColor() & 0xFFFFFF;
			} finally {
				computingColor = false;
			}
		}

		// Vanilla's default: low 24 bits of the UUID hash, with brightness set to 90%.
		return ARGB.setBrightness(ARGB.color(255, player.getUUID().hashCode()), 0.9F) & 0xFFFFFF;
	}
}
