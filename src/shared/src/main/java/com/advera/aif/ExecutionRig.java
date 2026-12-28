package com.advera.aif;

import com.advera.aif.ExecutionChoreography.Beat;
import com.advera.aif.ExecutionChoreography.Grip;
import com.advera.aif.ExecutionChoreography.Move;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.AnimationClip;
import yesman.epicfight.api.animation.JointTransform;
import yesman.epicfight.api.animation.Keyframe;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.animation.TransformSheet;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Bake both limbs and both weapon sockets in the biped's rest frame, once per clip. */
public final class ExecutionRig {
    private static final float RAD = (float) Math.PI / 180;
    private static final float ARM = .300f, FOREARM = .273f, LEG = .375f;
    private static final float REACH = ARM + FOREARM - .002f;
    private final Map<String, List<Keyframe>> tracks;
    private final Pose live;
    private float time;

    private ExecutionRig(Pose live) {
        this.live = live;
        tracks = live == null ? new LinkedHashMap<>() : null;
    }

    static AnimationClip bake(Move move) {
        ExecutionRig rig = new ExecutionRig(null);
        List<Beat> beats = move.beats();
        for (int i = 1; i < beats.size(); i++) {
            Beat a = beats.get(i - 1), b = beats.get(i);
            for (int tick = a.tick(); tick < b.tick(); tick++) {
                float f = (float) (tick - a.tick()) / (b.tick() - a.tick());
                // Follow every contact, including offhand cuts, into the follow-through.
                float start = tangent(move, a.tick(), true);
                float end = tangent(move, b.tick(), false);
                float t = f * (1 - f) * (start * (1 - f) - end * f) + f * f * (3 - 2 * f);
                rig.time = tick * .05f;
                rig.sample(a, b, t, move);
            }
        }
        rig.time = move.duration() * .05f;
        rig.sample(beats.get(0), beats.get(0), 0, move);
        AnimationClip clip = new AnimationClip();
        clip.setClipTime(rig.time);
        rig.tracks.forEach((name, keys) -> clip.addJointTransform(name, new TransformSheet(keys)));
        clip.setBaked();
        return clip;
    }

    private static float tangent(Move move, int tick, boolean leaving) {
        if (move.name().equals("skill")) return tick == move.hitTick() ? 1 : .4f;
        var sequence = ExecutionBeats.forWeapon(move.name());
        for (var beat : sequence.contacts()) {
            if (beat.tick() != tick) continue;
            if (move.name().equals("energy_red") && tick != move.hitTick())
                return leaving ? .16f : 1.24f;
            if ("slam".equals(beat.cue()) || "pierce".equals(beat.cue()))
                return leaving ? .18f : 1.35f;
            return 1.14f;
        }
        if (move.name().equals("glass") && tick == ExecutionBeats.GLASS_THRUST)
            return leaving ? .12f : 1.35f;
        return .32f;
    }

    /** First beat at which facing and approach must be settled. */
    public static int firstContact(String kind) {
        return ExecutionFootwork.first(kind);
    }

    /** The same clock drives the visual approach and the two planted-foot targets. */
    public static float approach(String kind, float tick, int hit, int end) {
        return ExecutionFootwork.approach(tick, ExecutionFootwork.first(kind), hit, end);
    }

    /**
     * Resolve both legs after contact alignment. Targets stay fixed while the upper body recoils.
     */
    public static void plant(Pose pose, String kind, float tick, float step, float progress) {
        var rig = new ExecutionRig(pose);
        var root = pose.get("Root");
        var pelvis = root.translation();
        var hip = new Quaternionf(root.rotation()).conjugate();
        float spin = kind.equals("energy") ? 360 * RAD * ExecutionFootwork.spin(tick) : 0;
        float air = Math.max(0, pelvis.y);
        var left = new Vector3f(-.125f, -.003f, 0).rotate(hip).add(pelvis.x, pelvis.y, pelvis.z);
        var right = new Vector3f(.125f, -.003f, 0).rotate(hip).add(pelvis.x, pelvis.y, pelvis.z);
        var front = foot(-1, progress, step, air, spin);
        var rear = foot(1, progress, step, air, spin);
        // If the stride would pull a planted heel off the floor, lower the hips before
        // solving either knee. Preserve the authored jump and fade this correction at takeoff.
        float drop =
                Math.max(kneeRoom(left, front), kneeRoom(right, rear))
                        * ExecutionFootwork.smooth(-pelvis.y / .046f);
        pelvis.y -= drop;
        left.y -= drop;
        right.y -= drop;
        rig.limb(-1, false, hip, left, front, null);
        rig.limb(1, false, hip, right, rear, null);
    }

