package com.advera.aif.mixin;

import com.advera.aif.client.BossAttackScene;
import com.advera.aif.client.BossMotionScene;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drive the whole rendered silhouette for renderers with or without a vanilla skeleton. */
@Mixin(value = EntityRenderDispatcher.class, remap = false)
abstract class MotionFrameMixin {
    @Unique
    private static final String AIF_BOSS_FRAME =
            "(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(
            method = {"render" + AIF_BOSS_FRAME, "m_114384_" + AIF_BOSS_FRAME},
            at = @At("HEAD"),
            allow = 1)
    private void aif$beginBoss(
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
        if (entity instanceof Mob mob) BossMotionScene.begin(mob, pose, x, y, z, partial);
    }

    @Inject(
            method = {"render" + AIF_BOSS_FRAME, "m_114384_" + AIF_BOSS_FRAME},
            at = @At("RETURN"))
    private void aif$finishBoss(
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
        if (entity instanceof Mob mob) {
            BossMotionScene.end(mob, pose);
            BossAttackScene.effects(mob, partial, pose, buffers, x, y, z);
        }
    }
}
