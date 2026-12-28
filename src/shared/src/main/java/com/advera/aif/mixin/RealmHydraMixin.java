package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.Hydra", remap = false)
abstract class RealmHydraMixin {

    @Inject(method = "attackEntityFromPart", at = @At("HEAD"))
    private void aif$part(
            @Coerce Entity part,
            DamageSource source,
            float damage,
            CallbackInfoReturnable<Boolean> ci) {
        BossRealm.hydra((Mob) (Object) this, part, source, true, false);
    }

    @Inject(method = "attackEntityFromPart", at = @At("RETURN"))
    private void aif$finish(
            @Coerce Entity part,
            DamageSource source,
            float damage,
            CallbackInfoReturnable<Boolean> ci) {
        BossRealm.hydra((Mob) (Object) this, part, source, false, ci.getReturnValueZ());
    }
}
