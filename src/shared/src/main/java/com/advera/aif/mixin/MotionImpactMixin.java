package com.advera.aif.mixin;

import com.advera.aif.ExecutionEffects.Contact;
import com.advera.aif.client.BossImpact;
import com.advera.aif.client.PoiseImpact;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An underwater or multipart strike replaces the generic kneeling target's ground effect. */
@Mixin(value = PoiseImpact.class, remap = false)
abstract class MotionImpactMixin {
    @Inject(method = "receive", at = @At("HEAD"), cancellable = true)
    private static void aif$partImpact(Contact contact, CallbackInfo ci) {
        if (BossImpact.receive(contact)) ci.cancel();
    }
}
