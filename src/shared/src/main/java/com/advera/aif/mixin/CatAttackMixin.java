package com.advera.aif.mixin;

import com.advera.aif.client.CatPoseState;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

@Mixin(value = AttackAnimation.class, remap = false)
abstract class CatAttackMixin {
    @Inject(method = "begin", at = @At("HEAD"))
    private void aif$newAttack(LivingEntityPatch<?> patch, CallbackInfo ci) {
        if (patch.getOriginal() instanceof Player actor && actor.level().isClientSide())
            CatPoseState.cancel(actor);
    }
}
