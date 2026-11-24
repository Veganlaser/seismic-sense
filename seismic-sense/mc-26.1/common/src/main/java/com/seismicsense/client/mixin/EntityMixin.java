package com.seismicsense.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;

import com.seismicsense.client.CreatureSense;

/**
 * Colours the glowing outline of sensed creatures: players in their Locator
 * Bar colour, mobs in the configured glow colour. Client-side only.
 */
@Mixin(Entity.class)
public class EntityMixin {
	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void seismicsense$outlineColor(CallbackInfoReturnable<Integer> cir) {
		if (CreatureSense.isComputingColor()) return;
		Entity self = (Entity) (Object) this;
		if (CreatureSense.isSensed(self)) cir.setReturnValue(CreatureSense.glowColor(self));
	}
}
