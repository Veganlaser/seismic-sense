package com.seismicsense.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.PriorityQueue;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Seismic sense. Vibrations start where something touches the ground and
 * travel block by block through connected solid terrain (a shortest-path
 * flood fill), lighting up the surfaces they pass. Soft materials slow and
 * weaken them; air and water stop them. Pure game logic, no rendering, so it
 * ports between Minecraft versions with few changes.
 */
public final class PulseTracker {
	/** Face order used everywhere: down, up, north, south, west, east. */
	static final int[][] FACE_OFFSETS = {
			{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
	};

	/** What kind of thing a revealed block is; the renderer styles each differently. */
	public static final int KIND_SOLID = 0;    // you can stand on / bump into it
	public static final int KIND_PASSABLE = 1; // grass, flowers, bushes: you walk straight through
	public static final int KIND_FLUID = 2;    // water, lava

	/**
	 * Floats per box in {@link #snapshotBoxes()}:
	 * x0, y0, z0, x1, y1, z1, faceMask, alpha, kind, originX, originY, originZ, ripplePhase.
	 */
	public static final int SNAPSHOT_STRIDE = 13;

	/** Complex shapes (e.g. stairs, walls) can be made of several boxes; cap it. */
	private static final int MAX_BOXES_PER_BLOCK = 8;

	private static final List<Pulse> PULSES = new ArrayList<>();
	private static final Long2ObjectOpenHashMap<Reveal> REVEALED = new Long2ObjectOpenHashMap<>();

	private static long lastHeartbeatMs = 0L;
	private static long lastStompMs = 0L;
	private static boolean wasSneaking = false;
	/** Set when the stomp key is pressed; handled on the next tick. */
	private static boolean stompRequested = false;
	/** The world the revealed blocks belong to. */
	private static ClientLevel lastLevel = null;
	/** 1 = feet firmly on the ground, 0 = airborne (sense fades out). */
	private static float groundContact = 1f;

	private PulseTracker() {
	}

	/** Called when the stomp key is pressed. */
	public static synchronized void requestStomp() {
		stompRequested = true;
	}

	public static float groundContact() {
		return groundContact;
	}

	// ------------------------------------------------------------------------
	// Input
	// ------------------------------------------------------------------------

	/** A sound happened in the world. If it came from something touching the ground, it becomes a vibration. */
	public static synchronized void addSoundPulse(double x, double y, double z, float volume, float range, SoundSource source) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		if (!feelsGround(mc.player)) return; // can't feel anything while airborne
		if (source == SoundSource.AMBIENT) return; // cave ambience etc. is airborne, not a vibration
		if (mc.player.position().distanceToSqr(x, y, z) > SeismicConfig.MAX_SOUND_DISTANCE * SeismicConfig.MAX_SOUND_DISTANCE) return;

		// The ground carries vibrations less far than air carries sound.
		float radius = (range > 0 ? range : 16f * Math.max(volume, 1f)) * 0.6f;
		float strength = Mth.clamp(0.4f + volume * 0.6f, 0.3f, 1.0f);
		if (source == SoundSource.WEATHER) {
			radius = Math.min(radius, 3f); // raindrops: tiny ripples everywhere
			strength *= 0.35f;
		}
		radius = Mth.clamp(radius, SeismicConfig.MIN_PULSE_RADIUS, SeismicConfig.MAX_PULSE_RADIUS);

		addGroundPulse(mc.level, x, y, z, radius, strength);
	}

	/**
	 * Start a vibration at the ground directly under (x, y, z). Returns false if
	 * there's no solid ground within a few blocks below (something in mid-air).
	 */
	private static boolean addGroundPulse(ClientLevel level, double x, double y, double z, float radius, float strength) {
		int bx = Mth.floor(x), bz = Mth.floor(z), top = Mth.floor(y);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int groundY = Integer.MIN_VALUE;
		for (int dy = 0; dy <= 3; dy++) {
			p.set(bx, top - dy, bz);
			if (conducts(level, level.getBlockState(p), p)) {
				groundY = top - dy;
				break;
			}
		}
		if (groundY == Integer.MIN_VALUE) return false;

		long start = BlockPos.asLong(bx, groundY, bz);
		long now = SeismicConfig.nowMs();

		// Merge near-identical vibrations (several hits in one tick) into one.
		for (Pulse existing : PULSES) {
			if (existing.startBlock == start && now - existing.startMs < 150) {
				existing.radius = Math.max(existing.radius, radius);
				existing.strength = Math.max(existing.strength, strength);
				return true;
			}
		}

		if (PULSES.size() >= SeismicConfig.MAX_ACTIVE_PULSES) {
			// Full (rain can do this): make room by dropping the weakest vibration,
			// so lots of tiny raindrop ripples can never cancel out a stomp.
			int weakest = 0;
			for (int i = 1; i < PULSES.size(); i++) {
				if (PULSES.get(i).strength < PULSES.get(weakest).strength) weakest = i;
			}
			if (PULSES.get(weakest).strength > strength) return false; // the new one is the weakest
			PULSES.remove(weakest);
		}
		PULSES.add(new Pulse(start, x, groundY + 1.0, z, now, radius, strength));
		return true;
	}

