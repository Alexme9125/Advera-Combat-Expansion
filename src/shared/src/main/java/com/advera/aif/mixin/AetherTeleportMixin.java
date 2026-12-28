package com.advera.aif.mixin;

import com.advera.aif.AetherMoves;
import com.advera.aif.BossAccess;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Postpone only a due periodic teleport. The stuck-target escape is a separate native goal. */
@Pseudo
@Mixin(
        targets =
                "com.aetherteam.aether.entity.monster.dungeon.AbstractValkyrie$ValkyrieTeleportGoal",
        remap = false)
abstract class AetherTeleportMixin {
    @Shadow protected int teleportTimer;

    @Inject(
            method = {"tick", "m_8037_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$finishSword(CallbackInfo ci) {
        if (teleportTimer >= 450
                && BossAccess.get(this, "valkyrie") instanceof Mob queen
                && AetherMoves.deferTeleport(queen)) ci.cancel();
    }
}
