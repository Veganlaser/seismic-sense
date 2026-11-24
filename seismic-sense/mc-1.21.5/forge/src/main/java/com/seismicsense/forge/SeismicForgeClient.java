package com.seismicsense.forge;

import java.util.List;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

import com.seismicsense.client.SeismicCommon;
import com.seismicsense.client.SeismicSettingsScreen;

/**
 * Forge client glue for 1.21.5 (Forge 55, the classic EventBus: mod-bus events go
 * through the mod's event bus, game events through MinecraftForge.EVENT_BUS).
 * Everything real lives in SeismicCommon.
 */
final class SeismicForgeClient {
	private static List<KeyMapping> keys;

	private SeismicForgeClient() {
	}

	static void init(FMLJavaModLoadingContext context) {
		SeismicCommon.init(FMLPaths.CONFIGDIR.get());
		keys = SeismicCommon.createKeys();

		context.getModEventBus().addListener(SeismicForgeClient::registerKeys);
		MinecraftForge.EVENT_BUS.addListener(SeismicForgeClient::onClientTick);

		// "Config" button for Seismic Sense in the Mods list.
		context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
				() -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new SeismicSettingsScreen(parent)));
	}

	private static void registerKeys(RegisterKeyMappingsEvent event) {
		for (KeyMapping key : keys) event.register(key);
	}

	private static void onClientTick(TickEvent.ClientTickEvent.Post event) {
		SeismicCommon.onClientTick(Minecraft.getInstance());
	}
}
