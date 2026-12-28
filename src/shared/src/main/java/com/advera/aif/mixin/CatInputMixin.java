package com.advera.aif.mixin;

import com.advera.aif.client.CatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.client.events.engine.ControlEngine;

@Mixin(value = ControlEngine.class, remap = false)
abstract class CatInputMixin {
    @Inject(method = "maybeDodge", at = @At("HEAD"), cancellable = true)
    private void aif$coil(CallbackInfo ci) {
        if (com.advera.aif.client.ManualKeys.dodge()) ci.cancel();
    }

    @Inject(method = "maybePerformMoverSkill", at = @At("HEAD"), cancellable = true)
    private void aif$mover(CallbackInfo ci) {
        if (com.advera.aif.client.ManualKeys.move()) ci.cancel();
    }

    @Inject(method = "maybeGuard", at = @At("HEAD"), cancellable = true)
    private void aif$guardOrUse(CallbackInfo ci) {
        if (CatInput.preferUse()) ci.cancel();
    }
}
