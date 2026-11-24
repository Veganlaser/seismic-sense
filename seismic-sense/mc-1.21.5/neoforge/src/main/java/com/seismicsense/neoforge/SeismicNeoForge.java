package com.seismicsense.neoforge;

import java.util.List;

import net.minecraft.client.KeyMapping;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

import com.seismicsense.client.SeismicCommon;
import com.seismicsense.client.SeismicSettingsScreen;

/**
 * NeoForge glue: everything real lives in the shared code (SeismicCommon).
 * Client-only: on a dedicated server this class is never loaded.
 */
@Mod(value = SeismicCommon.MOD_ID, dist = Dist.CLIENT)
public final class SeismicNeoForge {
	private static final List<KeyMapping> KEYS = SeismicCommon.createKeys();

	public SeismicNeoForge(IEventBus modBus, ModContainer container) {
		SeismicCommon.init(FMLPaths.CONFIGDIR.get());

		modBus.addListener(SeismicNeoForge::registerKeys);
		NeoForge.EVENT_BUS.addListener(SeismicNeoForge::onClientTick);

		// "Config" button for Seismic Sense in the Mods list.
		container.registerExtensionPoint(IConfigScreenFactory.class,
				(modContainer, parent) -> new SeismicSettingsScreen(parent));
	}

	private static void registerKeys(RegisterKeyMappingsEvent event) {
		for (KeyMapping key : KEYS) event.register(key);
	}

	private static void onClientTick(ClientTickEvent.Post event) {
		SeismicCommon.onClientTick(net.minecraft.client.Minecraft.getInstance());
	}
}
