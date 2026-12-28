package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.aetherteam.aether.entity.projectile.crystal.IceCrystal", remap = false)
abstract class RealmIceMixin implements BossRealm.Crystal {

    @Unique private Object aif$round;
    @Unique private UUID aif$returned;

    @Inject(
            method =
                    "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("RETURN"))
    private void aif$owner(Level world, Entity shooter, CallbackInfo ci) {
        if (!world.isClientSide() && shooter instanceof Mob mob) aif$round = BossRealm.firing(mob);
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("RETURN"))
    private void aif$deflect(
            DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (aif$round == null || !ci.getReturnValueZ()) return;
        Projectile shot = (Projectile) (Object) this;
        aif$returned =
                source.getEntity() instanceof ServerPlayer p && shot.getOwner() == p
                        ? p.getUUID()
                        : null;
    }

    @Override
    public boolean aif$consume(Object round, ServerPlayer p) {
        if (round == null || round != aif$round || !p.getUUID().equals(aif$returned)) return false;
        aif$round = null;
        return true;
    }
}