	public static synchronized void clear() {
		PULSES.clear();
		REVEALED.clear();
	}

	// ------------------------------------------------------------------------
	// Tick: stomps, heartbeat, spread vibrations, forget faded blocks
	// ------------------------------------------------------------------------

	public static synchronized void tick(Minecraft mc) {
		if (!SeismicState.isActive()) {
			if (!PULSES.isEmpty() || !REVEALED.isEmpty()) clear();
			// Remember the current crouch state, so switching on while already
			// crouching doesn't count as a stomp.
			wasSneaking = mc.player != null && mc.player.isShiftKeyDown();
			stompRequested = false;
			return;
		}

		ClientLevel level = mc.level;
		if (level == null || mc.player == null) return;

		// New world or dimension: everything we "felt" belongs to the old one.
		if (level != lastLevel) {
			clear();
			lastLevel = level;
		}
		long now = SeismicConfig.nowMs();

		boolean grounded = feelsGround(mc.player);
		groundContact = grounded
				? Math.min(1f, groundContact + SeismicConfig.GROUND_REGAIN_PER_TICK)
				: Math.max(0f, groundContact - SeismicConfig.GROUND_LOSS_PER_TICK);

		// Stomp: a strong, wide ping. Triggered by the stomp key, and by crouching if that's enabled.
		boolean sneaking = mc.player.isShiftKeyDown();
		boolean crouchStomp = SeismicConfig.CROUCH_STOMP && sneaking && !wasSneaking;
		if ((crouchStomp || stompRequested) && grounded && now - lastStompMs >= SeismicConfig.STOMP_COOLDOWN_MS) {
			lastStompMs = now;
			addGroundPulse(level, mc.player.getX(), mc.player.getY(), mc.player.getZ(),
					SeismicConfig.STOMP_RADIUS, SeismicConfig.STOMP_STRENGTH);
		}
		stompRequested = false;
		wasSneaking = sneaking;

		// Constant faint sense of the ground right around you while standing on it.
		if (SeismicConfig.PASSIVE_SENSE && grounded && now - lastHeartbeatMs >= SeismicConfig.HEARTBEAT_INTERVAL_MS) {
			lastHeartbeatMs = now;
			addGroundPulse(level, mc.player.getX(), mc.player.getY(), mc.player.getZ(),
					SeismicConfig.HEARTBEAT_RADIUS, SeismicConfig.HEARTBEAT_STRENGTH);
		}

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos neighbor = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos scratch = new BlockPos.MutableBlockPos();

		Iterator<Pulse> it = PULSES.iterator();
		while (it.hasNext()) {
			Pulse p = it.next();
			if (spread(level, p, now, pos, neighbor, scratch)) it.remove();
		}

		// Drop blocks that have fully faded.
		var entries = REVEALED.long2ObjectEntrySet().fastIterator();
		while (entries.hasNext()) {
			Long2ObjectMap.Entry<Reveal> e = entries.next();
			if (e.getValue().alpha(now) <= 0.004f) entries.remove();
		}
	}

	/**
	 * Advance one vibration: visit every block whose travel cost is now behind
	 * the wavefront, cheapest first. Returns true when the vibration is spent.
	 */
	private static boolean spread(ClientLevel level, Pulse p, long now,
			BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos neighbor, BlockPos.MutableBlockPos scratch) {
		float front = Math.min(p.radius, (now - p.startMs) / 1000f * SeismicConfig.PULSE_SPEED);
		int budget = SeismicConfig.MAX_BLOCKS_PER_TICK;

		while (!p.queue.isEmpty() && p.queue.peek().cost <= front && budget-- > 0) {
			Node node = p.queue.poll();
			if (node.cost > p.best.get(node.pos)) continue; // a cheaper route already got here
			if (!p.visited.add(node.pos)) continue;

			int x = BlockPos.getX(node.pos), y = BlockPos.getY(node.pos), z = BlockPos.getZ(node.pos);
			pos.set(x, y, z);
			BlockState state = level.getBlockState(pos);
			float softness = softness(state);
			float s = p.strength * (1f - 0.6f * node.cost / Math.max(p.radius, 0.001f)) / softness;
			revealBlock(level, x, y, z, s, now, p, pos, scratch);

			for (int f = 0; f < 6; f++) {
				int[] o = FACE_OFFSETS[f];
				int nx = x + o[0], ny = y + o[1], nz = z + o[2];
				neighbor.set(nx, ny, nz);
				BlockState ns = level.getBlockState(neighbor);
				long nKey = BlockPos.asLong(nx, ny, nz);

				if (conducts(level, ns, neighbor)) {
					if (p.visited.contains(nKey)) continue;
					float nCost = node.cost + softness(ns);
					if (nCost <= p.radius && nCost < p.best.get(nKey) && p.best.size() < SeismicConfig.MAX_BLOCKS_PER_PULSE) {
						p.best.put(nKey, nCost);
						p.queue.add(new Node(nKey, nCost));
					}
				} else if (!ns.isAir()) {
					// Things resting on or against the ground (grass, flowers, torches,
					// water surfaces) are felt too, but don't carry the vibration on.
					revealBlock(level, nx, ny, nz, s * 0.9f, now, p, neighbor, scratch);
					neighbor.set(nx, ny, nz);
				}
			}
		}

		return p.queue.isEmpty() || now - p.startMs > 15000;
	}

