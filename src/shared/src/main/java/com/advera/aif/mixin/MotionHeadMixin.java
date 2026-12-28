package com.advera.aif.mixin;

import com.advera.aif.client.BossMotionBones;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Optional head passes. Use only the concrete model overload, never its compiler bridge. */
@Pseudo
@Mixin(
        targets = {
            "twilightforest.client.model.entity.HydraHeadModel",
            "twilightforest.client.model.entity.newmodels.NewHydraHeadModel",
            "com.github.alexthe666.iceandfire.client.model.ModelHydraHead",
            "com.iafenvoy.iceandfire.render.model.HydraHeadModel"
        },
        remap = false)
abstract class MotionHeadMixin {
    @Inject(
            method = {
                "setupAnim(Lcom/github/alexthe666/iceandfire/entity/EntityHydra;FFFFF)V",
                "m_6973_(Lcom/github/alexthe666/iceandfire/entity/EntityHydra;FFFFF)V",
                "setupAnim(Lcom/iafenvoy/iceandfire/entity/HydraEntity;FFFFF)V",
                "prepareMobModel(Ltwilightforest/entity/boss/HydraHead;FFF)V",
                "m_6839_(Ltwilightforest/entity/boss/HydraHead;FFF)V"
            },
            at = @At("HEAD"),
            require = 0)
    private void aif$clearHead(CallbackInfo ci) {
        BossMotionBones.restore(this);
    }

    @Inject(
            method = {
                "setupAnim(Lcom/github/alexthe666/iceandfire/entity/EntityHydra;FFFFF)V",
                "m_6973_(Lcom/github/alexthe666/iceandfire/entity/EntityHydra;FFFFF)V",
                "setupAnim(Lcom/iafenvoy/iceandfire/entity/HydraEntity;FFFFF)V",
                "setupAnim(Ltwilightforest/entity/boss/HydraHead;FFFFF)V",
                "m_6973_(Ltwilightforest/entity/boss/HydraHead;FFFFF)V"
            },
            at = @At("TAIL"),
            require = 0)
    private void aif$head(
            @Coerce Entity entity,
            float limb,
            float speed,
            float age,
            float yaw,
            float pitch,
            CallbackInfo ci) {
        BossMotionBones.head(entity, this, age - (float) Math.floor(age));
    }
}
