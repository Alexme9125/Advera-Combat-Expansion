package com.advera.aif.mixin;

import com.advera.aif.PoiseCombat;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pause decision making only. Damage, death, effects and riding still tick normally. */
@Mixin(value = Mob.class, remap = false)
abstract class PoiseMobMixin {
    @Inject(
            method = {
                "getTarget()Lnet/minecraft/world/entity/LivingEntity;",
                "m_5448_()Lnet/minecraft/world/entity/LivingEntity;"
            },
            at = @At("HEAD"),
            cancellable = true)
    private void aif$avert(
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<
                            net.minecraft.world.entity.LivingEntity>
                    ci) {
        Mob mob = (Mob) (Object) this;
        if (PoiseCombat.held(mob) && com.advera.aif.BossCatalog.id(mob) == 35)
            ci.setReturnValue(null);
    }

    @Inject(
            method = {"serverAiStep()V", "m_6140_()V"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$pause(CallbackInfo ci) {
        if (PoiseCombat.held((Mob) (Object) this)) ci.cancel();
    }
}
