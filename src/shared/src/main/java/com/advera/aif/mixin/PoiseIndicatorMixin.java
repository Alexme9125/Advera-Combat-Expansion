package com.advera.aif.mixin;

import com.advera.aif.PoiseCombat;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces the vanilla damage hearts with the weapon impact, only during the matching hit. */
@Mixin(value = ServerLevel.class, remap = false)
abstract class PoiseIndicatorMixin {
    @Unique
    private static final String AIF_SEND =
            "(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I";

    @Inject(
            method = {"sendParticles" + AIF_SEND, "m_8767_" + AIF_SEND},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$indicator(
            ParticleOptions type,
            double x,
            double y,
            double z,
            int count,
            double dx,
            double dy,
            double dz,
            double speed,
            CallbackInfoReturnable<Integer> ci) {
        if (type == ParticleTypes.DAMAGE_INDICATOR
                && PoiseCombat.impactAt((ServerLevel) (Object) this, x, y, z)) {
            ci.setReturnValue(0);
        }
    }
}
