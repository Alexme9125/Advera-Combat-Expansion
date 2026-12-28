package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LivingEntity.class, remap = false)
abstract class RealmDeathMixin {

    @Inject(
            method = {"die", "m_6667_"},
            at = @At("TAIL"))
    private void aif$minion(DamageSource source, CallbackInfo ci) {
        if ((LivingEntity) (Object) this instanceof Mob m
                && m.isDeadOrDying()
                && source.getEntity() instanceof ServerPlayer player) BossRealm.minion(m, player);
    }

    @Inject(
            method = {"actuallyHurt", "m_6475_"},
            at = @At("RETURN"))
    private void aif$contact(DamageSource source, float damage, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer p && source.getDirectEntity() instanceof Mob m)
            BossRealm.contact(m, p);
    }
}
