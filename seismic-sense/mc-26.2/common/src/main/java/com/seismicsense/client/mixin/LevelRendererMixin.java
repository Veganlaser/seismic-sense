package com.seismicsense.client.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.seismicsense.client.SeismicRenderer;

/**
 * Start of each world render (Minecraft 26.2): snapshot, build and upload this
 * frame's vertices. The draw itself happens after translucent terrain, see
 * {@link TranslucentFeaturesMixin}. Plain Mixin only (Forge has no MixinExtras).
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void seismicsense$beforeRender(GraphicsResourceAllocator resourceAllocator, DeltaTracker deltaTracker,
			boolean renderOutline, CameraRenderState cameraState, Matrix4fc modelViewMatrix, GpuBufferSlice terrainFog,
			Vector4f fogColor, boolean shouldRenderSky, CallbackInfo ci) {
		SeismicRenderer.beginFrame(cameraState.pos);
	}
}
