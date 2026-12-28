package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.NagaSegment", remap = false)
abstract class RealmSegmentMixin {

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"))
    private void aif$before(DamageSource source, float damage, CallbackInfoReturnable<Boolean> ci) {
        BossRealm.segment((Entity) (Object) this, source, true);
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("RETURN"))
    private void aif$after(DamageSource source, float damage, CallbackInfoReturnable<Boolean> ci) {
        BossRealm.segment((Entity) (Object) this, source, false);
    }
}
