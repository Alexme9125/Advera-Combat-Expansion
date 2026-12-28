package com.advera.aif.mixin;

import com.advera.aif.CatPoise;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets = {"com.github.L_Ender.cataclysm.items.Gauntlet_of_Bulwark"},
        remap = false)
abstract class CatPulseMixin {
    @Inject(
            method = {"onUseTick", "m_5929_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(
            Level level, LivingEntity actor, ItemStack stack, int left, CallbackInfo ci) {
        CatPoise.pulse(actor);
    }

    @Inject(
            method = {"onUseTick", "m_5929_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(
            Level level, LivingEntity actor, ItemStack stack, int left, CallbackInfo ci) {
        CatPoise.end(actor);
    }
}
