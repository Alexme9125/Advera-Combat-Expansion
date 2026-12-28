package com.advera.aif.mixin;

import com.advera.aif.CatActions;
import com.advera.aif.CatPoise;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.items.Tidal_Claws",
            "com.github.L_Ender.cataclysm.items.Ancient_Spear"
        },
        remap = false)
abstract class CatTendonMixin {
    @Inject(
            method = {"launchTendonsAt"},
            at = @At("HEAD"),
            require = 0)
    private void aif$startTendonsAt(
            ItemStack stack,
            LivingEntity actor,
            Entity victim,
            CallbackInfoReturnable<Boolean> ci) {
        CatPoise.begin(actor, stack, 0);
    }

    @Inject(
            method = {"launchTendonsAt"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finishTendonsAt(
            ItemStack stack,
            LivingEntity actor,
            Entity victim,
            CallbackInfoReturnable<Boolean> ci) {
        CatPoise.end(actor);
        if (actor instanceof ServerPlayer player && ci.getReturnValueZ())
            CatActions.left(player, stack);
    }

    @Inject(
            method = {"launchTornado"},
            at = @At("HEAD"),
            require = 0)
    private void aif$startTornado(
            ItemStack stack, LivingEntity actor, CallbackInfoReturnable<Boolean> ci) {
        CatPoise.begin(actor, stack, 0);
    }

    @Inject(
            method = {"launchTornado"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finishTornado(
            ItemStack stack, LivingEntity actor, CallbackInfoReturnable<Boolean> ci) {
        CatPoise.end(actor);
        if (actor instanceof ServerPlayer player && ci.getReturnValueZ())
            CatActions.left(player, stack);
    }
}
