package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.Minoshroom", remap = false)
abstract class RealmMinoMixin {

    @Inject(method = "setGroundAttackCharge", at = @At("HEAD"))
    private void aif$jump(boolean charge, CallbackInfo ci) {
        if (!charge) BossRealm.quake((Mob) (Object) this);
    }
}
