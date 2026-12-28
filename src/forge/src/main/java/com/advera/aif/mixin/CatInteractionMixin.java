package com.advera.aif.mixin;

import com.advera.aif.client.CatInput;
import net.minecraftforge.client.event.InputEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.client.events.engine.ControlEngine;

@Mixin(value = ControlEngine.Events.class, remap = false)
abstract class CatInteractionMixin {
    @Inject(method = "interactionEvent", at = @At("HEAD"), cancellable = true)
    private static void aif$allowUse(
            InputEvent.InteractionKeyMappingTriggered event, CallbackInfo ci) {
        if (event.isUseItem() && CatInput.preferUse()) ci.cancel();
    }
}
