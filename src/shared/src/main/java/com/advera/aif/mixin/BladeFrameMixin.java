package com.advera.aif.mixin;

import com.advera.aif.client.BladeTrail;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Retain the camera transform before player-specific pose and equipment layers are applied. */
@Mixin(value = EntityRenderDispatcher.class, remap = false)
abstract class BladeFrameMixin {
    @Unique
    private static final String AIF_FRAME =
            "(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(
            method = {"render" + AIF_FRAME, "m_114384_" + AIF_FRAME},
            at = @At("HEAD"),
            allow = 1)
    private void aif$startFrame(
            Entity entity,
            double x,
            double y,
            double z,
            float yaw,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        if (entity instanceof Player player) BladeTrail.begin(player, pose, x, y, z, partial);
    }

    @Inject(
            method = {"render" + AIF_FRAME, "m_114384_" + AIF_FRAME},
            at = @At("RETURN"))
    private void aif$endFrame(
            Entity entity,
            double x,
            double y,
            double z,
            float yaw,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            CallbackInfo ci) {
        if (entity instanceof Player player) BladeTrail.end(player, pose);
    }
}