	/** Can vibrations travel through this block? Anything with a solid collision shape can. */
	private static boolean conducts(ClientLevel level, BlockState state, BlockPos pos) {
		return !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
	}

	/** Travel cost per block. 1 = stone-like. Higher = dampens vibrations (shorter, fainter, blurrier). */
	private static float softness(BlockState state) {
		if (state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)) return SeismicConfig.SAND_SOFTNESS;
		if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) return SeismicConfig.SAND_SOFTNESS;
		if (state.is(BlockTags.WOOL)) return SeismicConfig.WOOL_SOFTNESS;
		if (state.is(BlockTags.LEAVES)) return SeismicConfig.LEAVES_SOFTNESS;
		return 1f;
	}

	/** Toph can't see while her feet are off the ground. */
	public static boolean feelsGround(Entity e) {
		if (e.onGround()) return true;
		Entity vehicle = e.getVehicle();
		return vehicle != null && vehicle.onGround();
	}

	// ------------------------------------------------------------------------
	// Revealing one block
	// ------------------------------------------------------------------------

	private static void revealBlock(ClientLevel level, int x, int y, int z, float strength, long now, Pulse pulse,
			BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos neighbor) {
		if (strength <= 0.02f) return;

		pos.set(x, y, z);
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return;

		// Each box is packed as 7 floats in block-local space: x0, y0, z0, x1, y1, z1, faceMask.
		float[] boxes;
		int kind;

		if (state.isCollisionShapeFullBlock(level, pos)) {
			// Ordinary full block: only the faces that touch open space.
			int mask = exposedFaces(level, x, y, z, neighbor, false);
			if (mask == 0) return; // buried: the vibration passes through, but there's nothing to see
			boxes = new float[] {0, 0, 0, 1, 1, 1, mask};
			kind = KIND_SOLID;
		} else {
			// Slabs, stairs, fences, bushes, flowers, torches...: the block's real shape.
			VoxelShape shape = state.getShape(level, pos);
			if (!shape.isEmpty()) {
				kind = state.getCollisionShape(level, pos).isEmpty() ? KIND_PASSABLE : KIND_SOLID;
				List<AABB> parts = shape.toAabbs();
				int count = Math.min(parts.size(), MAX_BOXES_PER_BLOCK);
				boxes = new float[count * 7];
				for (int i = 0; i < count; i++) {
					AABB b = parts.get(i);
					int k = i * 7;
					boxes[k] = (float) b.minX;
					boxes[k + 1] = (float) b.minY;
					boxes[k + 2] = (float) b.minZ;
					boxes[k + 3] = (float) b.maxX;
					boxes[k + 4] = (float) b.maxY;
					boxes[k + 5] = (float) b.maxZ;
					boxes[k + 6] = 63; // all six faces
				}
			} else {
				// Water and lava: the surface, at its real height, where it meets air.
				FluidState fluid = state.getFluidState();
				if (fluid.isEmpty()) return;
				float height = fluid.getHeight(level, pos);
				if (height <= 0.01f) return;
				int mask = exposedFaces(level, x, y, z, neighbor, true);
				if (mask == 0) return;
				boxes = new float[] {0, 0, 0, 1, height, 1, mask};
				kind = KIND_FLUID;
			}
		}

		long key = BlockPos.asLong(x, y, z);
		Reveal existing = REVEALED.get(key);
		if (existing != null) {
			float remaining = existing.alpha(now);
			existing.timeMs = now;
			existing.strength = Math.max(remaining, strength);
			existing.boxes = boxes;
			existing.kind = kind;
			existing.setOrigin(pulse);
			return;
		}

		if (REVEALED.size() >= SeismicConfig.MAX_REVEALED_BLOCKS) return;
		Reveal r = new Reveal(now, strength, boxes, kind);
		r.setOrigin(pulse);
		REVEALED.put(key, r);
	}

	/** Which faces of the block at x,y,z are open (to air, or to something you can walk through)? */
	private static int exposedFaces(ClientLevel level, int x, int y, int z, BlockPos.MutableBlockPos neighbor, boolean forFluid) {
		int mask = 0;
		for (int f = 0; f < 6; f++) {
			int[] o = FACE_OFFSETS[f];
			neighbor.set(x + o[0], y + o[1], z + o[2]);
			BlockState n = level.getBlockState(neighbor);
			boolean open = forFluid
					? n.getFluidState().isEmpty() && !n.isCollisionShapeFullBlock(level, neighbor)
					: !n.isCollisionShapeFullBlock(level, neighbor);
			if (open) mask |= 1 << f;
		}
		return mask;
	}

	// ------------------------------------------------------------------------
	// Snapshot for the renderer
	// ------------------------------------------------------------------------

	/** Packs every visible box as {@link #SNAPSHOT_STRIDE} floats in world space. */
	public static synchronized float[] snapshotBoxes() {
		if (REVEALED.isEmpty() || groundContact <= 0.004f) return new float[0];
		long now = SeismicConfig.nowMs();

		int total = 0;
		for (Reveal r : REVEALED.values()) total += r.boxes.length / 7;

		float[] out = new float[total * SNAPSHOT_STRIDE];
		int n = 0;
		for (Long2ObjectMap.Entry<Reveal> e : REVEALED.long2ObjectEntrySet()) {
			Reveal r = e.getValue();
			float a = r.alpha(now) * groundContact;
			if (a <= 0.004f) continue;

			// Ripples keep flowing outward from where the vibration started.
			float phase = (now - r.pulseStartMs) / 1000f * SeismicConfig.RIPPLE_SPEED;

			long key = e.getLongKey();
			float bx = BlockPos.getX(key);
			float by = BlockPos.getY(key);
			float bz = BlockPos.getZ(key);
			float[] b = r.boxes;
			for (int k = 0; k < b.length; k += 7) {
				out[n++] = bx + b[k];
				out[n++] = by + b[k + 1];
				out[n++] = bz + b[k + 2];
				out[n++] = bx + b[k + 3];
				out[n++] = by + b[k + 4];
				out[n++] = bz + b[k + 5];
				out[n++] = b[k + 6];
				out[n++] = a;
				out[n++] = r.kind;
				out[n++] = r.originX;
				out[n++] = r.originY;
				out[n++] = r.originZ;
				out[n++] = phase;
			}
		}

		if (n == out.length) return out;
		float[] trimmed = new float[n];
		System.arraycopy(out, 0, trimmed, 0, n);
		return trimmed;
	}

	// ------------------------------------------------------------------------

	private record Node(long pos, float cost) implements Comparable<Node> {
		@Override
		public int compareTo(Node other) {
			return Float.compare(cost, other.cost);
		}
	}

	private static final class Pulse {
		final long startBlock;
		final float originX, originY, originZ;
		final long startMs;
		float radius;
		float strength;
		final PriorityQueue<Node> queue = new PriorityQueue<>();
		final Long2FloatOpenHashMap best = new Long2FloatOpenHashMap();
		final LongOpenHashSet visited = new LongOpenHashSet();

		Pulse(long startBlock, double ox, double oy, double oz, long startMs, float radius, float strength) {
			this.startBlock = startBlock;
			this.originX = (float) ox;
			this.originY = (float) oy;
			this.originZ = (float) oz;
			this.startMs = startMs;
			this.radius = radius;
			this.strength = strength;
			best.defaultReturnValue(Float.MAX_VALUE);
			best.put(startBlock, 0f);
			queue.add(new Node(startBlock, 0f));
		}
	}

	private static final class Reveal {
		long timeMs;
		float strength;
		float[] boxes;
		int kind;
		float originX, originY, originZ;
		long pulseStartMs;

		Reveal(long timeMs, float strength, float[] boxes, int kind) {
			this.timeMs = timeMs;
			this.strength = strength;
			this.boxes = boxes;
			this.kind = kind;
		}

		void setOrigin(Pulse p) {
			originX = p.originX;
			originY = p.originY;
			originZ = p.originZ;
			pulseStartMs = p.startMs;
		}

		float alpha(long now) {
			long age = now - timeMs;
			long life = (long) (SeismicConfig.REVEAL_FADE_MS * (0.5f + 0.5f * Math.min(strength, 1f)));
			if (age >= life) return 0f;
			float t = 1f - age / (float) life;
			float a = strength * t * t;
			// Brief bright flash as the wavefront passes.
			if (age < 120) a *= 1f + 0.8f * (1f - age / 120f);
			return Math.min(a, 1f);
		}
	}
}
