package com.advera.aif.mixin;

import com.advera.aif.BossAccess;
import com.advera.aif.ForestMoves;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Read-only native release points. Preserve the actual projectile, collision and target choice. */
@Pseudo
@Mixin(
        targets = {
            "twilightforest.entity.boss.Lich",
            "twilightforest.entity.boss.KnightPhantom",
            "twilightforest.entity.boss.Minoshroom",
            "twilightforest.entity.boss.SnowQueen",
            "twilightforest.entity.boss.AlphaYeti",
            "twilightforest.entity.ai.goal.PhantomThrowWeaponGoal"
        },
        remap = false)
abstract class ForestCommitMixin {
    @Inject(method = "launchProjectileAt", at = @At("RETURN"), require = 0)
    private void aif$forestShot(ThrowableProjectile shot, CallbackInfo ci) {
        ForestMoves.projectile((Mob) (Object) this, shot);
    }

    @Inject(
            method = {
                "doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z",
                "m_7327_(Lnet/minecraft/world/entity/Entity;)Z"
            },
            at = @At("HEAD"),
            require = 0)
    private void aif$forestStrike(CallbackInfoReturnable<Boolean> ci) {
        ForestMoves.contact((Mob) (Object) this);
    }

    @Inject(method = "launchAxeAt", at = @At("RETURN"), require = 0)
    private void aif$forestAxe(CallbackInfo ci) {
        ForestMoves.throwWeapon(this, true);
    }

    @Inject(method = "launchPicks", at = @At("RETURN"), require = 0)
    private void aif$forestPicks(CallbackInfo ci) {
        ForestMoves.throwWeapon(this, false);
    }

    @Inject(method = "setGroundAttackCharge", at = @At("HEAD"), require = 0)
    private void aif$forestQuake(boolean charging, CallbackInfo ci) {
        if (!charging && BossAccess.bool(this, "isGroundAttackCharge"))
            ForestMoves.commit((Mob) (Object) this, ForestMoves.QUAKE, 16, 1);
    }

    @Inject(
            method = {"performRangedAttack", "m_6504_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$forestIce(CallbackInfo ci) {
        if (!BossAccess.bool(this, "canRampage"))
            ForestMoves.commit((Mob) (Object) this, ForestMoves.ICE, 12, 1);
    }

    @Inject(method = "hitNearbyEntities", at = @At("HEAD"), require = 0)
    private void aif$forestLand(CallbackInfo ci) {
        ForestMoves.commit((Mob) (Object) this, ForestMoves.LAND, 10, 0);
    }

    @Inject(method = "summonMinionAt", at = @At("RETURN"), require = 0)
    private void aif$forestSummon(CallbackInfo ci) {
        ForestMoves.commit((Mob) (Object) this, ForestMoves.SUMMON, 13, 1);
    }
}
