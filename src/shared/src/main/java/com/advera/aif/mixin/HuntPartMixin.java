package com.advera.aif.mixin;

import com.advera.aif.BossHunt;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = {
            "com.github.alexthe666.iceandfire.entity.EntityMutlipartPart",
            "com.github.alexthe666.iceandfire.entity.EntityHydraHead",
            "com.github.alexthe666.iceandfire.entity.EntityCyclopsEye",
            "com.iafenvoy.iceandfire.entity.MultipartPartEntity",
            "com.iafenvoy.iceandfire.entity.HydraHeadEntity",
            "com.iafenvoy.iceandfire.entity.CyclopsEyeEntity",
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Leviathan.The_Leviathan_Part",
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.NewNetherite_Monstrosity.Netherite_Monstrosity_Part"
        },
        remap = false)
abstract class HuntPartMixin {
    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        BossHunt.partStart((Entity) (Object) this, source);
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        BossHunt.partEnd((Entity) (Object) this, source);
    }
}
