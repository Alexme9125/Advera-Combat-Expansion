package com.advera.aif.client;

import com.advera.aif.FightMob;
import com.advera.aif.PoiseSnapshot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.monster.Spider;
import org.joml.Quaternionf;
import yesman.epicfight.api.animation.JointTransform;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Procedural weight shifts for stagger, collapse and recovery, shared by both rendering paths. */
public final class PoiseReaction {
    private static final float RAD = (float) Math.PI / 180;

    private PoiseReaction() {}

    private enum Body {
        BIPED,
        BEAST,
        CRAWLER,
        FLYER,
        SWIMMER,
        OTHER
    }

    record Motion(float weight, float sway, float shock, float twist, float slam) {
        static Motion sample(LivingEntity mob, float partial, boolean skinned) {
            if (!(mob instanceof Mob) || !mob.isAlive()) return null;
            var view = PoiseClient.view(mob);
            long now = mob.level().getGameTime();
            if (view != null && view.state.boss() != 0) return null;
            var release = ExecutionRecovery.sample(mob, view, partial, 7);
            if (release == null || release.state().boss() != 0) return null;
            if (view != null) view.audit(skinned ? 16 : 32, skinned ? "armature" : "native", now);
            float elapsed = release.age();
            boolean stumble =
                    release.state().phase() == PoiseSnapshot.STAGGER
                            && release.state().executionPlayerId() < 0;
            float wave = Mth.sin(elapsed * .41f);
            // An initial loss of balance, followed by a low breathing motion while held.
            float weight = release.weight() * (.97f + .03f * wave);
            float sway =
                    weight
                            * (.35f * wave + (stumble ? 1 : .45f))
                            * ((mob.getId() & 1) == 0 ? 1 : -1);
            var pulse = PoiseImpact.pulse(mob, now);
            if (pulse == null) {
                float shock = weight * Mth.clamp((mob.hurtTime - partial - 5f) / 5f, 0, 1);
                return new Motion(weight, sway, shock, 0, 0);
            }
            float force = weight * pulse.amplitude(now, partial);
            // Thrusts kick the chest back, slashes twist the torso, and heavy overhead cuts
            // buckle the hips. This is render-local: no knockback or camera transform is applied.
            float twist = force * pulse.side(), slam = force * pulse.down();
            return new Motion(weight, sway + .57f * twist, force - .85f * slam, twist, slam);
        }
    }

