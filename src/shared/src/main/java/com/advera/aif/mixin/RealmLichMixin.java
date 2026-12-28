package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.Lich", remap = false)
abstract class RealmLichMixin {

    @Shadow
    public abstract int getShieldStrength();

    @Unique private int aif$previous;

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"))
    private void aif$shield(DamageSource src, float amount, CallbackInfoReturnable<Boolean> ci) {
        aif$previous = getShieldStrength();
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("RETURN"))
    private void aif$break(DamageSource src, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (aif$previous > getShieldStrength())
            BossRealm.shield((Mob) (Object) this, src, aif$previous, getShieldStrength());
    }
}
