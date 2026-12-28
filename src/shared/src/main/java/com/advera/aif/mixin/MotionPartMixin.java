package com.advera.aif.mixin;

import com.advera.aif.client.BossMotionScene;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Twilight Forest draws the Hydra's heads and the Naga's segments in separate passes. */
@Pseudo
@Mixin(targets = "twilightforest.client.renderer.entity.TFPartRenderer", remap = false)
abstract class MotionPartMixin {
    @Unique
    private static final String AIF_PART_DESC =
            "(Ltwilightforest/entity/TFPart;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(
            method = {"render" + AIF_PART_DESC, "m_7392_" + AIF_PART_DESC},
            at = @At("HEAD"),
            require = 0)
    private void aif$part(
            @Coerce Entity part,
            float yaw,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        BossMotionScene.part(part, pose, partial);
    }

    @Inject(
            method = {"render" + AIF_PART_DESC, "m_7392_" + AIF_PART_DESC},
            at = @At("RETURN"),
            require = 0)
    private void aif$finishPart(
            @Coerce Entity part,
            float yaw,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        BossMotionScene.end(part, pose);
    }
}
