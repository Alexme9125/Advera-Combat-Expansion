package com.advera.aif;

import com.advera.aif.client.CatPoseState;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import yesman.epicfight.api.animation.AnimationClip;
import yesman.epicfight.api.animation.JointTransform;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/** Render-local biped layer. The native use timer and the confirmed release drive the pose. */
public final class CatSkillPose {
    private static final float RAD = (float) Math.PI / 180;
    private static final Map<String, AnimationClip> NORMAL = new HashMap<>();
    private static final Map<String, AnimationClip> OTHER = new HashMap<>();
    private static final Map<Player, Windup> LAST = new WeakHashMap<>();

    private record Windup(String weapon, InteractionHand hand, float frame, int tick) {}

    private CatSkillPose() {}

    /** Apply after the renderer has resolved hand-use overrides, before it binds the equipment. */
    public static void apply(PlayerPatch<?> actor, Pose render, float partial) {
        var player = actor.getOriginal();
        if (!actor.isEpicFightMode()) return;
        var state = CatPoseState.sample(player, partial);
        if (state == null) return;
        String id = state.weapon();
        boolean claw = id.equals("tidal_claws");
        boolean off = state.hand() == InteractionHand.OFF_HAND;
        if (id.equals("ancient_spear") || claw && state.releasing() && state.alternate()) {
            followSwing(render, state, claw, off);
            return;
        }
        var table = state.alternate() ? OTHER : NORMAL;
        var clip = table.computeIfAbsent(id, key -> CatSkillClips.bake(key, state.alternate()));
        if (clip == null) return;
        float t = state.ticks();
        float progress = Mth.clamp(state.progress(), 0, 1);
        boolean fire = state.releasing();
        boolean instant =
                switch (id) {
                    case "void_forge", "infernal_forge", "void_core" -> true;
                    default -> false;
                };
        float frame = fire ? 20 + 16 * progress : holdFrame(id, t, progress);
        float amount = fire ? smooth((1 - progress) / .35f) : smooth(t / 3.3f);
        if (instant) amount *= smooth((t + .45f) / 1.75f);
        if (amount <= 0) return;
        Pose target = clip.getPoseInTime(frame * .05f);
        if (!fire) {
            LAST.put(player, new Windup(id, state.hand(), frame, player.tickCount));
            sustain(target, id, t, progress);
        } else if (!instant && t < 2.5f) {
            // A short draw can also launch a projectile. Blend directly from the sampled
            // draw length instead of snapping to a fully cocked shoulder on that frame.
            Windup last = LAST.get(player);
            if (last != null
                    && last.weapon().equals(id)
                    && last.hand() == state.hand()
                    && player.tickCount - last.tick() < 8
                    && last.frame() < 19.95f)
                target =
                        Pose.interpolatePose(
                                clip.getPoseInTime(last.frame() * .05f), target, smooth(t / 2.5f));
        }

        boolean ranged =
                switch (id) {
                    case "wither_assault_shoulder_weapon",
                            "void_assault_shoulder_weapon",
                            "laser_gatling",
                            "wrath_of_the_desert",
                            "cursed_bow" ->
                            true;
                    default -> false;
                };
        // The two-handed ranged renderer takes its correction from Tool_L for both hands.
        // Other skills are authored with the actual using hand on the right.
        boolean mirror = ranged ? actor.isMirrorMode() : off;
        float mobility = Mth.clamp(player.walkAnimation.speed(partial) * 1.9f, 0, 1);
        if (player.isPassenger() || player.isFallFlying() || player.isSwimming()) mobility = 1;
        float stance = amount * (1 - mobility);
        orient(target, actor, partial, id, ranged, mirror, state.alternate());
        for (var entry : target.getJointTransformData().entrySet()) {
            String name = entry.getKey();
            var part = entry.getValue();
            if (mirror) {
                if (name.endsWith("_L")) name = name.substring(0, name.length() - 1) + "R";
                else if (name.endsWith("_R")) name = name.substring(0, name.length() - 1) + "L";
                var q = part.rotation();
                q.set(q.x, -q.y, -q.z, q.w);
                part.translation().x *= -1;
            }
            float weight =
                    switch (name) {
                        case "Root", "Thigh_R", "Thigh_L", "Leg_R", "Leg_L", "Knee_R", "Knee_L" ->
                                stance;
                        default -> amount;
                    };
            if (weight > 0) blend(render, name, part, weight);
        }
        // Vanilla and EF sometimes rotate a shoulder independently while drawing or blocking.
        // The solver has already included both shoulders in the authored reach.
        for (String side : new String[] {"Shoulder_R", "Shoulder_L"}) {
            if (render.hasTransform(side)) blend(render, side, JointTransform.empty(), amount);
        }
    }

    private static void blend(Pose render, String name, JointTransform sample, float weight) {
        var transform =
                weight >= 1
                        ? sample
                        : JointTransform.interpolate(render.orElseEmpty(name), sample, weight);
        render.putJointData(name, transform);
    }

