package com.advera.aif.mixin;

import com.advera.aif.BossBattle;
import com.advera.aif.BossHunt;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Only the two real damage-bucket implementations. Keep their distance, immunity and heal logic.
 */
@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.entity.AnimationMonster.BossMonsters.LLibrary_Boss_Monster",
            "com.github.L_Ender.cataclysm.entity.InternalAnimationMonster.IABossMonsters.IABoss_monster"
        },
        remap = false)
abstract class HuntCapMixin {
    @ModifyArg(
            method = {"hurt", "m_6469_"},
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F", ordinal = 0),
            index = 0,
            require = 0)
    private float aif$executionCap(float cap) {
        Mob mob = (Mob) (Object) this;
        return mob.level().isClientSide() ? cap : BossBattle.limit(mob, cap);
    }

    // Only this call site tests the rolling damage bucket. No tags are added to the source.
    @Redirect(
            method = {"hurt", "m_6469_"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/damagesource/DamageSource;is(Lnet/minecraft/tags/TagKey;)Z",
                            ordinal = 1),
            require = 0)
    private boolean aif$bucket(DamageSource source, TagKey<DamageType> tag) {
        return BossHunt.bucket((Mob) (Object) this, source, tag);
    }

    @Redirect(
            method = {"hurt", "m_6469_"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/damagesource/DamageSource;m_269533_(Lnet/minecraft/tags/TagKey;)Z",
                            ordinal = 1),
            require = 0)
    private boolean aif$bucketForge(DamageSource source, TagKey<DamageType> tag) {
        return BossHunt.bucket((Mob) (Object) this, source, tag);
    }

    @ModifyConstant(
            method = {"hurt", "m_6469_"},
            constant = @Constant(floatValue = 0.1F),
            require = 0)
    private float aif$exhausted(float value, DamageSource source, float amount) {
        BossHunt.exhausted((Mob) (Object) this, source, true);
        return value;
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$clear(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        BossHunt.exhausted((Mob) (Object) this, source, false);
    }
}
