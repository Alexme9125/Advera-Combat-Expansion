package com.advera.aif.mixin;

import com.advera.aif.ExecutionSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import yesman.epicfight.world.capabilities.entitypatch.HurtableEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Ordinary guards and timed parries both emit this contact sound before resolving knockback. */
@Mixin(value = HurtableEntityPatch.class, remap = false)
abstract class SaberGuardMixin {
    @Unique
    private static final ResourceLocation AIF_CLASH =
            ResourceLocation.parse("epicfight:entity.hit.clash");

    @ModifyVariable(
            method = "playSound(Lnet/minecraft/sounds/SoundEvent;FFF)V",
            at = @At("HEAD"),
            argsOnly = true)
    private SoundEvent aif$guard(SoundEvent sound) {
        if (sound != null
                && AIF_CLASH.equals(sound.getLocation())
                && (Object) this instanceof ServerPlayerPatch p)
            return ExecutionSounds.impact(p.getOriginal(), p.getPrimaryHand(), true, sound);
        return sound;
    }
}
