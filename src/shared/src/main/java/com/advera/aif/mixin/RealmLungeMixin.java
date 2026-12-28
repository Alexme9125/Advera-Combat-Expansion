package com.advera.aif.mixin;

import com.advera.aif.AetherMoves;
import com.advera.aif.BossAccess;
import com.advera.aif.BossRealm;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets = "com.aetherteam.aether.entity.monster.dungeon.AbstractValkyrie$LungeGoal",
        remap = false)
abstract class RealmLungeMixin {

    @Shadow private int flyingTicks;

    @Inject(
            method = {"tick", "m_8037_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$avoidOverrun(CallbackInfo ci) {
        if (BossAccess.get(this, "valkyrie") instanceof Mob boss
                && AetherMoves.closeOrBraced(boss)) {
            flyingTicks = 0;
            ci.cancel();
        }
    }

    @Inject(
            method = {"tick", "m_8037_"},
            at = @At("RETURN"))
    private void aif$follow(CallbackInfo ci) {
        if (BossAccess.get(this, "valkyrie") instanceof Mob boss) {
            if (flyingTicks > 0) BossRealm.lunge(boss);
            AetherMoves.flight(boss, flyingTicks);
        }
    }
}