    /** Adapt a private pose to the joints supplied by the active Epic Fight renderer. */
    public static Pose armature(Pose input, LivingEntity entity, Armature rig, float partial) {
        Motion m = Motion.sample(entity, partial, true);
        if (m == null) return input;
        // Preserve untouched joint data. Each edited transform is copied before blending.
        Pose pose = new Pose(new HashMap<>(input.getJointTransformData()));
        Rig actor = new Rig(rig, pose, m.weight, .047f * m.slam);
        String root = rig.rootJoint.getName();
        float bend = -14 * m.shock, lean = 8 * m.sway;
        actor.recoil(root, m);
        if (rig.hasJoint("Thigh_R") && rig.hasJoint("Thigh_L")) {
            // One knee stays planted while the other leg braces in front.
            actor.lower(root, .32f);
            actor.turn(root, 0, -8, lean);
            actor.turn("Thigh_L", 79, -7, -5);
            actor.turn("Leg_L", -85, 0, 0);
            actor.turn("Thigh_R", 12, 9, 5);
            actor.turn("Leg_R", -96, 0, 0);
            actor.turn("Torso", -20 - 4 * m.slam, 7 + 11 * m.twist, 3);
            actor.turn("Chest", -13 - bend - 8 * m.slam, -9 + 7 * m.twist, lean);
            actor.turn("Head", -22 - bend - 9 * m.slam, 8 + 4 * m.twist, lean);
            actor.turn("Arm_R", 14 + 10 * m.slam, 0, 12 + 7 * m.shock);
            actor.turn("Arm_L", 11 - 8 * m.slam, 0, -15 - 7 * m.shock);
            actor.turn("Hand_L", 0, 0, -40);
            actor.turn("Hand_R", 0, 0, 8);
        } else if (rig.hasJoint("LL1")) {
            actor.lower(root, .24f);
            actor.turn(root, -9, 0, lean);
            actor.turn("Head", -16 - bend, 0, 0);
            actor.turn("Stomach", 12, 0, 0);
            for (int i = 1; i <= 4; i++) {
                actor.turn("LL" + i, 0, 8 * i, 18 + i * 3);
                actor.turn("RL" + i, 0, -8 * i, -18 - i * 3);
            }
        } else if (rig.hasJoint("Leg_LF")) {
            boolean jointed = rig.hasJoint("Thigh_LF");
            actor.lower(root, jointed ? .24f : rig.hasJoint("Foot_LF") ? .34f : .14f);
            actor.turn(root, -10, 0, lean);
            actor.turn("Head", -23 - bend, 0, 0);
            for (String side : new String[] {"L", "R"}) {
                actor.turn("Thigh_" + side + "F", 44, 0, 0);
                actor.turn("Leg_" + side + "F", jointed ? -117 : 61, 0, 0);
                actor.turn("Foot_" + side + "F", -82, 0, 0);
                actor.turn("Leg_" + side + "B", -31, 0, 0);
            }
        } else if (rig.hasJoint("Wing_L")) {
            actor.lower(root, .12f);
            actor.turn(root, -22, 0, 15 + lean);
            actor.turn("Head", -25 - bend, 0, 0);
            actor.turn("Wing_L", 0, 59, 22);
            actor.turn("Wing_R", 0, -59, -22);
        } else {
            actor.lower(root, .15f);
            actor.turn(root, -14, 0, lean);
            actor.turn("Chest", -19, 0, 0);
            actor.turn("Head", -22 - bend, 0, 0);
            actor.turn("LR1", 42, 0, 0);
            actor.turn("RR1", -38, 0, 0);
        }
        return pose;
    }

    private record Rig(Armature rig, Pose output, float weight, float compression) {
        void recoil(String root, Motion motion) {
            var offset = edit(root).translation();
            offset.x += .052f * motion.twist;
            offset.z += .093f * motion.shock;
        }

        private JointTransform edit(String name) {
            var transform = output.orElseEmpty(name).copy();
            output.putJointData(name, transform);
            return transform;
        }

        void lower(String root, float drop) {
            var offset = edit(root).translation();
            offset.y = Mth.lerp(weight, offset.y, -drop - compression);
        }

        void turn(String name, float pitch, float yaw, float roll) {
            if (!rig.hasJoint(name)) return;
            // Epic Fight stores the inverse of JOML's active joint rotation.
            edit(name)
                    .rotation()
                    .slerp(
                            new Quaternionf()
                                    .rotationXYZ(pitch * RAD, yaw * RAD, roll * RAD)
                                    .conjugate(),
                            weight);
        }
    }

    @FunctionalInterface
    interface Bones {
        void pose(float x, float y, float z, String... names);
    }

    private static Body body(Mob mob, Object model) {
        if (mob instanceof WaterAnimal) return Body.SWIMMER;
        if (mob instanceof Spider) return Body.CRAWLER;
        if (mob instanceof FlyingMob || mob.getNavigation() instanceof FlyingPathNavigation)
            return Body.FLYER;
        var patch = EpicFightCapabilities.getEntityPatch(mob, FightMob.class);
        if (patch != null) {
            String key = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
            if (key.equals("lionfish")
                    || key.equals("symbiocto")
                    || key.equals("cindaria")
                    || key.equals("hippocamtus")
                    || key.equals("the_baby_leviathan")) return Body.SWIMMER;
            if (key.equals("amphithere") || key.equals("hippogryph")) return Body.FLYER;
            return switch (patch.rigName()) {
                case "spider" -> Body.CRAWLER;
                case "hoglin", "ravager" -> Body.BEAST;
                case "biped", "golem" -> Body.BIPED;
                case "vex" -> Body.FLYER;
                default -> Body.OTHER;
            };
        }
        if (model instanceof HumanoidModel<?>) return Body.BIPED;
        if (model instanceof QuadrupedModel<?>) return Body.BEAST;
        return Body.OTHER;
    }

