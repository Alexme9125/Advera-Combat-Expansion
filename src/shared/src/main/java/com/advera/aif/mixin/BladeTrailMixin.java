package com.advera.aif.mixin;

import com.advera.aif.client.BladeTrail;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** This pass sees both vanilla and Epic Fight's final hand transforms, including mirrored hands. */
@Mixin(value = ItemInHandRenderer.class, remap = false)
abstract class BladeTrailMixin {
    @Unique
    private static final String AIF_ITEM =
            "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(
            method = {"renderItem" + AIF_ITEM, "m_269530_" + AIF_ITEM},
            at = @At("TAIL"),
            allow = 1)
    private void aif$trace(
            LivingEntity actor,
            ItemStack stack,
            ItemDisplayContext display,
            boolean left,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        if (actor instanceof Player player && !stack.isEmpty())
            BladeTrail.draw(player, stack, display, left, poses, buffers);
    }
}
