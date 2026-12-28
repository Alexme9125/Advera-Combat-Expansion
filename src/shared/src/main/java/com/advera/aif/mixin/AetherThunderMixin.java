package com.advera.aif.mixin;

import com.advera.aif.AetherMoves;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets =
                "com.aetherteam.aether.entity.monster.dungeon.boss.ValkyrieQueen$ThunderCrystalAttackGoal",
        remap = false)
abstract class AetherThunderMixin {
    @Shadow @Final private Mob mob;
    @Shadow @Final private int attackInterval;
    @Shadow private int attackTime;
    @Unique private int aif$before;

    @Inject(
            method = {"tick", "m_8037_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$sample(CallbackInfo ci) {
        int delay = AetherMoves.spellDelay(mob, attackInterval - attackTime);
        if (delay < 0) {
            ci.cancel();
            return;
        }
        attackTime = Math.max(0, attackInterval - delay);
        aif$before = attackTime;
    }

    @Inject(
            method = {"tick", "m_8037_"},
            at = @At("RETURN"))
    private void aif$cast(CallbackInfo ci) {
        if (attackTime != aif$before && attackInterval > 0)
            AetherMoves.thunder(mob, attackInterval - attackTime, attackTime < aif$before);
    }
}