    private static float kneeRoom(Vector3f socket, Vector3f foot) {
        float dx = socket.x - foot.x, dz = socket.z - foot.z;
        float vertical = (float) Math.sqrt(Math.max(0, .748f * .748f - dx * dx - dz * dz));
        return clamp(socket.y - foot.y - vertical, 0, .14f);
    }

    private static Vector3f foot(int side, float progress, float step, float air, float spin) {
        float tuck = Math.min(1, air * 6);
        float phase = ExecutionFootwork.phase(side, step, progress);
        float travel = ExecutionFootwork.travel(side, step);
        float lift = ExecutionFootwork.lift(travel, phase);
        float z = side < 0 ? -.08f - .09f * tuck : .055f + .2f * tuck;
        var foot =
                new Vector3f(.19f * side, -.75f + lift + air + (side < 0 ? .23f : .14f) * tuck, z);
        if (spin != 0) foot.rotateY(spin);
        foot.z -= travel * phase;
        return foot;
    }

    /** A swimming approach uses alternating kicks instead of bracing against an imaginary floor. */
    public static void swim(Pose pose, float t, float weight, float burst, float preload) {
        var root = pose.get("Root");
        var pos = root.translation();
        float kick = (float) Math.sin(.47f * t) * .24f;
        pos.y = pos.y * (1 - weight) + weight * (.055f * (float) Math.sin(t * .31f) + .09f * burst);
        pose.get("Thigh_R").rotation().slerp(new Quaternionf().rotationX(.73f + kick), weight);
        pose.get("Thigh_L").rotation().slerp(new Quaternionf().rotationX(.78f - kick), weight);
        pose.get("Leg_R").rotation().slerp(new Quaternionf().rotationX(.49f - kick), weight);
        pose.get("Leg_L").rotation().slerp(new Quaternionf().rotationX(.52f + kick), weight);
        root.rotation()
                .rotateZ(
                        weight
                                * (.21f * preload
                                        - .27f * burst
                                        + .08f * (float) Math.sin(t * .2f)));
    }

    private static float clamp(float x, float min, float max) {
        return Math.min(max, Math.max(min, x));
    }

    /** Fit the actual tool axis at contact, before the planted legs and heading are resolved. */
    public static void aim(
            LivingEntityPatch<?> actor,
            Pose pose,
            String kind,
            float tick,
            float height,
            float distance,
            float pitch,
            boolean shield,
            boolean leftLead) {
        float onHit = 0;
        int nearest = 0;
        var contacts = ExecutionBeats.forWeapon(kind).contacts();
        for (int index = 0; index < contacts.size(); index++) {
            var beat = contacts.get(index);
            int adjacent = tick < beat.tick() ? index - 1 : index + 1;
            float width =
                    adjacent < 0 || adjacent >= contacts.size()
                            ? 3.1f
                            : Math.min(
                                    3.1f,
                                    .5f * Math.abs(beat.tick() - contacts.get(adjacent).tick()));
            float force = ExecutionFootwork.smooth(1 - Math.abs(tick - beat.tick()) / width);
            if (force > onHit) {
                onHit = force;
                nearest = index;
            }
        }
        if (kind.equals("glass")) {
            float planted =
                    ExecutionFootwork.smooth((tick - ExecutionBeats.GLASS_THRUST + 3) / 3)
                            * ExecutionFootwork.smooth((23 - tick) / 3);
            onHit = Math.max(onHit, planted);
        }
        var root = pose.get("Root");
        var pos = root.translation();
        if (onHit > 0) {
            var rig = actor.getArmature();
            boolean bash = shield && kind.equals("spear") && nearest == 0;
            boolean left =
                    leftLead
                            ^ (bash
                                    || (kind.startsWith("dual_")
                                            ? nearest == 1
                                            : kind.equals("fist") && nearest == 0));
            var hand =
                    rig.getBoundTransformFor(
                            pose, rig.searchJointByName(left ? "Tool_L" : "Tool_R"));
            boolean haft = kind.equals("spear") && nearest == 0 && !bash;
            float reach =
                    switch (kind) {
                        case "fist" -> .13f;
                        case "spear" -> bash ? .19f : haft ? .25f : 1.42f;
                        default ->
                                ExecutionEffects.Weapon.valueOf(kind.toUpperCase(Locale.ROOT))
                                        .reach;
                    };
            float length =
                    clamp(
                            hand.m20 * hand.m30
                                    + hand.m21 * (hand.m31 - height)
                                    + hand.m22 * (hand.m32 + distance),
                            haft ? -.32f : 0,
                            reach);
            float y = hand.m31 - hand.m21 * length, z = -hand.m32 + hand.m22 * length;
            float x = hand.m30 - hand.m20 * length;
            float contactPitch = (float) Math.atan2(height - y, Math.max(.65f, z + pos.z));
            boolean saber = ExecutionBeats.quantum(kind);
            // Through a fast vertical cut the nearest point moves from tip to hilt.
            // Keep the head back and let the blade follow through the contact plane.
            if (saber) contactPitch = clamp(contactPitch, pitch - .24f, pitch + .24f);
            pitch = mix(pitch, contactPitch, onHit);
            pos.z -= onHit * clamp(distance - z, -.13f, saber ? .04f : .17f);
            pos.x -= onHit * clamp(x, -.135f, .135f);
        }
        var hip = root.rotation();
        pose.get("Torso")
                .rotation()
                .mul(hip)
                .rotateX(-clamp(pitch, -.65f, .8f))
                .mul(new Quaternionf(hip).conjugate());
    }

