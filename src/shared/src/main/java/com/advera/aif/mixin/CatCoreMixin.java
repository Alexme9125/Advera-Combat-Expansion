package com.advera.aif.mixin;

import com.advera.aif.CatActions;
import com.advera.aif.CatPoise;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
        targets = {"com.github.L_Ender.cataclysm.items.Void_core"},
        remap = false)
abstract class CatCoreMixin {
    @Inject(
            method = {"use", "m_7203_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(
            Level level,
            Player actor,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> ci) {
        CatPoise.begin(actor, actor.getItemInHand(hand), 0);
    }

    @Inject(
            method = {"use", "m_7203_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(
            Level level,
            Player actor,
            InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> ci) {
        CatPoise.end(actor);
        if (actor instanceof ServerPlayer player
                && ci.getReturnValue().getResult().consumesAction())
            CatActions.instant(player, hand, "void_core");
    }
}
