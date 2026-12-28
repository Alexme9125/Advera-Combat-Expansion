package com.advera.aif.mixin;

import com.advera.aif.BossHunt;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe committed effects, including both versions of the falling stele. */
@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.entity.projectile.Ancient_Desert_Stele_Entity",
            "com.github.L_Ender.cataclysm.entity.projectile.Void_Rune_Entity",
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.Scylla.Scylla_Ceraunus_Entity",
            "com.github.alexthe666.iceandfire.entity.EntitySeaSerpent",
            "com.iafenvoy.iceandfire.entity.SeaSerpentEntity",
            "com.github.alexthe666.iceandfire.entity.EntityGorgon",
            "com.iafenvoy.iceandfire.entity.GorgonEntity"
        },
        remap = false)
abstract class HuntLandingMixin {
    @Inject(
            method = {"impact", "onHit", "m_6532_", "doSplashDamage", "onHitEntity", "m_5790_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$impact(CallbackInfo ci) {
        BossHunt.landed((Entity) (Object) this);
    }

    @Inject(
            method = {"tick", "m_8119_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$delay(CallbackInfo ci) {
        BossHunt.delay((Entity) (Object) this);
    }

    @Inject(
            method = {"aiStep", "m_8107_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$scare(CallbackInfo ci) {
        BossHunt.scare((Entity) (Object) this);
    }
}
