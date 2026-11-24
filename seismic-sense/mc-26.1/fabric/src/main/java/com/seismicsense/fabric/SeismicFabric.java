package com.seismicsense.fabric;

import net.minecraft.client.KeyMapping;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;

import com.seismicsense.client.SeismicCommon;

/** Fabric glue: everything real lives in the shared code (SeismicCommon). */
public final class SeismicFabric implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SeismicCommon.init(FabricLoader.getInstance().getConfigDir());

		KeyMapping.Category category = KeyMapping.Category.register(SeismicCommon.CATEGORY_ID);
		for (KeyMapping key : SeismicCommon.createKeys(category)) {
			KeyMappingHelper.registerKeyMapping(key);
		}

		ClientTickEvents.END_CLIENT_TICK.register(SeismicCommon::onClientTick);
	}
}
