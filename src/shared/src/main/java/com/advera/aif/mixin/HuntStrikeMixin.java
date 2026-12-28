package com.advera.aif.mixin;

import com.advera.aif.BossHunt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Player.class, remap = false)
abstract class HuntStrikeMixin {
    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$contact(
            DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        if ((Object) this instanceof ServerPlayer player
                && source.getDirectEntity() instanceof Mob attacker)
            BossHunt.contact(attacker, player);
    }
}
