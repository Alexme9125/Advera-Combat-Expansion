package com.advera.aif.mixin;

import com.advera.aif.BossHunt;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.Ignis_Entity",
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Harbinger_Entity",
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.The_Leviathan.The_Leviathan_Entity",
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.Ignited_Revenant_Entity",
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.The_Prowler_Entity",
            "com.github.alexthe666.iceandfire.entity.EntityHydra",
            "com.iafenvoy.iceandfire.entity.HydraEntity"
        },
        remap = false)
abstract class HuntDefenseMixin {
    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        BossHunt.before((Mob) (Object) this, source);
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        BossHunt.after((Mob) (Object) this, source);
    }
}
