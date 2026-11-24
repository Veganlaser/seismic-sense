package com.seismicsense.client.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.seismicsense.client.SeismicRenderer;

/**
 * All of Seismic Sense's world drawing hangs off these two hooks, so it works
 * the same on Fabric, NeoForge and Forge without any loader render events:
 * <ol>
 * <li>start of the world render: snapshot + build + upload this frame's vertices;</li>
 * <li>right after translucent terrain is drawn: issue our draw calls.</li>
 * </ol>
 * Uses plain Mixin only (no MixinExtras), because Forge doesn't ship MixinExtras.
 * Note: this runs with the normal graphics modes; Fabulous / Improved
 * Transparency takes a different path ("executeOit") and isn't hooked yet.
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void seismicsense$beforeRender(GraphicsResourceAllocator resourceAllocator, boolean renderOutline,
			CameraRenderState cameraState, GpuBufferSlice terrainFog, Vector4f fogColor,
			boolean shouldRenderSky, boolean consistentDepthRequired, CallbackInfo ci) {
		SeismicRenderer.beginFrame(cameraState.pos);
	}

	@Redirect(method = "executeClassicTransparency", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup("
					+ "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;"
					+ "Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Z)V"))
	private void seismicsense$afterTranslucentTerrain(ChunkSectionsToRender instance, ChunkSectionLayerGroup group,
			RenderPass renderPass, GpuSampler sampler, GpuTextureView atlas, boolean renderWireframeTerrain) {
		instance.renderGroup(group, renderPass, sampler, atlas, renderWireframeTerrain);
		SeismicRenderer.draw(renderPass);
	}
}
