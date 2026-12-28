package com.advera.aif.mixin;

import com.advera.aif.PoiseDamage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.skill.guard.ParryingSkill;

/** Both versions repel only melee attackers after a timing-confirmed parry. */
@Mixin(value = ParryingSkill.class, remap = false)
abstract class PoiseParryMixin {
    @Inject(method = "repel", at = @At("RETURN"))
    private void aif$parry(ServerPlayer player, Entity attacker, CallbackInfo ci) {
        PoiseDamage.parry(player, attacker);
    }
}
