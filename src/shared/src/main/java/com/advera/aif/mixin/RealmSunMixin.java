package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.aetherteam.aether.entity.monster.dungeon.boss.SunSpirit", remap = false)
abstract class RealmSunMixin implements BossRealm.Sun {

    @Shadow
    public abstract void setFrozen(boolean freeze);

    @Shadow
    public abstract void setFrozenDuration(int ticks);

    @Unique private boolean aif$warned;
    @Unique private BossRealm.Shot aif$gun;

    @Override
    public void aif$bind(BossRealm.Shot gun) {
        aif$gun = gun;
    }

    @Override
    public void aif$fire(boolean ice) {
        if (aif$gun != null) aif$gun.aif$shoot(ice);
    }

    @Override
    public void aif$freeze(int ticks, boolean first) {
        setFrozen(ticks > 0);
        setFrozenDuration(ticks);
        if (first && !aif$warned) {
            aif$warned = true;
            Mob m = (Mob) (Object) this;
            for (var player : m.level().players())
                if (!player.isSpectator() && m.distanceToSqr(player) < 32 * 32)
                    player.sendSystemMessage(Component.translatable("aif.boss.sun_open"));
        }
    }

    @Inject(
            method = {"hurt", "m_6469_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$ice(DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        Mob m = (Mob) (Object) this;
        if (!m.level().isClientSide()
                && source.getDirectEntity() instanceof BossRealm.Crystal crystal) {
            BossRealm.reflect(m, source, crystal);
            ci.setReturnValue(false);
        }
    }

    @Inject(
            method = {"isInvulnerableTo", "m_6673_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$shield(DamageSource source, CallbackInfoReturnable<Boolean> ci) {
        Mob m = (Mob) (Object) this;
        if (!m.level().isClientSide() && m.isAlive())
            ci.setReturnValue(BossRealm.immune(m, source));
    }
}
