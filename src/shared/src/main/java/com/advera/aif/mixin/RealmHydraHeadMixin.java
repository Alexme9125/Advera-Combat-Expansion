package com.advera.aif.mixin;

import com.advera.aif.BossAccess;
import com.advera.aif.BossRealm;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "twilightforest.entity.boss.HydraHeadContainer", remap = false)
abstract class RealmHydraHeadMixin implements BossRealm.Head {

    @Shadow
    protected abstract float getCurrentMouthOpen();

    @Shadow
    public abstract void setHurtTime(int time);

    @Unique private int aif$stagger;
    @Unique private boolean aif$held;

    @Override
    public void aif$hold(boolean held) {
        aif$held = held;
        if (held) aif$stagger = 0;
    }

    @Override
    public void aif$stagger(int time) {
        aif$stagger = time;
        setHurtTime(time);
    }

    @Override
    public float aif$openness() {
        return getCurrentMouthOpen();
    }

    @Inject(method = "getCurrentMouthOpen", at = @At("HEAD"), cancellable = true)
    private void aif$open(CallbackInfoReturnable<Float> ci) {
        if (aif$held) ci.setReturnValue(1f);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aif$restrain(CallbackInfo ci) {
        if (!aif$held && aif$stagger <= 0) return;
        if (!BossRealm.liveHead(this)
                || !(BossAccess.get(this, "hydra") instanceof Mob m)
                || !m.isAlive()) {
            aif$stagger = 0;
            aif$held = false;
            return;
        }
        if (aif$stagger > 0) --aif$stagger;
        ci.cancel();
    }
}
