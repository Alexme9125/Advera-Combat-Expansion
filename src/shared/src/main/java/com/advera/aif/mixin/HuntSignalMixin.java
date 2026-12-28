package com.advera.aif.mixin;

import com.advera.aif.BossHunt;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ServerLevel.class, remap = false)
abstract class HuntSignalMixin {
    @Inject(
            method = {"addFreshEntity", "m_7967_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$launched(Entity entity, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()
                && entity instanceof Projectile shot
                && shot.getOwner() instanceof Mob owner) BossHunt.launched(owner, shot);
    }
}
