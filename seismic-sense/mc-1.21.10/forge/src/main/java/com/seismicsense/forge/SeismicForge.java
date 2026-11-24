package com.seismicsense.forge;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

import com.seismicsense.client.SeismicCommon;

/**
 * Forge entry point. Seismic Sense is client-only, so on a dedicated server it
 * does nothing (and never touches client classes).
 */
@Mod(SeismicCommon.MOD_ID)
public final class SeismicForge {
	public SeismicForge(FMLJavaModLoadingContext context) {
		if (FMLEnvironment.dist == Dist.CLIENT) {
			SeismicForgeClient.init(context);
		}
	}
}
