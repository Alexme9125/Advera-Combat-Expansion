package com.advera.aif.mixin;

import com.advera.aif.PoiseDamage;
import com.advera.aif.WeaponStrikes;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.DynamicAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Reset hit accounting on a new move, including consecutive plays of the same animation. */
@Mixin(value = AttackAnimation.class, remap = false)
abstract class PoiseStrikeMixin {
    @Inject(method = "begin", at = @At("HEAD"))
    private void aif$start(LivingEntityPatch<?> patch, CallbackInfo ci) {
        if (patch.getOriginal() instanceof ServerPlayer player) {
            WeaponStrikes.begin(player);
            PoiseDamage.begin(
                    player, ((AttackAnimation) (Object) this).getAccessor().registryName());
        }
    }

    @Inject(method = "attackTick", at = @At("RETURN"))
    private void aif$afterCollisions(
            LivingEntityPatch<?> patch,
            AssetAccessor<? extends DynamicAnimation> playing,
            CallbackInfo ci) {
        if (patch.getOriginal() instanceof ServerPlayer player)
            WeaponStrikes.afterCollisions(player, patch, (AttackAnimation) (Object) this, playing);
    }
}
