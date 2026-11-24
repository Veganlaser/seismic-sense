package com.seismicsense.fabric;

import com.seismicsense.client.SeismicSettingsScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Mod Menu integration: adds a Config button for Seismic Sense in Mod Menu's mod list.
 * Only loaded by Mod Menu through the "modmenu" entrypoint, so the mod still works without Mod Menu installed.
 */
public class SeismicModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return SeismicSettingsScreen::new;
	}
}
