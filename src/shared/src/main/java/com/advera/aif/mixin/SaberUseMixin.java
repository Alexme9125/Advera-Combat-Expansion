package com.advera.aif.mixin;

import com.advera.aif.client.SaberInput;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Let block and entity interactions resolve normally before filtering the held item's use. */
@Mixin(value = MultiPlayerGameMode.class, remap = false)
abstract class SaberUseMixin {
    @Inject(
            method = {"useItem", "m_233721_"},
            at = @At("HEAD"),
            cancellable = true)
    private void aif$saberUse(
            Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        var result = SaberInput.filter(player, hand);
        if (result != null) cir.setReturnValue(result);
    }
}
