package com.advera.aif.mixin;

import com.advera.aif.ExecutionSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Replace only the confirmed collision cue, including offhand-only mirror mode. */
@Mixin(value = AttackAnimation.class, remap = false)
abstract class SaberHitMixin {
    @Inject(method = "getHitSound", at = @At("RETURN"), cancellable = true)
    private void aif$contact(
            LivingEntityPatch<?> patch,
            AttackAnimation.Phase phase,
            CallbackInfoReturnable<SoundEvent> ci) {
        if (!(patch instanceof ServerPlayerPatch player)) return;
        var hand =
                phase.hand == InteractionHand.MAIN_HAND
                        ? player.getPrimaryHand()
                        : (player.getPrimaryHand() == InteractionHand.MAIN_HAND
                                ? InteractionHand.OFF_HAND
                                : InteractionHand.MAIN_HAND);
        var sound = ExecutionSounds.impact(player.getOriginal(), hand, false, ci.getReturnValue());
        if (sound != ci.getReturnValue()) ci.setReturnValue(sound);
    }
}
