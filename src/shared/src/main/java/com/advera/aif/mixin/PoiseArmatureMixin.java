package com.advera.aif.mixin;

import com.advera.aif.client.PoiseReaction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Apply only to Epic Fight's render-local pose, never to its gameplay pose or collider matrices.
 */
@Mixin(value = PatchedEntityRenderer.class, remap = false)
abstract class PoiseArmatureMixin {
    @ModifyVariable(
            method = "setArmaturePose",
            at = @At("STORE"),
            ordinal = 0,
            require = 1,
            allow = 1)
    private Pose aif$reaction(
            Pose input, LivingEntityPatch<?> owner, Armature armature, float partial) {
        return PoiseReaction.armature(input, owner.getOriginal(), armature, partial);
    }
}
