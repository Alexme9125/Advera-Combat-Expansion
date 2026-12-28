package com.advera.aif;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.AnimationClip;
import yesman.epicfight.api.animation.Pose;

/** Offline pose sampling with the installed Epic Fight runtime. No world or renderer is needed. */
public final class ExecutionRigProbe {
    private ExecutionRigProbe() {}

    private static void check(boolean success, String message) {
        if (!success) throw new AssertionError(message);
    }

    private static Quaternionf local(Pose pose, String name) {
        return new Quaternionf(pose.get(name).rotation()).conjugate();
    }

    // Reconstruct the end of each limb independently from the baked local rotations.
    private static Vector3f endpoint(Pose pose, boolean arm, int side) {
        var suffix = side > 0 ? "_R" : "_L";
        var parent = local(pose, "Root");
        if (arm) parent.mul(local(pose, "Torso")).mul(local(pose, "Chest"));
        var start = new Vector3f((arm ? .375f : .125f) * side, arm ? 0 : -.003f, 0).rotate(parent);
        if (!arm) {
            var root = pose.get("Root").translation();
            start.add(root.x, root.y, root.z);
        }
        var axis =
                parent.rotateX((float) Math.PI).mul(local(pose, (arm ? "Arm" : "Thigh") + suffix));
        start.add(new Vector3f(0, arm ? .300f : .375f, 0).rotate(axis));
        axis.mul(local(pose, (arm ? "Hand" : "Leg") + suffix));
        if (arm) axis.rotateX(-.11f);
        return start.add(new Vector3f(0, arm ? .273f : .375f, 0).rotate(axis));
    }

    // In the shoulder frame, reconstruct the blade axis after the root has turned. A sideways
    // grip may point straight at the victim halfway through a turn, even if both keys look safe.
    private static void highCarry(Pose pose, float tick) {
        var axis =
                local(pose, "Root")
                        .mul(local(pose, "Torso"))
                        .mul(local(pose, "Chest"))
                        .rotateX((float) Math.PI)
                        .mul(local(pose, "Arm_R"))
                        .mul(local(pose, "Hand_R"))
                        .rotateX(-.11f - 3.123f)
                        .mul(local(pose, "Tool_R"));
        var step = new Vector3f(0, 0, -.05f).rotate(axis);
        var point = endpoint(pose, true, 1);
        for (int n = 0; n < 28; n++) {
            point.add(step);
            check(
                    point.z > -1.02f || point.y > .36f || Math.abs(point.x) > .42f,
                    "premature front sweep " + tick + " at " + point);
        }
    }

    private static void sample(ExecutionChoreography.Move move, AnimationClip clip, boolean wet) {
        var kind = move.name();
        float step = ExecutionFootwork.advance(wet);
        for (int i = 0; i <= move.duration() * 4; i++) {
            float t = i * .25f;
            var pose = clip.getPoseInTime(t * .05f);
            if (kind.equals("energy") && t >= 3 && t <= 19) highCarry(pose, t);
            float progress = ExecutionRig.approach(kind, t, move.hitTick(), move.duration());
            pose.get("Root").translation().z -= step * progress;
            if (wet) ExecutionRig.swim(pose, t, progress, 0, 0);
            else ExecutionRig.plant(pose, kind, t, step, progress);
            for (var transform : pose.getJointTransformData().values()) {
                var p = transform.translation();
                if (!Float.isFinite(p.x + p.y + p.z)
                        || !(Math.abs(transform.rotation().lengthSquared() - 1) < .001f))
                    throw new AssertionError("Invalid transform at " + kind + " tick " + t);
            }
            if (kind.equals("glass") && t >= 20 && t <= 22) {
                float gap = endpoint(pose, true, 1).distance(endpoint(pose, true, -1));
                check(gap < .17f, "Glass brace " + gap + " at " + t);
            }
        }
        if (kind.equals("energy_red")) {
            int side = move.leftLead() ? -1 : 1;
            var waiting = endpoint(clip.getPoseInTime(.50f), true, side);
            var pierce = endpoint(clip.getPoseInTime(.60f), true, side);
            var hold = endpoint(clip.getPoseInTime(.90f), true, side);
            var exit = endpoint(clip.getPoseInTime(1.20f), true, side);
            check(
                    waiting.z - pierce.z > .42f && pierce.z < -.43f,
                    "red entry " + waiting + " " + pierce);
            check(
                    hold.distance(pierce) < .25f && exit.distance(hold) > .54f,
                    "red hold and release " + hold + " " + exit);
        } else if (move.quantum() || kind.startsWith("dual_")) {
            // Reconstruct both wrists after arm-length limits, including mirrored and boss clips.
            int side = move.leftLead() ? -1 : 1;
            int hit = move.hitTick();
            var ready = endpoint(clip.getPoseInTime((hit - 5) * .05f), true, side);
            var loaded = endpoint(clip.getPoseInTime((hit - 2) * .05f), true, side);
            var contact = endpoint(clip.getPoseInTime(hit * .05f), true, side);
            var through = endpoint(clip.getPoseInTime((hit + 2) * .05f), true, side);
            var guard = endpoint(clip.getPoseInTime(hit * .05f), true, -side);
            check(
                    ready.distance(loaded) < .34f && loaded.distance(contact) > .42f,
                    kind + " no loaded stroke " + ready + " " + loaded + " " + contact);
            check(
                    contact.z < -.37f && guard.z - contact.z > .33f,
                    kind + " both hands striking " + side + " " + contact + " " + guard);
            if (move.quantum())
                check(through.y - loaded.y > .58f, kind + " weak lift " + loaded + " " + through);
            if (kind.equals("dual_sword"))
                check(loaded.y - through.y > .53f, kind + " weak cleave");
            if (kind.equals("dual_dagger"))
                check(
                        loaded.z - contact.z > .48f && through.distance(contact) < .2f,
                        kind + " stab and hold");
        }
        if (kind.equals("glass")) {
            var a = clip.getPoseInTime(.5f);
            var b = clip.getPoseInTime(.8f);
            for (var name : a.getJointTransformData().keySet()) {
                var p = a.get(name).translation();
                var q = b.get(name).translation();
                check(
                        Math.abs(local(a, name).dot(local(b, name))) > .9999f
                                && Math.abs(p.x - q.x) + Math.abs(p.y - q.y) + Math.abs(p.z - q.z)
                                        < .0001f,
                        "Glass drift at " + name);
            }
        }
    }

    private static void load(ExecutionChoreography.Move move, boolean variant) {
        sample(move, ExecutionRig.bake(move), false);
        for (var stroke : BossMotionStyle.Stroke.values()) {
            for (boolean wet : new boolean[] {false, true})
                sample(move, BossMotionClips.clip(move, variant, stroke, wet), wet);
        }
    }

    /** Exercise all weapon and encounter variants without entering a save. */
    public static void main(String[] args) {
        for (var move : ExecutionChoreography.ALL) load(move, false);
        for (var move : ExecutionChoreography.VARIANTS.values()) load(move, true);
        for (var move : ExecutionChoreography.HAND_VARIANTS.values()) load(move, false);
        var clip = ExecutionRig.bake(ExecutionChoreography.find("sword"));
        for (int t = 8; t <= 19; t++) {
            var pose = clip.getPoseInTime(t * .05f);
            pose.get("Root").translation().z -= .82f;
            ExecutionRig.plant(pose, "sword", t, .82f, 1);
            var foot = endpoint(pose, false, -1);
            check(foot.distance(-.19f, -.75f, -1.07f) < .01f, "support foot at " + t + " " + foot);
        }
    }
}
