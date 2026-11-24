package com.seismicsense.fabric;

import net.minecraft.client.KeyMapping;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;

import com.seismicsense.client.SeismicCommon;

/** Fabric glue: everything real lives in the shared code (SeismicCommon). */
public final class SeismicFabric implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SeismicCommon.init(FabricLoader.getInstance().getConfigDir());

		KeyMapping.Category category = KeyMapping.Category.register(SeismicCommon.CATEGORY_ID);
		for (KeyMapping key : SeismicCommon.createKeys(category)) {
			KeyBindingHelper.registerKeyBinding(key);
		}

		ClientTickEvents.END_CLIENT_TICK.register(SeismicCommon::onClientTick);
	}
}
