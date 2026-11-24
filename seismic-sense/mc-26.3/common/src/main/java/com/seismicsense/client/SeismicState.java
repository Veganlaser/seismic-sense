package com.seismicsense.client;

/**
 * Whether seismic sense is on, plus a smooth fade so the world doesn't snap to
 * black the instant you press the key.
 */
public final class SeismicState {
	private static boolean active = false;
	private static long changedAtMs = 0L;
	private static float fadeFrom = 0f;

	private SeismicState() {
	}

	public static boolean isActive() {
		return active;
	}

	/** @return the new state */
	public static boolean toggle() {
		fadeFrom = darkness();
		active = !active;
		changedAtMs = SeismicConfig.nowMs();
		if (!active) PulseTracker.clear();
		return active;
	}

	/** 0 = normal vision, 1 = full seismic-sense darkness. */
	public static float darkness() {
		float target = active ? 1f : 0f;
		float t = (SeismicConfig.nowMs() - changedAtMs) / (float) SeismicConfig.FADE_MS;
		if (t >= 1f) return target;
		if (t < 0f) t = 0f;
		float eased = t * t * (3f - 2f * t);
		return fadeFrom + (target - fadeFrom) * eased;
	}

	/** True while anything needs to be drawn (on, or still fading out). */
	public static boolean shouldRender() {
		return active || darkness() > 0.001f;
	}
}
