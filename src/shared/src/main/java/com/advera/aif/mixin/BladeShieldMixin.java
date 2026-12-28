package com.advera.aif.mixin;

import com.advera.aif.client.BladeTrail;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.item.RenderShield;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Epic Fight shields go directly to ItemRenderer, bypassing the general hand pass. */
@Mixin(value = RenderShield.class, remap = false)
abstract class BladeShieldMixin {
    @Inject(
            method = "renderItemInHand",
            at = {
                @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"),
                @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;m_85849_()V")
            },
            allow = 1)
    private void aif$counter(
            ItemStack item,
            LivingEntityPatch<?> actor,
            InteractionHand hand,
            OpenMatrix4f[] joints,
            MultiBufferSource buffers,
            PoseStack pose,
            int light,
            float partial,
            CallbackInfo ci) {
        if (actor.getOriginal() instanceof Player player) {
            boolean left = hand == InteractionHand.OFF_HAND;
            var display =
                    left
                            ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                            : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            BladeTrail.draw(player, item, display, left, pose, buffers);
        }
    }
}
