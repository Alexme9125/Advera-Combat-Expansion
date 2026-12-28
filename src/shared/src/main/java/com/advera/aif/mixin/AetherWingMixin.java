package com.advera.aif.mixin;

import com.advera.aif.BossAccess;
import com.advera.aif.client.AetherAttacks;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The wing model is a separate layer. Its two angles are reset by the native setup on every draw.
 */
@Pseudo
@Mixin(
        targets = "com.aetherteam.aether.client.renderer.entity.layers.ValkyrieWingsLayer",
        remap = false)
abstract class AetherWingMixin {
    @Inject(method = "setupWingRotation", at = @At("TAIL"))
    private void aif$wings(@Coerce Mob actor, float age, CallbackInfo ci) {
        AetherAttacks.wings(actor, BossAccess.get(this, "wings"), age);
    }
}
