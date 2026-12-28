package com.advera.aif.mixin;

import com.advera.aif.CatSkillPose;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.client.renderer.patched.entity.PPlayerRenderer;
import yesman.epicfight.client.world.capabilites.entitypatch.player.AbstractClientPlayerPatch;

/** The vanilla use-item arm correction must finish before we place hands on the skill grips. */
@Mixin(value = PPlayerRenderer.class, remap = false)
abstract class CatSkillPoseMixin {
    @Inject(
            method =
                    "setJointTransforms(Lyesman/epicfight/client/world/capabilites/entitypatch/player/AbstractClientPlayerPatch;Lyesman/epicfight/api/model/Armature;Lyesman/epicfight/api/animation/Pose;F)V",
            at = @At("TAIL"),
            require = 1,
            allow = 1)
    private void aif$skillPose(
            AbstractClientPlayerPatch<AbstractClientPlayer> actor,
            Armature rig,
            Pose pose,
            float partial,
            CallbackInfo ci) {
        if (rig.hasJoint("Tool_R") && rig.hasJoint("Tool_L"))
            CatSkillPose.apply(actor, pose, partial);
    }
}
