package com.advera.aif.client;

import static com.advera.aif.AetherMoves.*;

import com.advera.aif.BossAccess;
import com.advera.aif.BossCatalog;
import com.advera.aif.BossFootwork;
import com.advera.aif.client.BossMotionBones.Body;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Native Aether bodies, including the Queen's built-in sword and the Sun Spirit's 2.25x scale. */
public final class AetherAttacks {
    private AetherAttacks() {}

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int WHITE = 0xfffee6,
            GOLD = 0xffc64e,
            ICE_BLUE = 0x67e3ff,
            STORM = 0xaf87ff,
            EMBER = 0xff641c;
    private static final float RAD = (float) Math.PI / 180;

    private static Quaternionf rotation(float x, float y, float z) {
        return new Quaternionf().rotationZYX(z * RAD, y * RAD, x * RAD);
    }

    private static Vec3 side(Vec3 f) {
        return new Vec3(f.z, 0, -f.x);
    }

    private static Vec3 world(Vec3 at, Vec3 f, Vector3f point, double scale) {
        return at.add(side(f).scale(point.x * scale))
                .add(0, -point.y * scale, 0)
                .subtract(f.scale(point.z * scale));
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float ease(float age, float start, float end) {
        float t = Mth.clamp((age - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Pitches, turns and banks of the right arm, blade, free arm and torso. */
    private record Strike(
            float ax,
            float ay,
            float az,
            float pitch,
            float yaw,
            float roll,
            float left,
            float sweep,
            float twist,
            float lean,
            float reach,
            float stride,
            float wing,
            float weight) {
        Quaternionf arm() {
            return rotation(ax, ay, az);
        }

        Quaternionf blade() {
            return rotation(pitch, yaw, roll);
        }

        Quaternionf wrist() {
            // On a reverse cut the hand and blade briefly differ by more than 180 degrees.
            // Blend both authored rotations before taking their difference. Interpolating
            // the relative quaternion directly flips the swing at that half-turn.
            return rotation(ax * weight, ay * weight, az * weight)
                    .conjugate()
                    .mul(rotation(pitch * weight, yaw * weight, roll * weight));
        }

        float shoulder() {
            return 4 * Mth.sin(twist * RAD) - reach;
        }

        float offset() {
            return -4 * Mth.cos(twist * RAD);
        }

        Vector3f edge(float along) {
            return arm().transform(new Vector3f(-1.5f, 9, 0))
                    .add(offset(), 1.5f, shoulder())
                    .add(blade().transform(new Vector3f(0, 0, -along)));
        }
    }

    private static Strike sword(AttackFrame f, float t) {
        switch (f.key()) {
            case CUT -> {
                boolean backhand = f.variant() == 1;
                if (backhand) {
                    // Drop the point below the left hip, load the other leg, then cut up.
                    // Hips lead the crossing at tick 6. The blade stays high as the shoulders
                    // unwind.
                    float load = ease(t, 0, 4.15f);
                    float press = ease(t, 3.2f, 7.8f);
                    float blade = ease(t, 4.25f, 7.75f);
                    float settle = ease(t, 9.4f, 15.25f);
                    float bite = 1 - ease(Math.abs(t - 6), 0, 2.45f);
                    float heel = ease(t, 2.2f, 5.8f) * (1 - ease(t, 7, 12));
                    return new Strike(
                            -27 - 82 * blade + 41 * settle,
                            -47 * load + 86 * blade - 22 * settle,
                            -25 + 41 * blade,
                            57 - 110 * blade + 54 * settle,
                            -64 + 132 * blade - 50 * settle,
                            41 - 27 * blade,
                            -69 + 59 * press - 25 * settle,
                            -11 - 42 * press,
                            -38 * load + 75 * press - 27 * settle,
                            23 * load - 25 * press + 11 * bite + 9 * settle,
                            5.2f * bite - 1.5f * load + 2 * blade,
                            -12 - 19 * heel + 6 * settle,
                            31 + 27 * load - 61 * press + 11 * settle,
                            ease(t, 0, 3) * (1 - ease(t, 10, 16)));
                }
                // Wide waist-height forehand. Brake first on the front leg, then let the
                // shoulder and blade travel past it before recentering the guard.
                float sweep = ease(t, 3.35f, 8.65f);
                float load = ease(t, 0, 3.5f);
                float hit = 1 - ease(Math.abs(t - 6), 0, 3.5f);
                float settle = ease(t, 8.6f, 13);
                float turn = (1 - 2 * sweep) * (1 - .54f * settle);
                return new Strike(
                        -56 - 31 * load - 14 * hit + 39 * settle,
                        52 * turn,
                        15 * turn,
                        lerp(lerp(-18, 14, sweep), 8, settle),
                        91 * turn,
                        -26,
                        -43 - 27 * sweep + 42 * settle,
                        -42 + 20 * turn,
                        36 * turn,
                        9 + 18 * hit,
                        4 * hit,
                        11 * load + 15 * hit - 6 * settle,
                        19 + 30 * hit - 15 * settle,
                        ease(t, 0, 3.3f) * (1 - ease(t, 9, 16)));
            }
            case THRUST -> {
                // Draw the sword back, bring the point level and drive from the back foot.
                float distance = Mth.clamp(f.variant() * .01f, 0, 3.45f);
                float reach = distance / 3.45f;
                float crouch = ease(t, 0, 6.6f - 1.8f * reach);
                float drive = ease(t, 9 - 2 * reach, 13);
                float recover = ease(t, 14, 21);
                float extend = drive * (1 - recover);
                float coil = crouch * (1 - drive);
                return new Strike(
                        -44 + 22 * coil - 51 * extend,
                        9 + 11 * coil - 23 * extend,
                        7 + 16 * coil - 13 * extend,
                        4 - 10 * coil - 6 * extend,
                        -13 + 2 * coil + 7 * extend,
                        -21 - 24 * coil + 26 * extend,
                        -30 - 60 * coil + 73 * extend,
                        -24 - 11 * coil - 28 * extend,
                        16 + 24 * coil - 49 * extend,
                        9 + (5 + 9 * reach) * coil + (14 + 13 * reach) * extend,
                        -2 * coil + 5 * extend,
                        BossFootwork.stride(t, distance),
                        12 + (20 + 19 * reach) * coil - 43 * extend + 25 * recover,
                        ease(t, 0, 4) * (1 - ease(t, 17, 24)));
            }
            case GUARD -> {
                float raised = BossFootwork.guardRaise(t);
                float lock = ease(t, 6.5f, 10);
                return new Strike(
                        -48 - 20 * lock,
                        -20 - 12 * lock,
                        4,
                        17 - 32 * lock,
                        -37 - 36 * lock,
                        0,
                        -48 - 29 * lock,
                        22,
                        -14,
                        14 - 5 * lock,
                        1,
                        17 - 8 * lock,
                        -26,
                        raised);
            }
            case RECOVERY -> {
                float s = ease(t, 0, 5);
                return new Strike(
                        -68 + 64 * s,
                        -32 + 53 * s,
                        4 + 18 * s,
                        -15 + 76 * s,
                        -73 + 95 * s,
                        -12 * s,
                        -77 + 88 * s,
                        22 - 34 * s,
                        -14 + 31 * s,
                        9 + 19 * s,
                        1 - s,
                        9 + 6 * s,
                        -26 + 35 * s,
                        1 - ease(t, 9, 16));
            }
            case RIPOSTE -> {
                float step = Mth.clamp(f.variant() / 52f, 0, 1);
                float ready = ease(t, 0, 2.8f),
                        thrust = ease(t, 2.9f, 6),
                        kick = 1 - ease(Math.abs(t - 6), 0, 4);
                return new Strike(
                        -68 + 39 * ready - 66 * thrust,
                        -32 + 42 * ready - 21 * thrust,
                        5,
                        -15 + 9 * ready + 6 * thrust,
                        -73 + 66 * ready,
                        0,
                        -77 + 111 * thrust,
                        22 - 57 * thrust,
                        -14 + 44 * ready - 69 * thrust,
                        9 + (14 + 9 * step) * kick,
                        1 - 3 * ready + 9 * thrust,
                        9
                                + (9 + 17 * step) * kick
                                - 14 * step * ease(t, 1, 2.5f) * (1 - ease(t, 2.5f, 4.5f)),
                        -26 + 74 * thrust,
                        1 - ease(t, 9, 15));
            }
            case DIVE -> {
                boolean flight = f.variant() == 1;
                float stage = flight ? ease(t, 0, 2.5f) : 0;
                return new Strike(
                        -44 - 56 * stage,
                        28 - 37 * stage,
                        20 - 25 * stage,
                        -51 + 59 * stage,
                        33 - 39 * stage,
                        -14,
                        34,
                        -57,
                        26 - 51 * stage,
                        18 + 17 * stage,
                        5 * stage,
                        36 - 16 * stage,
                        51 - 79 * stage,
                        flight ? 1 - ease(t, 7, 12) : f.envelope(2, 1.5f));
            }
            case THUNDER -> {
                boolean release = f.variant() == 1;
                float cast = release ? ease(t, 0, 2.2f) : 0;
                float up = release ? 1 : ease(14 - f.impact() + t, 0, 9);
                return new Strike(
                        14,
                        26,
                        23,
                        17,
                        22,
                        0,
                        -155 + 70 * cast,
                        -26 + 41 * cast,
                        -21 + 56 * cast,
                        -11 + 31 * cast,
                        0,
                        16,
                        36 + 17 * cast,
                        up * (release ? 1 - ease(t, 4, 10) : 1));
            }
            default -> {
                return new Strike(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
            }
        }
    }

    private static void arm(Body b, ModelPart p, String name, float x, float y, float z, float w) {
        b.turn(w * (x - p.xRot / RAD), w * (y - p.yRot / RAD), w * (z - p.zRot / RAD), name);
    }

    // The native idle and walking animations still contribute during blends. Save their actual
    // hand positions before the shared renderer restores its model for the next entity.
    private record Hands(AttackFrame frame, Vector3f hilt, Vector3f tip, Vector3f free) {}

    private static final java.util.Map<Mob, Hands> HANDS = new java.util.WeakHashMap<>();

    private static Quaternionf orientation(ModelPart p) {
        return new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot);
    }

    private static void queen(Mob mob, Body b, AttackFrame f) {
        if (!(b.model() instanceof HumanoidModel<?> h)) return;
        Strike s = sword(f, f.age());
        float w = s.weight;
        arm(b, h.rightArm, "rightArm", s.ax, s.ay, s.az, w);
        arm(b, h.leftArm, "leftArm", s.left, -s.twist * .42f, s.sweep, w);
        b.shift((s.offset() - h.rightArm.x) * w, 0, (s.shoulder() - h.rightArm.z) * w, "rightArm");
        b.shift(
                (5 * Mth.cos(s.twist * RAD) - h.leftArm.x) * w,
                0,
                (-5 * Mth.sin(s.twist * RAD) - h.leftArm.z) * w,
                "leftArm");
        // Both versions attach the blade at the shoulder. Conjugate it into arm space and
        // compensate its pivot at the wrist, so the hilt never leaves the hand.
        Quaternionf wrist = s.wrist();
        Vector3f rot = jointAngles(wrist);
        Vector3f hand = wrist.transform(new Vector3f(-1.5f, 9, 0));
        b.shift(-1.5f - hand.x, 9 - hand.y, -hand.z, "swordHandle");
        b.turn(rot.x / RAD, rot.y / RAD, rot.z / RAD, "swordHandle");
        var r = h.rightArm;
        var l = h.leftArm;
        var shoulder = orientation(r);
        var grip = shoulder.transform(new Vector3f(-1.5f, 9, 0)).add(r.x, r.y, r.z);
        var weapon = shoulder.mul(wrist);
        HANDS.put(
                mob,
                new Hands(
                        f,
                        weapon.transform(new Vector3f(0, 0, -3)).add(grip),
                        weapon.transform(new Vector3f(0, 0, -23.5f)).add(grip),
                        orientation(l).transform(new Vector3f(.5f, 10.7f, 0)).add(l.x, l.y, l.z)));
        arm(b, h.body, "body", s.lean, s.twist, -s.twist * .18f, w);
        b.face(s.lean * .46f * w, -s.twist * .27f * w, 4 * w);
        arm(b, h.rightLeg, "rightLeg", -s.stride, 5, 7, w);
        arm(b, h.leftLeg, "leftLeg", .74f * s.stride, -7, -7, w);
        b.turn(-s.stride * w, 0, 0, "rightFrontSkirt");
        b.turn(.74f * s.stride * w, 0, 0, "leftBackSkirt");
    }

    private static float plant(Strike s) {
        return .75f * (1 - Mth.cos(.74f * RAD * s.stride * s.weight));
    }

    /** Reconstruct ModelPart's Rz * Ry * Rx order from the local orthonormal axes. */
    private static Vector3f jointAngles(Quaternionf q) {
        var m = new org.joml.Matrix3f().set(q.normalize());
        return new Vector3f(
                (float) Math.atan2(m.m12(), m.m22()),
                (float) Math.atan2(-m.m02(), Math.hypot(m.m00(), m.m01())),
                (float) Math.atan2(m.m01(), m.m00()));
    }

    /** Called immediately after the native wing flap on both loaders. */
    public static void wings(Mob m, Object model, float age) {
        if (BossCatalog.id(m) != 10) return;
        var frame = BossAttackScene.frame(m, Mth.clamp(age - m.tickCount, 0, 1));
        if (frame == null) return;
        var s = sword(frame, frame.age());
        if (BossAccess.get(model, "rightWing") instanceof ModelPart right
                && BossAccess.get(model, "leftWing") instanceof ModelPart left) {
            float amount = s.weight * RAD * s.wing;
            right.yRot -= amount * .8f;
            left.yRot += amount * .8f;
            right.zRot += amount * .64f;
            left.zRot -= amount * .64f;
        }
    }

    private record Cast(
            float pitch, float yaw, float rx, float ry, float rz, float lx, float ly, float lz) {
        Vector3f hand(boolean right) {
            return rotation(pitch, yaw, 0)
                    .transform(
                            (right ? rotation(rx, ry, rz) : rotation(lx, ly, lz))
                                    .transform(new Vector3f(right ? -3 : 3, 11.4f, 0))
                                    .add(right ? -5 : 5, -3.75f, 0));
        }
    }

    private static Cast cast(AttackFrame f) {
        float t = f.age(),
                gather = f.ramp(0, 10),
                release = f.ramp(11, 14.5f),
                w = f.envelope(1, 7);
        float raise = gather * w, punch = f.pulse(14.8f, 3);
        boolean ice = f.key() == ICE;
        float a = raise * (-146 + 69 * release);
        float r = raise * (ice ? -18 : 23) + 7 * punch;
        float z = raise * (ice ? 27 : 9) + 12 * punch;
        return new Cast(
                -14 * raise + 38 * punch,
                ice ? 0 : 29 * raise - 58 * release * w,
                a,
                r,
                z,
                ice ? a : raise * (-51 + 78 * release),
                ice ? -r : 17 * raise,
                ice ? -z : -38 * raise);
    }

    static void pose(Mob mob, int id, Body b, AttackFrame f, PoseStack stack) {
        if (id == 10) {
            stack.translate(0, plant(sword(f, f.age())), 0);
            queen(mob, b, f);
            return;
        }
        if (id == 11) {
            var c = cast(f);
            b.turn(c.pitch, c.yaw, 0, "torso");
            b.turn(c.rx, c.ry, c.rz, "rightArm");
            b.turn(c.lx, c.ly, c.lz, "leftArm");
            b.face(-c.pitch * .56f, -c.yaw * .65f, 0);
            b.shift(0, -1.3f * f.pulse(10, 7) + 1.4f * f.pulse(15, 3), 0, "base");
        } else if (id == 9) {
            var d = Direction.from3DDataValue(f.variant());
            float pressure =
                    switch (f.key()) {
                        case BRACE -> -.11f * f.ramp(0, f.impact());
                        case SLIDE -> .075f * f.envelope(2, 3);
                        default -> -.16f * f.pulse(1, 3) + .063f * f.pulse(4, 2.6f);
                    };
            float size = 1 + pressure, other = 1 - pressure * .48f;
            float tilt = f.key() == CRASH ? 3.6f * f.pulse(1, 2.8f) - 1.8f * f.pulse(4, 2.3f) : 0;
            b.turn(tilt * d.getStepZ(), tilt * d.getStepY(), tilt * d.getStepX(), "slider");
            stack.translate(
                    -pressure * d.getStepX(),
                    .5 - pressure * d.getStepY(),
                    pressure * d.getStepZ());
            stack.scale(
                    d.getStepX() != 0 ? size : other,
                    d.getStepY() != 0 ? size : other,
                    d.getStepZ() != 0 ? size : other);
            stack.translate(0, -.5, 0);
        }
    }

    static void effects(Mob mob, int id, AttackFrame f, AttackFx fx) {
        Vec3 forward =
                Vec3.directionFromRotation(
                        0, Mth.rotLerp(f.age() - (int) f.age(), mob.yBodyRotO, mob.yBodyRot));
        if (id == 9) stone(mob, f, fx);
        if (id == 10) steel(mob, f, fx, forward);
        if (id == 11) crystal(f, fx, forward);
    }

    private static void steel(Mob mob, AttackFrame f, AttackFx fx, Vec3 front) {
        float age = f.age();
        var s = sword(f, age);
        Vec3 origin = fx.origin().add(0, 1.501 - plant(s), 0);
        var hands = HANDS.remove(mob);
        if (hands == null || !hands.frame.equals(f)) return;
        Vec3 tip = world(origin, front, hands.tip, 1 / 16d);
        Vec3 hilt = world(origin, front, hands.hilt, 1 / 16d);
        if (f.key() == THUNDER) {
            Vec3 palm = world(origin, front, hands.free, 1 / 16d);
            float power = s.weight;
            Vec3 up = UP.scale(.27 * power), side = side(front).scale(.27 * power);
            fx.glow(palm, .49f * power, STORM, .82f * power);
            fx.glow(palm, .21f * power, WHITE, power);
            double angle = (f.variant() == 1 ? 14 + age : 14 - f.impact() + age) * 16;
            for (int n = 0; n < 3; n++) {
                double begin = angle + 120 * n;
                fx.arc(palm, side, up, begin, begin + 87, .035f, STORM, power);
                fx.arc(
                        palm,
                        side.scale(.83),
                        up.scale(.83),
                        begin + 22,
                        begin + 53,
                        .017f,
                        WHITE,
                        power);
            }
            for (int i = 0; i < 5; i++) {
                double a = i * 1.2566 + age * .19;
                Vec3 edge = palm.add(Math.sin(a) * .55, .3 * Math.sin(2 * a), Math.cos(a) * .55);
                Vec3 mid = palm.lerp(edge, .49).add(0, .12 * Math.cos((int) age + i), 0);
                fx.line(palm, mid, .03f, WHITE, .8f * power);
                fx.line(mid, edge, .029f, STORM, .88f * power);
            }
            if (f.variant() == 1)
                fx.ring(palm, front, .18 + .15 * age, .043f, STORM, f.pulse(1, 4));
            return;
        }
        if (f.key() == THRUST) lane(f, fx, tip);
        if (s.weight < .35f) return;
        float impact = f.pulse(f.impact(), 3.2f);
        int color = f.key() == RIPOSTE || f.key() == DIVE || f.key() == THRUST ? ICE_BLUE : GOLD;
        fx.line(hilt, tip, .039f, WHITE, (.19f + .6f * impact) * s.weight);
        fx.glow(tip, .11f + .06f * impact, color, .91f * s.weight);
        if (f.key() == CUT) {
            Vec3 last = tip, lastGrip = hilt;
            for (int i = 1; i <= 14; i++) {
                float t = age - i * .16f;
                if (t < (f.variant() == 1 ? 4.15 : 3.35)) break;
                if (t > (f.variant() == 1 ? 8.4 : 8.7)) continue;
                Strike sweep = sword(f, t);
                Vec3 next = world(origin, front, sweep.edge(23.4f), 1 / 16d);
                Vec3 grip = world(origin, front, sweep.edge(3), 1 / 16d);
                float fade = (1 - i / 15f) * s.weight;
                fx.line(last, next, .087f * fade + .012f, GOLD, .85f * fade);
                fx.ribbon(
                        last,
                        next,
                        next.lerp(grip, .58),
                        last.lerp(lastGrip, .58),
                        GOLD,
                        .46f * fade);
                fx.line(last.lerp(lastGrip, .14), next.lerp(grip, .14), .035f, WHITE, .78f * fade);
                lastGrip = grip;
                last = next;
            }
        } else if (f.key() == RIPOSTE || f.key() == THRUST || f.key() == DIVE && f.variant() == 1) {
            Vec3 shaft = tip.subtract(hilt).normalize();
            fx.ring(hilt.lerp(tip, .73), shaft, .29 + .11 * impact, .023f, color, .74f * impact);
            fx.line(tip, tip.add(shaft.scale(.49 * impact)), .068f, WHITE, .9f * impact);
        } else if (f.key() == GUARD && age >= 10 && age < 16) {
            // Keep the entire live edge illuminated until the block window actually closes.
            float flash = f.pulse(10, 1.5f);
            fx.line(hilt, tip, .058f, ICE_BLUE, .79f);
            fx.glow(hilt.lerp(tip, .42), .14f + .12f * flash, WHITE, .62f + .36f * flash);
        }
    }

    private static void lane(AttackFrame f, AttackFx fx, Vec3 tip) {
        Vec3 forward = Vec3.directionFromRotation(0, f.yaw());
        Vec3 across = side(forward);
        double end = 1.95 + Mth.clamp(f.variant() * .01, 0, 3.45);
        // The lane belongs to the start position. Fade before the first physical step
        // instead of sliding a full-length telegraph forward with the approaching queen.
        float plant = f.variant() > 235 ? 5 : f.variant() > 115 ? 6 : 7;
        float warn = f.ramp(0, 2.7f) * (1 - f.ramp(plant - 1.3f, plant));
        if (warn > 0) {
            Vec3 start = fx.origin().add(0, .05, 0);
            for (int i = 0; i < 3; i++) {
                Vec3 peak = start.add(forward.scale(.84 + (end - .84) * (i + 1) / 3));
                float a = warn * (.48f + .48f * f.pulse(3 + i * 1.8f, 2.8f));
                for (int sign = -1; sign <= 1; sign += 2)
                    fx.line(
                            peak,
                            peak.subtract(forward.scale(.32)).add(across.scale(.23 * sign)),
                            .037f,
                            ICE_BLUE,
                            a);
            }
        }
        fx.glow(tip, .19f, WHITE, f.ramp(0, 3) * (1 - f.ramp(10, 13)));
        float speed = f.pulse(11.4f, 2.8f);
        if (speed <= .001f) return;
        for (int sign = -1; sign <= 1; sign += 2) {
            var point = fx.origin().add(0, .82, 0).add(across.scale(sign * .53));
            fx.line(
                    point,
                    point.subtract(forward.scale(.36 + 1.18 * speed)),
                    .047f,
                    ICE_BLUE,
                    .72f * speed);
        }
    }

    private static void crystal(AttackFrame f, AttackFx fx, Vec3 front) {
        boolean frozen = f.key() == ICE;
        Cast cast = cast(f);
        float t = f.age(), power = f.ramp(1, 10) * (1 - f.ramp(14, 17));
        Vec3 center =
                fx.origin()
                        .add(0, 2.25 * 1.501 + (.182 * f.pulse(10, 7) - .197 * f.pulse(15, 3)), 0);
        Vec3 hand = world(center, front, cast.hand(true), 2.25 / 16);
        if (frozen) hand = hand.lerp(world(center, front, cast.hand(false), 2.25 / 16), .5);
        hand = hand.add(0, .16, 0).add(front.scale(.24));
        // Native IceCrystal starts at the base, FireCrystal one block higher. Fold the
        // gathering shape back into that launch point, then leave only the real projectile.
        Vec3 source = fx.origin().add(0, frozen ? .57 : 1.43, 0);
        hand = hand.lerp(source, f.ramp(11, 14));
        int tint = frozen ? ICE_BLUE : EMBER;
        fx.glow(hand, .62f * power, tint, power);
        float crest = f.pulse(10.6f, 3.4f);
        if (crest > .02) {
            Vec3 rim = side(front);
            for (int i = 0; i < (frozen ? 6 : 9); i++) {
                double angle = t * (frozen ? .068 : .19) + i * 2 * Math.PI / (frozen ? 6 : 9);
                Vec3 ray = rim.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
                Vec3 end = hand.add(ray.scale(.69 + .32 * crest));
                fx.line(hand.add(ray.scale(.51)), end, .041f, tint, crest);
                fx.glow(end, .083f, tint, .74f * crest);
            }
        }
        fx.glow(hand, .19f * power, WHITE, power);
        Vec3 across = side(front);
        if (frozen) {
            double radius = .19 + .41 * power;
            Vec3 last = null;
            for (int i = 0; i <= 6; i++) {
                double a = i * Math.PI / 3 + t * .068;
                Vec3 radial = across.scale(Math.cos(a)).add(UP.scale(Math.sin(a)));
                Vec3 p = hand.add(radial.scale(radius));
                if (last != null) {
                    fx.line(p, last, .036f, ICE_BLUE, .91f * power);
                    fx.line(hand, p, .029f, WHITE, .7f * power);
                    fx.line(p, hand.add(front.scale(.48 * power)), .027f, ICE_BLUE, .81f * power);
                }
                last = p;
            }
        } else {
            for (int k = 0; k < 3; k++) {
                double a = t * 19 + 120 * k;
                fx.arc(
                        hand,
                        across.scale(.57 * power),
                        UP.scale(.53 * power),
                        a,
                        a + 89,
                        .063f,
                        GOLD,
                        .97f * power);
                fx.arc(
                        hand,
                        front.scale(.41 * power),
                        UP.scale(.68 * power),
                        a + 37,
                        a + 115,
                        .048f,
                        EMBER,
                        .9f * power);
            }
        }
        float blast = f.ramp(13, 14.5f) * (1 - f.ramp(15, 19));
        if (blast > 0) fx.ring(hand, front, .36 + .21 * (t - 13), .055f, tint, .9f * blast);
    }

    private static void stone(Mob m, AttackFrame f, AttackFx fx) {
        Direction d = Direction.from3DDataValue(f.variant());
        Vec3 axis = new Vec3(d.getStepX(), d.getStepY(), d.getStepZ());
        Vec3 x = d.getStepY() == 0 ? side(axis) : new Vec3(1, 0, 0), y = axis.cross(x);
        Vec3 center = fx.origin().add(0, 1, 0);
        int color = m.getHealth() <= m.getMaxHealth() * .25 ? 0xff5531 : 0x63d6ff;
        float power = f.key() == BRACE ? f.ramp(0, f.impact()) : f.envelope(.5f, 3);
        for (int i = 0; i < 4; i++) {
            Vec3 edge = x.scale((i & 1) == 1 ? .88 : -.88).add(y.scale((i & 2) == 2 ? .88 : -.88));
            Vec3 p = center.add(edge).add(axis.scale(1.025));
            if (f.key() == BRACE) {
                fx.line(p, p.subtract(x.scale((i & 1) == 1 ? .45 : -.45)), .048f, color, power);
                fx.line(p, p.subtract(y.scale((i & 2) == 2 ? .45 : -.45)), .048f, color, power);
            } else if (f.key() == SLIDE) {
                Vec3 point = p.subtract(axis.scale(1.96)).add(edge.scale(.14));
                fx.line(
                        point,
                        point.subtract(
                                axis.scale(.4 + Math.min(1, m.getDeltaMovement().length()) * .86)),
                        .051f,
                        color,
                        .76f * power);
            } else {
                Vec3 ray = p.add(edge.scale(.15 + .13 * f.age()));
                fx.line(ray, ray.add(edge.scale(.32 * power)), .055f, WHITE, .8f * power);
            }
        }
        if (f.key() == CRASH)
            fx.ring(center.add(axis.scale(.94)), axis, .9 + f.age() * .22, .075f, color, power);
    }
}
