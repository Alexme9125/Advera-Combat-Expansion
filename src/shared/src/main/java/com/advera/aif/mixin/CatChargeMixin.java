package com.advera.aif.mixin;

import com.advera.aif.CatPoise;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.capabilities.ChargeCapability$ChargeCapabilityImp",
            "com.github.L_Ender.cataclysm.capabilities.RenderRushCapability$RenderRushCapabilityImp",
            "com.github.L_Ender.cataclysm.Attachment.ChargeAttachment",
            "com.github.L_Ender.cataclysm.Attachment.RenderRushAttachment"
        },
        remap = false)
abstract class CatChargeMixin {
    @Inject(
            method = {"tick"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(LivingEntity actor, CallbackInfo ci) {
        if (actor instanceof net.minecraft.server.level.ServerPlayer)
            CatPoise.charge(actor, getClass().getName().contains("RenderRush"));
    }

    @Inject(
            method = {"tick"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(LivingEntity actor, CallbackInfo ci) {
        CatPoise.end(actor);
    }
}
