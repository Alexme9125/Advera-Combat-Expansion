package com.advera.aif.mixin;

import com.advera.aif.BossAccess;
import com.advera.aif.BossRealm;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "twilightforest.entity.ai.goal.PhantomThrowWeaponGoal", remap = false)
abstract class RealmKnightMixin {

    @Inject(
            method = {"launchAxeAt", "launchPicks"},
            at = @At("TAIL"))
    private void aif$thrown(CallbackInfo ci) {
        if (BossAccess.get(this, "boss") instanceof Mob mob) BossRealm.thrown(mob);
    }
}
