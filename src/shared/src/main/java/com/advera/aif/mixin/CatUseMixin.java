package com.advera.aif.mixin;

import com.advera.aif.CatActions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Use the actual release call so interrupted charges never play a successful release. */
@Mixin(value = ItemStack.class, remap = false)
abstract class CatUseMixin {
    @Unique
    private static final String AIF_RELEASE =
            "(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)V";

    @Inject(
            method = {"releaseUsing" + AIF_RELEASE, "m_41674_" + AIF_RELEASE},
            at = @At("HEAD"))
    private void aif$before(Level world, LivingEntity entity, int remaining, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player)
            CatActions.beginRelease(player, (ItemStack) (Object) this);
    }

    @Inject(
            method = {"releaseUsing" + AIF_RELEASE, "m_41674_" + AIF_RELEASE},
            at = @At("RETURN"))
    private void aif$after(Level world, LivingEntity entity, int remaining, CallbackInfo ci) {
        if (entity instanceof ServerPlayer player) CatActions.endRelease(player);
    }
}
