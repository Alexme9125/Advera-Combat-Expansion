package com.advera.aif.mixin;

import com.advera.aif.client.GatlingMuzzle;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the original beam texture, light and draw call, with a per-shot model transform. */
@Pseudo
@Mixin(
        targets = "com.github.L_Ender.cataclysm.client.render.entity.Laser_Beam_Renderer",
        remap = false)
abstract class GatlingBeamMixin {
    @Unique
    private static final String AIF_BEAM =
            "(Lcom/github/L_Ender/cataclysm/entity/projectile/Laser_Beam_Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(
            method = {"render" + AIF_BEAM, "m_7392_" + AIF_BEAM},
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void aif$barrel(
            @Coerce Projectile bolt,
            float yaw,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        pose.pushPose();
        if (!GatlingMuzzle.place(bolt, partial, pose)) {
            pose.popPose();
            ci.cancel();
        }
    }

    @Inject(
            method = {"render" + AIF_BEAM, "m_7392_" + AIF_BEAM},
            at = @At("RETURN"),
            require = 0)
    private void aif$restore(
            @Coerce Projectile bolt,
            float yaw,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        pose.popPose();
    }
}
