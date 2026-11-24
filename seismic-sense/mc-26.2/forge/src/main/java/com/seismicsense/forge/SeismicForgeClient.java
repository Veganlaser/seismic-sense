package com.seismicsense.forge;

import java.util.List;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

import com.seismicsense.client.SeismicCommon;
import com.seismicsense.client.SeismicSettingsScreen;

/** Forge client glue (EventBus 7 style): everything real lives in SeismicCommon. */
final class SeismicForgeClient {
	private SeismicForgeClient() {
	}

	static void init(FMLJavaModLoadingContext context) {
		SeismicCommon.init(FMLPaths.CONFIGDIR.get());

		KeyMapping.Category category = KeyMapping.Category.register(SeismicCommon.CATEGORY_ID);
		List<KeyMapping> keys = SeismicCommon.createKeys(category);

		RegisterKeyMappingsEvent.BUS.addListener(event -> {
			for (KeyMapping key : keys) event.register(key);
		});
		TickEvent.ClientTickEvent.Post.BUS.addListener(event -> SeismicCommon.onClientTick(Minecraft.getInstance()));

		// "Config" button for Seismic Sense in the Mods list.
		context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory(parent -> new SeismicSettingsScreen(parent)));
	}
}
