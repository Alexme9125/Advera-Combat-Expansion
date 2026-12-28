package com.advera.aif.mixin;

import com.advera.aif.BossAccess;
import com.advera.aif.PoiseCombat;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Native wing and tail hits push the victim even when their damage is rejected. Suspend the melee
 * callback itself during a server-owned stun. Other dragons and projectiles are unaffected.
 */
@Pseudo
@Mixin(
        targets = {
            "com.github.alexthe666.iceandfire.entity.IafDragonLogic",
            "com.iafenvoy.iceandfire.entity.util.dragon.IafDragonLogic"
        },
        remap = false)
abstract class DragonAttackHoldMixin {
    @Inject(method = "updateDragonAttack()V", at = @At("HEAD"), cancellable = true, require = 0)
    private void aif$holdMelee(CallbackInfo ci) {
        if (BossAccess.get(this, "dragon") instanceof Mob dragon && PoiseCombat.held(dragon)) {
            ci.cancel();
        }
    }
}
