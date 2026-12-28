package com.advera.aif.mixin;

import com.advera.aif.ManualCombat;
import com.advera.aif.PoiseCombat;
import java.util.ArrayDeque;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe actual HP or absorption spent, including simultaneous nested enchantment callbacks. */
@Mixin(value = LivingEntity.class, remap = false)
abstract class PoiseHealthMixin {
    @Unique
    private static final String AIF_DAMAGE = "(Lnet/minecraft/world/damagesource/DamageSource;F)";

    @Unique private ArrayDeque<Float> aif$before;

    @Inject(
            method = {"randomTeleport(DDDZ)Z", "m_20984_(DDDZ)Z"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$stay(
            double x, double y, double z, boolean particles, CallbackInfoReturnable<Boolean> ci) {
        if (PoiseCombat.held((LivingEntity) (Object) this)) ci.setReturnValue(false);
    }

    @Inject(
            method = {"hurt" + AIF_DAMAGE + "Z", "m_6469_" + AIF_DAMAGE + "Z"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$immune(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if (PoiseCombat.block((LivingEntity) (Object) this, source, amount))
            ci.setReturnValue(false);
    }

    @Inject(
            method = {"actuallyHurt" + AIF_DAMAGE + "V", "m_6475_" + AIF_DAMAGE + "V"},
            at = @At("HEAD"))
    private void aif$beforeDamage(DamageSource source, float amount, CallbackInfo ci) {
        if ((Object) this instanceof LivingEntity mob
                && (mob instanceof Mob || mob instanceof ServerPlayer)
                && !mob.level().isClientSide()) {
            if (aif$before == null) aif$before = new ArrayDeque<>();
            aif$before.push(mob.getHealth() + mob.getAbsorptionAmount());
        }
    }

    @Inject(
            method = {"actuallyHurt" + AIF_DAMAGE + "V", "m_6475_" + AIF_DAMAGE + "V"},
            at = @At("RETURN"))
    private void aif$afterDamage(DamageSource source, float amount, CallbackInfo ci) {
        if ((Object) this instanceof LivingEntity mob
                && aif$before != null
                && !aif$before.isEmpty()) {
            float after = mob.getHealth() + mob.getAbsorptionAmount();
            float lost = aif$before.pop() - after;
            if (lost > 0) {
                if (!aif$before.isEmpty()) aif$before.push(aif$before.pop() - lost);
                if (mob instanceof ServerPlayer p) ManualCombat.paid(p, source);
                else if (mob instanceof Mob enemy) PoiseCombat.damaged(enemy, source);
            }
        }
    }
}
