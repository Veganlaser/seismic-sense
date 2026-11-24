package com.seismicsense.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

import com.seismicsense.client.SeismicRenderer;

/**
 * Draw hook for 26.1: right after Minecraft draws translucent entities and
 * effects (this comes after translucent terrain in the main pass), we open our
 * own render pass and draw. It's not hooked to terrain rendering, so it
 * still works with Sodium, which replaces vanilla terrain rendering.
 */
@Mixin(FeatureRenderDispatcher.class)
public class TranslucentFeaturesMixin {
	@Inject(method = "renderTranslucentFeatures", at = @At("TAIL"))
	private void seismicsense$afterTranslucent(CallbackInfo ci) {
		SeismicRenderer.drawAfterTranslucent();
	}
}
