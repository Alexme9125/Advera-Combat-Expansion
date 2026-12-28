package com.advera.aif.mixin;

import com.advera.aif.WeaponStrikes;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** First active time of each phase, including attacks that start inside a link animation. */
@Mixin(value = LivingEntityPatch.class, remap = false)
abstract class WeaponStrikeMixin {
    @Inject(method = "onStrike", at = @At("HEAD"))
    private void aif$onStrike(AttackAnimation animation, InteractionHand hand, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerPatch patch)
            WeaponStrikes.strike(patch, animation, hand);
    }
}
