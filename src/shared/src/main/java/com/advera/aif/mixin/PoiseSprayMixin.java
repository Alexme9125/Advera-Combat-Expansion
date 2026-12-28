package com.advera.aif.mixin;

import com.advera.aif.PoiseDamage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Machinera fire and magic damage omit the spraying player from their DamageSource. */
@Pseudo
@Mixin(targets = "com.machinera.mhera.equipment.SprayPlatform", remap = false)
abstract class PoiseSprayMixin {
    @Inject(
            method = {"dealFireDamage", "dealMagicDamage", "dealPhysicalDamage"},
            at = @At("HEAD"),
            require = 0)
    private static void aif$spray(
            ServerLevel level,
            LivingEntity target,
            LivingEntity caster,
            float amount,
            CallbackInfoReturnable<Boolean> cir) {
        PoiseDamage.channel(caster, target);
    }

    @Inject(
            method = {"dealFireDamage", "dealMagicDamage", "dealPhysicalDamage"},
            at = @At("RETURN"),
            require = 0)
    private static void aif$end(CallbackInfoReturnable<Boolean> cir) {
        PoiseDamage.endChannel();
    }
}
