package com.advera.aif.mixin;

import com.advera.aif.AetherMoves;
import com.advera.aif.AetherQueenGoal;
import com.advera.aif.BossRealm;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.aetherteam.aether.entity.monster.dungeon.boss.ValkyrieQueen", remap = false)
abstract class RealmQueenMixin {
    @Inject(method = "teleportUnstuck", at = @At("HEAD"))
    private void aif$endBeforeEscape(Entity target, CallbackInfo ci) {
        AetherMoves.relocated((Mob) (Object) this);
    }

    @Inject(method = "teleportAroundTarget", at = @At("RETURN"))
    private void aif$settleAfterTeleport(Entity target, CallbackInfoReturnable<Boolean> ci) {
        if (Boolean.TRUE.equals(ci.getReturnValue())) AetherMoves.relocated((Mob) (Object) this);
    }

    @Inject(
            method = {"registerGoals", "m_8099_"},
            at = @At("TAIL"))
    private void aif$groundSword(CallbackInfo ci) {
        Mob m = (Mob) (Object) this;
        m.goalSelector.addGoal(2, new AetherQueenGoal(m));
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$guard(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (amount > 0 && BossRealm.guard((Mob) (Object) this, source)) ci.setReturnValue(false);
    }

    @Inject(
            method = {"doHurtTarget", "m_7327_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$wait(Entity victim, CallbackInfoReturnable<Boolean> ci) {
        Mob m = (Mob) (Object) this;
        if (BossRealm.preparing(m) || AetherMoves.delay(m, victim)) ci.setReturnValue(false);
    }
}
