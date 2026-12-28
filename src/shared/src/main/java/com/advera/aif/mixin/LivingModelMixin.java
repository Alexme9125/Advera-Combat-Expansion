package com.advera.aif.mixin;

import com.advera.aif.client.CombatPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LivingEntityRenderer.class, remap = false)
abstract class LivingModelMixin {
    @Unique
    private static final String AIF_DESC =
            "(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Unique private static final String AIF_MODEL = "Lnet/minecraft/client/model/EntityModel;";
    @Unique private static final String AIF_SETUP = "(Lnet/minecraft/world/entity/Entity;FFFFF)V";

    // Named and Forge SRG forms. Exactly one must match. This point is after setupAnim,
    // before the main pass and equipment layers, inside the renderer's own pushPose.
    @Inject(
            method = {"render" + AIF_DESC, "m_7392_" + AIF_DESC},
            at = {
                @At(
                        value = "INVOKE",
                        target = AIF_MODEL + "setupAnim" + AIF_SETUP,
                        shift = At.Shift.AFTER),
                @At(
                        value = "INVOKE",
                        target = AIF_MODEL + "m_6973_" + AIF_SETUP,
                        shift = At.Shift.AFTER)
            },
            require = 1,
            allow = 1)
    private void aif$apply(
            LivingEntity mob,
            float yaw,
            float partialTick,
            PoseStack stack,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        CombatPose.apply(
                mob, ((LivingEntityRenderer<?, ?>) (Object) this).getModel(), stack, partialTick);
    }

    @Inject(
            method = {"render" + AIF_DESC, "m_7392_" + AIF_DESC},
            at = @At("TAIL"))
    private void aif$restore(CallbackInfo ci) {
        CombatPose.restore(((LivingEntityRenderer<?, ?>) (Object) this).getModel());
    }
}