    private static float smooth(float v) {
        float u = Mth.clamp(v, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static float holdFrame(String id, float ticks, float progress) {
        if (progress < 1) return 20 * progress;
        return switch (id) {
            // The guarding gauntlet repeatedly draws in. The shredder follows a shorter stroke.
            case "gauntlet_of_guard" -> 16 + 4 * Mth.cos((ticks - 12) * .37f);
            case "meat_shredder" -> 18 + 2 * Mth.cos((ticks - 7) * .86f);
            case "tidal_claws" -> 18 + 2 * Mth.cos((ticks - 7) * .43f);
            default -> 20;
        };
    }

    private static void sustain(Pose pose, String id, float ticks, float progress) {
        var root = pose.get("Root").translation();
        float breath = Mth.sin(ticks * .21f) * progress;
        root.y += .009f * breath;
        pose.get("Chest").rotation().rotateX(.016f * breath);
        switch (id) {
            case "gauntlet_of_bulwark" -> {
                // The native push happens once at tick 20, even if crouching prevents the rush.
                float shock = smooth((ticks - 19) / 1.2f) * smooth((26 - ticks) / 5.6f);
                root.z -= .15f * shock;
                root.y -= .07f * shock;
                pose.get("Chest").rotation().rotateX(.18f * shock);
            }
            case "laser_gatling" -> {
                float recoil = .5f * (1 + Mth.cos(ticks * Mth.PI)) * progress;
                root.z += .03f * recoil;
                pose.get("Chest").rotation().rotateX(-.045f * recoil);
                pose.get("Tool_L").rotation().rotateX(-.027f * recoil);
            }
            case "meat_shredder" -> {
                float load = Mth.sin(ticks * 2.6f) * progress;
                root.z += .012f * load;
                pose.get("Chest").rotation().rotateZ(.022f * load);
            }
            case "gauntlet_of_maelstrom" -> {
                float circle = ticks * .27f;
                pose.get("Arm_R")
                        .rotation()
                        .rotateZ(.15f * Mth.sin(circle) * progress)
                        .rotateX(.12f * Mth.cos(circle) * progress);
                pose.get("Tool_R").rotation().rotateZ(.31f * Mth.sin(circle) * progress);
            }
            case "the_incinerator", "the_annihilator", "the_immolator", "brontes" -> {
                float strength = smooth((progress - .6f) / .4f);
                pose.get("Torso").rotation().rotateZ(.012f * Mth.sin(ticks * 1.34f) * strength);
            }
            default -> {}
        }
    }

    private static void orient(
            Pose pose,
            PlayerPatch<?> actor,
            float partial,
            String id,
            boolean ranged,
            boolean mirror,
            boolean alternate) {
        var p = actor.getOriginal();
        boolean aim =
                ranged
                        || switch (id) {
                            case "coral_spear",
                                    "coral_bardiche",
                                    "brontes",
                                    "astrape",
                                    "tidal_claws",
                                    "meat_shredder" ->
                                    true;
                            case "soul_render", "ceraunus" -> !alternate;
                            default -> false;
                        };
        float elevation = Mth.lerp(partial, p.xRotO, p.getXRot()) * RAD;
        float pitch = Mth.clamp(elevation, -1.15f, 1.15f) * (aim ? .89f : .12f);
        float body = Mth.rotLerp(partial, actor.getYRotO(), actor.getYRot());
        float look = Mth.rotLerp(partial, p.yRotO, p.getYRot());
        float yaw = Mth.clamp(Mth.wrapDegrees(body - look), -50, 50) * RAD * (mirror ? -1 : 1);
        // Apply aim in world-facing axes around the waist. The action rig stores conjugate
        // quaternions, so the inverse hip carries the view rotation into torso space.
        var hip = pose.get("Root").rotation();
        var aimRotation = new Quaternionf().rotationYXZ(yaw, -pitch, 0).conjugate();
        pose.get("Torso")
                .rotation()
                .mul(hip)
                .mul(aimRotation)
                .mul(new Quaternionf(hip).conjugate());
        pose.get("Head").rotation().rotateX(Mth.clamp(elevation - pitch - .16f, -.57f, .57f));
    }

    // These casts accompany a genuine melee attack. Keep its weapon path and grip intact.
    private static void followSwing(Pose pose, CatPoseState state, boolean claw, boolean off) {
        float t = state.progress();
        float thrust = smooth(t / .15f) * smooth((.68f - t) / .49f);
        float returnSwing = smooth((t - .27f) / .3f) * smooth((1 - t) / .42f);
        float drive = thrust - .46f * returnSwing;
        float side = off ? -1 : 1;
        var root = pose.orElseEmpty("Root").copy();
        root.translation().z -= (claw ? .09f : .17f) * thrust;
        root.translation().y -= (claw ? .09f : .055f) * thrust;
        pose.putJointData("Root", root);
        var ribs = pose.orElseEmpty("Chest").copy();
        ribs.rotation()
                .rotateX((claw ? .16f : .11f) * drive)
                .rotateY(-side * (claw ? .24f : .14f) * drive)
                .rotateZ(side * (claw ? .13f : .045f) * drive);
        pose.putJointData("Chest", ribs);
        var wrist = pose.orElseEmpty(off ? "Tool_L" : "Tool_R").copy();
        wrist.rotation().rotateZ(side * (claw ? .36f : .21f) * drive);
        pose.putJointData(off ? "Tool_L" : "Tool_R", wrist);
    }
}
