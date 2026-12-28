package com.advera.aif.mixin;

import com.advera.aif.CatPoise;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.entity.projectile.Void_Howitzer_Entity",
            "com.github.L_Ender.cataclysm.entity.projectile.Brontes_Entity",
            "com.github.L_Ender.cataclysm.entity.projectile.Spark_Entity",
            "com.github.L_Ender.cataclysm.entity.projectile.Tidal_Tentacle_Entity",
            "com.github.L_Ender.cataclysm.entity.effect.Flame_Strike_Entity",
            "com.github.L_Ender.cataclysm.entity.effect.Void_Vortex_Entity"
        },
        remap = false)
abstract class CatEffectMixin {
    @Inject(
            method = {"tick", "m_8119_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(CallbackInfo ci) {
        CatPoise.effect((Entity) (Object) this);
    }

    @Inject(
            method = {"tick", "m_8119_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(CallbackInfo ci) {
        CatPoise.end((Entity) (Object) this);
    }
}
