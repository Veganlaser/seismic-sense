package com.seismicsense.client;

import java.nio.file.Path;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/**
 * The loader-independent heart of the mod. Each loader (Fabric, NeoForge,
 * Forge) only has to:
 * <ol>
 * <li>call {@link #init(Path)} once at startup,</li>
 * <li>register the keys returned by {@link #createKeys()} (their category is
 *     the plain translation key {@link #CATEGORY} before 1.21.9),</li>
 * <li>call {@link #onClientTick(Minecraft)} at the end of every client tick.</li>
 * </ol>
 * Rendering needs nothing from the loader: it hooks Minecraft directly with
 * the mixins in {@code com.seismicsense.client.mixin}.
 */
public final class SeismicCommon {
	public static final String MOD_ID = "seismicsense";
	/** Key category (translation key; shown as "Seismic Sense" in Controls). */
	public static final String CATEGORY = "key.category.seismicsense.main";

	private static KeyMapping toggleKey;
	private static KeyMapping settingsKey;
	private static KeyMapping stompKey;
	private static boolean soundListenerAdded = false;

	private SeismicCommon() {
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	/**
	 * Call once when the mod loads (client only), passing the loader's config
	 * folder (.minecraft/config).
	 */
	public static void init(Path configDir) {
		SeismicConfig.setConfigDir(configDir);
		SeismicConfig.load();
		// SeismicRenderer loads itself on the render thread the first time the
		// world is drawn; that's the safest moment on every loader.
	}

	/** Creates the three key bindings in the given category. The loader registers them. */
	public static List<KeyMapping> createKeys() {
		toggleKey = new KeyMapping("key.seismicsense.toggle", InputConstants.Type.KEYSYM, InputConstants.KEY_V, CATEGORY);
		stompKey = new KeyMapping("key.seismicsense.stomp", InputConstants.Type.KEYSYM, InputConstants.KEY_G, CATEGORY);
		settingsKey = new KeyMapping("key.seismicsense.settings", InputConstants.Type.KEYSYM, InputConstants.KEY_O, CATEGORY);
		return List.of(toggleKey, stompKey, settingsKey);
	}

	/** Call at the end of every client tick. */
	public static void onClientTick(Minecraft client) {
		if (!soundListenerAdded && client.getSoundManager() != null) {
			soundListenerAdded = true;
			// Vanilla's subtitle system uses this same hook, so every sound that
			// actually plays in the world passes through here, along with its range.
			client.getSoundManager().addListener((sound, events, range) -> onSound(sound, range));
		}

		if (toggleKey != null) {
			while (toggleKey.consumeClick()) {
				if (client.player == null) continue;
				boolean on = SeismicState.toggle();
				client.player.displayClientMessage(Component.translatable(on ? "seismicsense.message.on" : "seismicsense.message.off"), false);
			}
			while (stompKey.consumeClick()) {
				if (SeismicState.isActive()) PulseTracker.requestStomp();
			}
			while (settingsKey.consumeClick()) {
				client.setScreen(new SeismicSettingsScreen(null));
			}
		}

		if (client.level == null || client.player == null) {
			PulseTracker.clear();
			CreatureSense.clear();
			return;
		}

		PulseTracker.tick(client);
		CreatureSense.tick(client);
	}

	private static void onSound(SoundInstance sound, float range) {
		if (!SeismicState.isActive()) return;

		try {
			if (sound.isRelative()) return; // UI clicks, music, other non-positional sounds
			SoundSource source = sound.getSource();
			if (source == SoundSource.MUSIC) return;

			float volume;
			try {
				volume = sound.getVolume();
			} catch (RuntimeException e) {
				volume = 1.0f;
			}

			PulseTracker.addSoundPulse(sound.getX(), sound.getY(), sound.getZ(), volume, range, source);
		} catch (RuntimeException ignored) {
			// A strange sound instance should never crash the game.
		}
	}
}
