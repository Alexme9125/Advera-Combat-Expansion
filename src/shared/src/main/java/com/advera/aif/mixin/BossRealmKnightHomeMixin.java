package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native formation renumbering may later copy a neighbouring squad's restriction point. */
@Pseudo
@Mixin(targets = "twilightforest.entity.boss.KnightPhantom", remap = false)
abstract class BossRealmKnightHomeMixin {
    @Inject(method = "setRestrictionPoint", at = @At("HEAD"))
    private void aif$rememberTomb(GlobalPos home, CallbackInfo ci) {
        if (home != null) BossRealm.rememberTomb((Mob) (Object) this, home);
    }
}
