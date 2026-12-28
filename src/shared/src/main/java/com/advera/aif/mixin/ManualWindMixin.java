package com.advera.aif.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.aetherteam.aether.entity.projectile.ZephyrSnowball", remap = false)
abstract class ManualWindMixin {
    @Unique private double aif$motionY;

    @Inject(
            method = {"onHitEntity", "m_5790_"},
            at = @At("HEAD"))
    private void aif$before(EntityHitResult hit, CallbackInfo ci) {
        aif$motionY = hit.getEntity().getDeltaMovement().y;
    }

    @Inject(
            method = {"onHitEntity", "m_5790_"},
            at = @At("RETURN"))
    private void aif$after(EntityHitResult hit, CallbackInfo ci) {
        if (hit.getEntity() instanceof ServerPlayer p
                && ((Projectile) (Object) this).getOwner() instanceof net.minecraft.world.entity.Mob
                && p.getDeltaMovement().y > aif$motionY + .3) com.advera.aif.ManualCombat.zephyr(p);
    }
}
