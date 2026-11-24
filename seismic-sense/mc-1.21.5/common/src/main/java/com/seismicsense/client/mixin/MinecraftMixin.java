package com.seismicsense.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import com.seismicsense.client.CreatureSense;

/**
 * Makes nearby living things use the vanilla glowing outline (visible through
 * walls) while seismic sense is on. This is client-side only: nobody else sees it.
 */
@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void seismicsense$senseLiving(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (CreatureSense.isSensed(entity)) cir.setReturnValue(true);
	}
}
