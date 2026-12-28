package com.advera.aif.mixin;

import com.advera.aif.PoiseCombat;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skip the saber's billing callback for already-paid cuts. The damage event still runs. */
@Pseudo
@Mixin(targets = "com.machinera.mhera.forge.equipment.ForgeSaber", remap = false)
abstract class SaberChargeMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true, require = 0)
    private static void aif$paidCut(LivingHurtEvent event, CallbackInfo ci) {
        if (PoiseCombat.paidSaberContact(event.getSource())) ci.cancel();
    }
}
