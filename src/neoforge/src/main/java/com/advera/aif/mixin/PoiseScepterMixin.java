package com.advera.aif.mixin;

import com.advera.aif.PoiseDamage;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Attribute only the scepter's immediate pulse, never its ongoing wither status. */
@Pseudo
@Mixin(targets = "com.iafenvoy.iceandfire.item.CockatriceScepterItem", remap = false)
abstract class PoiseScepterMixin {
    @Inject(method = "attackTargets", at = @At("HEAD"), require = 0)
    private void aif$channel(LivingEntity caster, ItemStack stack, CallbackInfo ci) {
        PoiseDamage.channel(caster, null);
    }

    @Inject(method = "attackTargets", at = @At("RETURN"), require = 0)
    private void aif$end(CallbackInfo ci) {
        PoiseDamage.endChannel();
    }
}
