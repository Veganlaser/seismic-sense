package com.seismicsense.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.LevelRenderer;

import com.seismicsense.client.SeismicRenderer;

/**
 * World-render hooks for Minecraft 1.21.11. Plain Mixin only (Forge has no MixinExtras).
 * <ol>
 * <li>Start of renderLevel: snapshot what to show and remember the camera.</li>
 * <li>Draw once the whole world is done: at the start of the glowing-outline blit
 *     (so outlines stay on top of the darkness) or at the end of renderLevel,
 *     whichever comes first. The hand and HUD are drawn after both.</li>
 * </ol>
 * None of this touches terrain rendering, so it works with Sodium.
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void seismicsense$beforeRender(CallbackInfo ci) {
		SeismicRenderer.beginFrame();
	}

	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void seismicsense$afterRender(CallbackInfo ci) {
		SeismicRenderer.drawAfterWorld();
	}

	@Inject(method = "doEntityOutline", at = @At("HEAD"), require = 0)
	private void seismicsense$beforeOutlines(CallbackInfo ci) {
		SeismicRenderer.drawAfterWorld();
	}
}
