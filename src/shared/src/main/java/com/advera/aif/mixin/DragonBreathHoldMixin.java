package com.advera.aif.mixin;

import com.advera.aif.PoiseCombat;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ground breath is restarted by the dragon's entity tick even when its goals are off. */
@Pseudo
@Mixin(
        targets = {
            "com.github.alexthe666.iceandfire.entity.EntityFireDragon",
            "com.github.alexthe666.iceandfire.entity.EntityLightningDragon",
            "com.github.alexthe666.iceandfire.entity.EntityIceDragon",
            "com.iafenvoy.iceandfire.entity.FireDragonEntity",
            "com.iafenvoy.iceandfire.entity.LightningDragonEntity",
            "com.iafenvoy.iceandfire.entity.IceDragonEntity"
        },
        remap = false)
abstract class DragonBreathHoldMixin {
    @Inject(
            method = {"shootFireAtMob", "shootIceAtMob"},
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void aif$holdBreath(CallbackInfo ci) {
        if (PoiseCombat.held((Mob) (Object) this)) ci.cancel();
    }
}
