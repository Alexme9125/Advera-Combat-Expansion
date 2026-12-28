package com.advera.aif.mixin;

import com.advera.aif.BossRealm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.Naga", remap = false)
abstract class RealmNagaMixin {

    @Inject(
            method = {"doHurtTarget", "m_7327_"},
            at = @At("RETURN"))
    private void aif$shield(Entity victim, CallbackInfoReturnable<Boolean> ci) {
        if (victim instanceof ServerPlayer p) BossRealm.nagaBlock((Mob) (Object) this, p);
    }
}