    static Motion sample(LivingEntity entity, float partial) {
        return Motion.sample(entity, partial, false);
    }

    private static void settle(
            Bones bones, String name, ModelPart part, float weight, float x, float y, float z) {
        bones.pose(
                weight * (x - part.xRot / RAD),
                weight * (y - part.yRot / RAD),
                weight * (z - part.zRot / RAD),
                name);
    }

    // Native humanoids have no knee joint. Show the projected height of the folded legs
    // instead of swinging three-block boots through the player. CombatPose restores all scales.
    private static void kneel(
            HumanoidModel<?> body, PoseStack stack, Motion m, Bones bones, boolean giant) {
        float w = m.weight;
        float tilt = (giant ? 39 : 31) * w - 9 * m.shock + (giant ? 4 : 8) * m.slam;
        float bank = (giant ? 13 : 9) * w + 2 * m.sway + 5 * m.twist;
        float hip = .75f - (giant ? .426f : .355f) * w - (giant ? .017f : .038f) * m.slam;
        float back = giant ? .125f : .07f;
        stack.translate(.045f * m.twist, 1.5f - hip, back * w + (giant ? .04f : .085f) * m.shock);
        stack.mulPose(Axis.ZP.rotationDegrees(bank));
        stack.mulPose(Axis.XP.rotationDegrees(tilt));
        stack.translate(0, -.75f, 0);
        float nod = 8 - 12 * m.shock + 7 * m.slam;
        settle(bones, "head", body.head, w, nod, 8 + 13 * m.twist, 2);
        settle(bones, "hat", body.hat, w, nod, 8 + 13 * m.twist, 2);
        settle(bones, "body", body.body, w, 0, 0, 0);
        // Keep both soles under the body. Lean into the left palm, leaving the other arm loose.
        float left = giant ? -55 : -62, right = giant ? -21 : -6;
        float support = giant ? -40 : -29;
        settle(bones, "left_leg", body.leftLeg, w, left, 3, -5);
        settle(bones, "right_leg", body.rightLeg, w, right, -3, 6);
        settle(bones, "right_arm", body.rightArm, w, -24, 4, 9);
        settle(bones, "left_arm", body.leftArm, w, support, -4, -11);
        body.leftLeg.yScale *= 1 - w * (giant ? .65f : .49f);
        body.rightLeg.yScale *= 1 - w * (giant ? .56f : .42f);
        if (giant) body.leftArm.yScale *= 1 + .12f * w;
        if (body instanceof PlayerModel<?> p) {
            settle(bones, "jacket", p.jacket, w, 0, 0, 0);
            settle(bones, "left_pants", p.leftPants, w, left, 3, -5);
            settle(bones, "right_pants", p.rightPants, w, right, -3, 6);
            settle(bones, "right_sleeve", p.rightSleeve, w, -24, 4, 9);
            settle(bones, "left_sleeve", p.leftSleeve, w, support, -4, -11);
            p.leftPants.yScale = body.leftLeg.yScale;
            p.rightPants.yScale = body.rightLeg.yScale;
            p.leftSleeve.yScale = body.leftArm.yScale;
        }
    }

