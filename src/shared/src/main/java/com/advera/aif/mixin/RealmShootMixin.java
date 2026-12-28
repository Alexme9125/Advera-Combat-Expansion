package com.advera.aif.mixin;

import com.advera.aif.BossAccess;
import com.advera.aif.BossRealm;
import net.minecraft.world.entity.ai.goal.Goal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = "com.aetherteam.aether.entity.monster.dungeon.boss.SunSpirit$ShootFireballGoal",
        remap = false)
abstract class RealmShootMixin implements BossRealm.Shot {

    @Shadow private int crystalCount;
    @Unique private boolean aif$bound;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void aif$bind(CallbackInfo ci) {
        if (BossAccess.get(this, "sunSpirit") instanceof BossRealm.Sun sun) {
            sun.aif$bind(this);
            aif$bound = true;
        }
    }

    @Inject(
            method = {"canUse", "m_8036_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$clock(CallbackInfoReturnable<Boolean> ci) {
        if (aif$bound) ci.setReturnValue(false);
    }

    @Override
    public void aif$shoot(boolean ice) {
        // Delegate creation, launch and sounds to the original goal on the exact scheduled tick.
        crystalCount = ice ? 1 : 2;
        ((Goal) (Object) this).start();
    }
}
