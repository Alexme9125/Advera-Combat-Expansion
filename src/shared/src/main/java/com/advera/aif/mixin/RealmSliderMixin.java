package com.advera.aif.mixin;

import com.advera.aif.AetherMoves;
import com.advera.aif.BossBattle;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.aetherteam.aether.entity.monster.dungeon.boss.Slider", remap = false)
abstract class RealmSliderMixin {
    @Inject(method = "setAttackCooldown", at = @At("TAIL"))
    private void aif$wall(int ticks, CallbackInfo ci) {
        if (ticks > 0) AetherMoves.collision((Mob) (Object) this);
    }

    // This invocation is inside the direct-attack branch, after difficulty and room checks.
    // The invalid-projectile path is the other invocation and never receives this exception.
    @Inject(
            method = "canDamageSlider",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/aetherteam/aether/entity/monster/dungeon/boss/Slider;sendInvalidToolMessage(Lnet/minecraft/world/entity/LivingEntity;)Ljava/util/Optional;",
                            ordinal = 0),
            cancellable = true)
    private void aif$core(DamageSource source, CallbackInfoReturnable<Optional<LivingEntity>> ci) {
        Mob m = (Mob) (Object) this;
        if (source.getDirectEntity() instanceof ServerPlayer p
                && source.getEntity() == p
                && BossBattle.striking(m)
                && BossBattle.performer(m) == p) ci.setReturnValue(Optional.of(p));
    }
}