    static void nativeModel(Mob mob, Object model, PoseStack stack, Motion m, Bones bones) {
        Body shape = body(mob, model);
        if (shape == Body.BIPED
                && model instanceof HumanoidModel<?> human
                && Math.abs(human.leftLeg.y - 12) < .5f
                && Math.abs(human.rightLeg.y - 12) < .5f) {
            kneel(human, stack, m, bones, mob.getBbHeight() >= 4.5f);
            return;
        }
        float w = m.weight, lateral = 9 * m.sway, recoil = m.shock * 15;
        float drop, pitch, bank = lateral;
        switch (shape) {
            case BIPED -> {
                drop = .275f;
                pitch = 10;
                bones.pose(23 * w - recoil, 3 * w, lateral, "head", "headjoint", "neck");
                if (model instanceof HumanoidModel<?>)
                    bones.pose(23 * w - recoil, 3 * w, lateral, "hat");
                bones.pose(17 * w, -7 * w, 2 * w, "upperBody", "chest", "body");
                bones.pose(
                        -26 * w,
                        4 * w,
                        12 * w,
                        "right_arm",
                        "armRight",
                        "r_arm",
                        "right_shoulder",
                        "clawsRight");
                bones.pose(
                        -57 * w,
                        -8 * w,
                        -16 * w,
                        "left_arm",
                        "armLeft",
                        "l_arm",
                        "left_shoulder",
                        "clawsLeft");
                bones.pose(-66 * w, -6 * w, -4 * w, "left_leg", "legLeft");
                bones.pose(45 * w, 5 * w, 4 * w, "right_leg", "legRight");
            }
            case BEAST -> {
                drop = .15f;
                pitch = 12;
                bones.pose(
                        19 * w - recoil,
                        0,
                        lateral,
                        "head",
                        "neck",
                        "neck1",
                        "topJaw",
                        "upper_body",
                        "jaw");
                bones.pose(-58 * w, 0, -8 * w, "left_front_leg", "leftThigh", "legL1", "left_leg");
                bones.pose(
                        -56 * w, 0, 8 * w, "right_front_leg", "rightThigh", "legR1", "right_leg");
                bones.pose(23 * w, 0, 0, "tail", "tail1", "body2");
            }
            case CRAWLER -> {
                drop = .2f;
                pitch = 7;
                bones.pose(17 * w - recoil, 0, 0, "head", "neck1", "headBase", "body2", "claw_top");
                for (int i = 0; i < 4; i++) {
                    String section =
                            switch (i) {
                                case 0 -> "front";
                                case 1 -> "middle_front";
                                case 2 -> "middle_hind";
                                default -> "hind";
                            };
                    bones.pose(
                            4 * w,
                            8 * w,
                            27 * w,
                            "left_" + section + "_leg",
                            "leg_" + (i * 2 + 1),
                            "legTopL" + (i + 1));
                    bones.pose(
                            4 * w,
                            -8 * w,
                            -27 * w,
                            "right_" + section + "_leg",
                            "leg_" + (i * 2 + 2),
                            "legTopR" + (i + 1));
                }
            }
            case FLYER -> {
                drop = .12f;
                pitch = 19;
                bank += 12 * w;
                bones.pose(
                        13 * w - recoil, 0, 0, "head", "headBase", "headFront", "neckPivot", "jaw");
                bones.pose(7 * w, 47 * w, 28 * w, "left_wing", "wingL", "wingL2", "cover_left");
                bones.pose(7 * w, -47 * w, -28 * w, "right_wing", "wingR", "wingR2", "cover_right");
                bones.pose(-19 * w, 0, 0, "tail", "tail1", "tail_base", "bodyLower");
            }
            case SWIMMER -> {
                drop = .04f;
                pitch = 7;
                bank += 55 * w;
                bones.pose(-18 * w, 11 * w, 0, "tail", "tail1", "tail2", "octo_head");
                bones.pose(-25 * w, -29 * w, 0, "l_fin", "left_long_fin", "left_tentacle1");
                bones.pose(-25 * w, 29 * w, 0, "r_fin", "right_long_fin", "right_tentacle1");
            }
            default -> {
                drop = .06f;
                pitch = 16;
                bank += 19 * w;
                bones.pose(24 * w - recoil, 0, 0, "head", "neck", "jaw");
            }
        }
        // LivingEntityRenderer has flipped the Y axis; pivot the fall at the hips.
        stack.translate(.05f * m.twist, .78f + drop * w + .045f * m.slam, .075f * m.shock);
        stack.mulPose(Axis.XP.rotationDegrees(pitch * w - recoil * .6f + 9 * m.slam));
        stack.mulPose(Axis.YP.rotationDegrees(11 * m.twist));
        stack.mulPose(Axis.ZP.rotationDegrees(bank));
        stack.translate(0, -.78f, 0);
    }
}