    private void key(String name, Quaternionf rotation, Vector3f offset) {
        if (live != null) {
            live.get(name).rotation().set(rotation).normalize().conjugate();
            return;
        }
        JointTransform transform = JointTransform.empty();
        // EF's OpenMatrix4f reads the conjugate of JOML's active quaternion. Convert once,
        // at the boundary, so the authored forward strike doesn't fold behind the player.
        transform.rotation().set(rotation).normalize().conjugate();
        if (offset != null) transform.translation().set(offset.x, offset.y, offset.z);
        tracks.computeIfAbsent(name, ignored -> new ArrayList<>())
                .add(new Keyframe(time, transform));
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static Vector3f position(Grip grip) {
        return new Vector3f(grip.right(), grip.up(), -grip.forward()).mul(.01f);
    }

    private static Quaternionf blade(Grip grip) {
        return new Quaternionf()
                .rotationYXZ(-grip.azimuth() * RAD, grip.elevation() * RAD, grip.twist() * RAD);
    }

    private void sample(Beat a, Beat b, float t, Move move) {
        int gap = move.gripGap();
        float yaw = mix(a.turn(), b.turn(), t) * RAD;
        float pitch = -mix(a.lean(), b.lean(), t) * RAD;
        float roll = mix(a.tilt(), b.tilt(), t) * RAD;
        float depth = mix(a.advance(), b.advance(), t);
        Vector3f pelvis =
                new Vector3f(mix(a.shift(), b.shift(), t), -mix(a.dip(), b.dip(), t), -depth)
                        .mul(.01f);
        Quaternionf hip = new Quaternionf().rotationY(yaw * .22f);
        Quaternionf spine = new Quaternionf().rotationYXZ(yaw * .4f, pitch * .56f, roll * .5f);
        Quaternionf ribs = new Quaternionf().rotationYXZ(yaw * .38f, pitch * .44f, roll * .5f);
        Quaternionf chest = new Quaternionf(hip).mul(spine).mul(ribs);
        // The energy slash accelerates through a complete turn. Bake it a tick at a time
        // so interpolation never shortcuts the full circle back to the starting pose.
        Quaternionf root = new Quaternionf(hip);
        if (move.name().equals("energy")) {
            root.rotateY(360 * RAD * ExecutionFootwork.spin(time * 20));
        }
        key("Root", root, pelvis);
        key("Torso", spine, null);
        key("Chest", ribs, null);
        key(
                "Head",
                new Quaternionf(chest)
                        .invert()
                        .rotateYXZ(yaw * .18f, pitch * .3f - .16f, roll * .12f),
                null);
        for (int side : new int[] {1, -1}) {
            Vector3f socket = new Vector3f(.125f * side, -.003f, 0).rotate(hip).add(pelvis);
            // The rear foot anchors the lunge. The leading foot takes the weight under the knee.
            float stride = Math.min(1, Math.max(0, depth * .05f));
            float lift = side > 0 ? 0 : .19f * stride * (1 - stride);
            // Negative dip is airborne. Pull the leading knee up, trail the other foot
            // behind, then extend both legs into the landing.
            float air = Math.max(0, pelvis.y);
            float tuck = Math.min(1, air * 6);
            lift += air + (side > 0 ? .14f : .23f) * tuck;
            float footZ = side > 0 ? .055f + .2f * tuck : -.08f - .32f * stride - .09f * tuck;
            Vector3f foot = new Vector3f(.19f * side, -.75f + lift, footZ);
            limb(side, false, hip, socket, foot, null);
        }

        Vector3f right = new Vector3f(.375f, 0, 0).rotate(chest);
        Vector3f left = new Vector3f(right).negate();
        Vector3f main = position(a.main()).lerp(position(b.main()), t);
        Quaternionf mainBlade = blade(a.main()).slerp(blade(b.main()), t);
        Vector3f support;
        Quaternionf supportBlade;
        if (a.other() == null && b.other() == null) {
            // Both palms must stay on the same shaft, even in the middle of a fast rotation.
            Vector3f span = new Vector3f(0, 0, -.01f * gap).rotate(mainBlade);
            Vector3f otherLimit = new Vector3f(left).sub(span);
            for (int i = 0; i < 6; i++) {
                constrain(main, right);
                constrain(main, otherLimit);
            }
            support = new Vector3f(main).add(span);
            supportBlade = mainBlade;
        } else {
            support = supportAt(a, gap).lerp(supportAt(b, gap), t);
            supportBlade =
                    blade(a.other() == null ? a.main() : a.other())
                            .slerp(blade(b.other() == null ? b.main() : b.other()), t);
            if (move.name().equals("glass")) {
                // Project the brace into both arms' reach together. Solving each hand
                // independently lets the left palm fall short as the right shoulder rolls.
                float amount = ExecutionFootwork.glassBrace(time * 20);
                if (amount > 0) {
                    var offset = new Vector3f(-.10f, .025f, .09f);
                    var joint = new Vector3f(main);
                    var otherLimit = new Vector3f(left).sub(offset);
                    for (int i = 0; i < 6; i++) {
                        constrain(joint, right);
                        constrain(joint, otherLimit);
                    }
                    main.lerp(joint, amount);
                    support.lerp(joint.add(offset), amount);
                }
            }
        }
        limb(1, true, chest, right, main, mainBlade);
        limb(-1, true, chest, left, support, supportBlade);
    }

    private static Vector3f supportAt(Beat b, int gap) {
        if (b.other() != null) return position(b.other());
        return position(b.main()).add(new Vector3f(0, 0, -.01f * gap).rotate(blade(b.main())));
    }

    private static void constrain(Vector3f target, Vector3f shoulder) {
        if (target.distanceSquared(shoulder) > REACH * REACH)
            target.sub(shoulder).normalize(REACH).add(shoulder);
    }

    private void limb(
            int side,
            boolean arm,
            Quaternionf parent,
            Vector3f base,
            Vector3f goal,
            Quaternionf grip) {
        String suffix = side > 0 ? "_R" : "_L";
        float first = arm ? ARM : LEG, second = arm ? FOREARM : LEG;
        Vector3f axis = new Vector3f(goal).sub(base);
        float distance = Math.max(.12f, Math.min(first + second - .0001f, axis.length()));
        axis.normalize();
        // Follow the wrist as it rises past the crown. A fixed downwards pole flips an
        // overhead two-handed swing when the elbow crosses the shoulder line.
        Vector3f pole =
                arm
                        ? new Vector3f(.6f * side, axis.z - .4f, .1f - axis.y)
                        : new Vector3f(.1f * side, 0, -1);
        if (!arm && live != null) pole.rotate(parent);
        pole.fma(-pole.dot(axis), axis).normalize();
        float along = (first * first - second * second + distance * distance) / (2 * distance);
        float bend = (float) Math.sqrt(Math.max(0, first * first - along * along));
        Vector3f upper = new Vector3f(axis).mul(along).fma(bend, pole).normalize();
        Vector3f lower = new Vector3f(axis).mul(distance - along).fma(-bend, pole).normalize();
        Vector3f hinge = new Vector3f(pole).cross(axis).normalize();
        if (!arm) hinge.negate();
        Quaternionf world =
                new Quaternionf()
                        .setFromNormalized(
                                new Matrix3f(hinge, upper, new Vector3f(hinge).cross(upper)));
        // Both upper limbs and thighs point down in bind pose. The forearm and its weapon
        // socket have additional small rest rotations, which must not accumulate in the IK.
        Quaternionf local = new Quaternionf(parent).rotateX((float) Math.PI).invert().mul(world);
        float flex = upper.angle(lower) * (arm ? 1 : -1);
        key((arm ? "Arm" : "Thigh") + suffix, local, null);
        key(
                (arm ? "Hand" : "Leg") + suffix,
                new Quaternionf().rotationX(flex + (arm ? .11f : 0)),
                null);
        key(
                (arm ? "Elbow" : "Knee") + suffix,
                new Quaternionf().rotationX(flex * (arm ? -.5f : .5f)),
                null);
        if (arm) {
            Quaternionf tool = world.rotateX(flex).rotateX(-3.123f).invert().mul(grip);
            key("Tool" + suffix, tool, null);
        }
    }
}
