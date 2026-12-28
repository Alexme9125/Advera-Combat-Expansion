package com.advera.aif.mixin;

import com.advera.aif.CatActions;
import com.advera.aif.CatPoise;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.items.Infernal_forge",
            "com.github.L_Ender.cataclysm.items.Void_forge"
        },
        remap = false)
abstract class CatForgeMixin {
    @Inject(
            method = {"useOn", "m_6225_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(UseOnContext context, CallbackInfoReturnable<InteractionResult> ci) {
        CatPoise.begin(context.getPlayer(), context.getItemInHand(), 0);
    }

    @Inject(
            method = {"useOn", "m_6225_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(UseOnContext context, CallbackInfoReturnable<InteractionResult> ci) {
        CatPoise.end(context.getPlayer());
        if (context.getPlayer() instanceof ServerPlayer player
                && ci.getReturnValue().consumesAction())
            CatActions.instant(player, context.getHand(), CatPoise.path(context.getItemInHand()));
    }
}
