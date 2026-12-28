package com.advera.aif.mixin;

import com.advera.aif.weapon.SwingTrail;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/** An item skin alone cannot spawn a trail on a move without trail_effects. */
@Mixin(value = AttackAnimation.class, remap = false)
abstract class SwingTrailMixin {
    @Inject(method = "begin", at = @At("TAIL"))
    private void aif$swing(LivingEntityPatch<?> actor, CallbackInfo ci) {
        if (actor instanceof PlayerPatch<?> player && actor.isLogicalClient()) {
            SwingTrail.begin(player, (AttackAnimation) (Object) this);
        }
    }
}
