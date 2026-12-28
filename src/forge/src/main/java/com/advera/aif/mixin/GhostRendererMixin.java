package com.advera.aif.mixin;

import com.advera.aif.client.CombatPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The ghost renderer bypasses LivingEntityRenderer.render, including its setupAnim call. */
@Pseudo
@Mixin(targets = "com.github.alexthe666.iceandfire.client.render.entity.RenderGhost", remap = false)
abstract class GhostRendererMixin {
    @Unique
    private static final String AIF_RENDER_DESC =
            "(Lcom/github/alexthe666/iceandfire/entity/EntityGhost;FFLcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    // getAlphaForRender follows setupAnim inside the renderer's own pushPose / popPose.
    @Inject(
            method = "render" + AIF_RENDER_DESC,
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/github/alexthe666/iceandfire/client/render/entity/RenderGhost;"
                                            + "getAlphaForRender(Lcom/github/alexthe666/iceandfire/entity/EntityGhost;F)F"),
            require = 0)
    private void aif$animateGhost(
            @Coerce LivingEntity ghost,
            float yaw,
            float partialTick,
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            CallbackInfo ci) {
        CombatPose.apply(
                ghost, ((LivingEntityRenderer<?, ?>) (Object) this).getModel(), pose, partialTick);
    }

    // TAIL skips the Forge renderer's early return when a pre-render event is cancelled.
    @Inject(method = "render" + AIF_RENDER_DESC, at = @At("TAIL"), require = 0)
    private void aif$restoreGhost(CallbackInfo ci) {
        CombatPose.restore(((LivingEntityRenderer<?, ?>) (Object) this).getModel());
    }
}
