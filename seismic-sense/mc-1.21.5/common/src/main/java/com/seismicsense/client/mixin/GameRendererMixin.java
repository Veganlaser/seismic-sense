package com.seismicsense.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.GameRenderer;

import com.seismicsense.client.SeismicRenderer;

/** Frees our GPU buffer when the game shuts its renderer down. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
	@Inject(method = "close", at = @At("RETURN"))
	private void seismicsense$onClose(CallbackInfo ci) {
		SeismicRenderer.close();
	}
}
