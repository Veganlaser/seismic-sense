package com.seismicsense.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.seismicsense.client.SeismicRenderer;

/**
 * Draw hook for 26.2: right after Minecraft draws translucent entities and
 * effects (this comes after translucent terrain in the main pass), we open our
 * own render pass and draw. It's not hooked to terrain rendering, so it
 * still works with Sodium, which replaces vanilla terrain rendering.
 */
@Mixin(targets = "net.minecraft.client.renderer.feature.FeatureRenderDispatcher$PreparedFrame")
public class TranslucentFeaturesMixin {
	@Inject(method = "executeTranslucent", at = @At("TAIL"))
	private void seismicsense$afterTranslucent(CallbackInfo ci) {
		SeismicRenderer.drawAfterTranslucent();
	}
}
