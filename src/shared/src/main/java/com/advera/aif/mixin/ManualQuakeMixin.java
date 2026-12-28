package com.advera.aif.mixin;

import com.advera.aif.ManualCombat;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.entity.projectile.EarthQuake_Entity", remap = false)
abstract class ManualQuakeMixin {
    @Inject(method = "onUpdateInAir", at = @At("HEAD"))
    private void aif$wave(CallbackInfo ci) {
        ManualCombat.quake((Projectile) (Object) this);
    }
}
