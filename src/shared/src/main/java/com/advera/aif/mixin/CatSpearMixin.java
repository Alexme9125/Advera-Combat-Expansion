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
        targets = {"com.github.L_Ender.cataclysm.entity.projectile.Lightning_Spear_Entity"},
        remap = false)
abstract class CatSpearMixin {
    @Inject(
            method = {"onHitBlock", "m_8060_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(CallbackInfo ci) {
        CatPoise.effect((Entity) (Object) this);
    }

    @Inject(
            method = {"onHitBlock", "m_8060_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(CallbackInfo ci) {
        CatPoise.end((Entity) (Object) this);
    }
}
