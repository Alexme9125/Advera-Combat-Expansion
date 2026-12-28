package com.advera.aif.client;

import static com.advera.aif.HuntMoves.*;

import com.advera.aif.BossAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Secondary body motion for the wild encounters and accents on existing Cataclysm contacts. */
final class HuntAttacks {
    private HuntAttacks() {}

    private static final Vec3 UP = new Vec3(0, 1, 0);

    private record Stomp(AttackFrame frame, double forward, double lateral) {}

    private static final Map<Mob, Stomp> STOMPS = new WeakHashMap<>();

    private static float field(Object bone, String name, float fallback) {
        return BossAccess.get(bone, name) instanceof Number value ? value.floatValue() : fallback;
    }

    private static void liftToParent(Vector3f point, Object bone, float x, float y, float z) {
        new Quaternionf()
                .rotationZYX(
                        field(bone, "rotateAngleZ", 0),
                        field(bone, "rotateAngleY", 0),
                        field(bone, "rotateAngleX", 0))
                .transform(point);
        point.add(
                field(bone, "rotationPointX", x),
                field(bone, "rotationPointY", y),
                field(bone, "rotationPointZ", z));
    }

    // Read the posed leg chain. The sole is 16 model pixels below the knee in both rigs.
    // Settle the body onto that foot before emitting the expanding accent.
    private static void stomp(Mob mob, BossMotionBones.Body b, AttackFrame f, PoseStack stack) {
        float h = f.impact();
        float drive = f.ramp(h - 4.2f, h);
        float raised = f.ramp(0, h - 6) * (1 - drive);
        float plant = drive * (1 - f.ramp(h + 3, h + 11));
        float press = drive * (1 - f.ramp(h + 1.2f, h + 5));
        float rebound = f.pulse(h + 5, 3.7f);
        b.turn(
                -12 * raised + 18 * press - 7 * rebound,
                17 * raised - 17 * plant,
                11 * raised - 10 * press,
                "UpperBody");
        b.turn(-9 * raised + 29 * plant, -4 * raised, 3 * raised, "rightleg");
        b.turn(12 * raised - 20 * plant + 4 * press, 0, 0, "rightleg2");
        b.turn(-21 * raised - 19 * press + 3 * rebound, 3 * raised, -4 * raised, "leftleg");
        b.turn(9 * raised + 20 * press - 5 * rebound, 0, 0, "leftleg2");
        b.turn(-36 * raised + 24 * press, 13 * raised, -19 * raised, "leftarm");
        b.turn(29 * raised - 27 * press, -11 * press, 18 * raised, "rightarm");
        b.turn(-19 * raised + 13 * press, 0, 0, "leftarm2");
        b.face(12 * raised - 11 * press, -11 * raised + 12 * plant, -5 * rebound);
        if (plant <= 0) return;
        var thigh = BossAccess.get(b.model(), "rightleg");
        var leg = BossAccess.get(b.model(), "rightleg2");
        var pelvis = BossAccess.get(b.model(), "body");
        if (thigh == null || leg == null || pelvis == null) return;
        var sole = new Vector3f(0, 16, 0);
        liftToParent(sole, leg, 0, 10, .2f);
        liftToParent(sole, thigh, -4, 1.2f, 1);
        liftToParent(sole, pelvis, 0, -3.5f, 0);
        float drop = Mth.clamp((24f - sole.y) / 16, -.09f, .18f);
        stack.translate(0, drop * plant, 0);
        STOMPS.put(mob, new Stomp(f, -sole.z * 2.25 / 16, -sole.x * 2.25 / 16));
    }

    static void pose(Mob mob, int id, BossMotionBones.Body b, AttackFrame f, PoseStack stack) {
        if (id < 34) return;
        float q = f.envelope(3, 4), t = f.age(), hit = f.impact();
        float strike = f.pulse(hit + .7f, 3.5f) * q;
        float load = f.ramp(0, Math.max(1, hit - 5)) * (1 - f.ramp(hit - 3, hit)) * q;
        float recoil = f.pulse(hit + 4, 4) * q;
        switch (f.key()) {
            case STOMP -> stomp(mob, b, f, stack);
            case KICK -> {
                b.turn(
                        -7 * load - 14 * strike - 4 * recoil,
                        14 * load - 18 * strike,
                        9 * load - 6 * strike,
                        "UpperBody");
                b.turn(-16 * load - 14 * strike, -6 * load, 6 * load, "rightleg");
                b.turn(18 * load - 14 * strike, 0, 0, "rightleg2");
                b.turn(-33 * load + 28 * strike, 12 * load, -16 * load, "leftarm");
                b.turn(27 * load - 20 * strike, -9 * strike, 16 * load, "rightarm");
                b.turn(-19 * load + 13 * strike, 0, 0, "leftarm2");
                b.face(11 * load - 9 * strike, -11 * load + 14 * strike, -4 * recoil);
            }
            case HOWL, EAT -> {
                b.turn(-11 * load + 8 * strike, -4 * recoil, 0, "UpperBody");
                b.turn(18 * load - 15 * strike, 0, 0, "jaw", "bottomjaw");
                b.face(-16 * load + 7 * strike, (float) Math.sin(t * .41) * q * 4, 5 * strike);
                if (f.key() == HOWL)
                    b.arms(22 * strike - 18 * load, 19 * strike - 26 * load, 24 * strike);
            }
            case GAZE, SNATCH -> {
                boolean gaze = f.key() == GAZE;
                float flare = gaze ? f.ramp(1, 10) * q : strike;
                float sweep = gaze ? 0 : load - strike;
                b.turn(-10 * load + 8 * flare, 26 * sweep, 4 * recoil, "Body", "UpperBody");
                b.face(-14 * load + 9 * flare, -18 * sweep, 4 * recoil);
                b.turn(
                        -37 * load + 20 * flare - 28 * sweep,
                        -8 * flare,
                        -25 * flare,
                        "rightarm",
                        "armR");
                b.turn(-35 * load + 15 * flare, 20 * flare, 25 * flare, "leftarm", "armL");
                for (int j = 1; j <= 7; j++) {
                    float coil = flare * (float) Math.sin(t * .52 - j * .93);
                    b.turn(-20 * flare + 9 * coil, 20 * flare, 9 * coil, "SnakeBaseR" + j);
                    b.turn(-19 * flare - 10 * coil, -20 * flare, -9 * coil, "SnakeBaseL" + j);
                }
                b.turn(3 * flare, -17 * load + 13 * strike, 0, "Tail_2");
            }
            case BITE, BREATH, LEAP, ROAR -> {
                float dart = f.key() == BITE ? strike : f.key() == LEAP ? f.pulse(10, 10) : 0;
                float arch = f.key() == ROAR ? q * 1.3f : load;
                for (int i = 1; i <= 4; i++) {
                    float coil = q * (float) Math.sin(t * .39 - i * .85);
                    b.turn(-7 * arch + 5 * dart, 9 * coil, 4 * coil, "Neck" + i);
                    b.turn(4 * arch, -9 * coil - 6 * dart, 3 * coil, "Tail" + i);
                }
                b.face(12 * arch - 11 * dart, 0, 6 * recoil);
                b.turn(17 * load - 9 * dart + 8 * arch, 0, 0, "Jaw");
            }
            case HYDRA -> {
                float reach = (f.variant() & 511) != 0 ? strike : q * .25f;
                b.turn(-5 * load + 9 * reach, 0, 4 * recoil, "BodyUpper");
                b.turn(4 * load, -8 * reach, 0, "Tail1");
            }
            case STING, MANDIBLES -> {
                boolean venom = f.key() == STING;
                float coil = load - strike;
                b.turn(-16 * coil, 0, 4 * recoil, "Body1");
                b.turn(12 * coil, -7 * strike, -4 * recoil, "Body3");
                b.turn(venom ? 9 * strike : -20 * coil, 0, 0, "Neck1");
                b.turn(venom ? -17 * coil : 6 * coil, 0, 5 * strike, "Tail1");
                b.turn(venom ? -15 * coil : 3 * coil, 0, 0, "Tail2");
                b.turn(8 * coil, venom ? 0 : 12 * load, 0, "HeadBase");
                b.turn(-19 * load + 12 * strike, -14 * load, 0, "legTopR3");
                b.turn(-19 * load + 12 * strike, 14 * load, 0, "legTopR3_1");
            }
        }
    }

    static void head(Object model, BossMotionBones.Body b, AttackFrame f) {
        int i = BossAccess.num(model, "headIndex", -1);
        if (i < 0 || i > 8 || f.key() != HYDRA) return;
        int bit = 1 << i;
        boolean striking = (f.variant() & bit) != 0;
        if (!striking && (f.variant() & (bit << 9)) == 0) return;
        float load = striking ? f.pulse(1.8f, 2) : f.envelope(4, 4);
        float bite = striking ? f.pulse(4, 2.1f) : 0;
        b.turn(-11 * load + 9 * bite, 0, 0, "Neck2");
        b.turn(15 * load - 16 * bite, 0, 0, "Neck3");
        b.turn(12 * load - 10 * bite, 0, 0, "LowerJaw1", "jaw");
    }

    private static void impact(
            AttackFx fx, Vec3 base, Vec3 dir, double distance, int rgb, float age) {
        if (age < 0 || age > 6) return;
        double t = age / 6;
        float fade = (float) (1 - t * t);
        double width = distance * (1 - (1 - t) * (1 - t));
        fx.ring(base, UP, .15 + width, .062f * fade, rgb, .66f * fade);
        for (int i = 0; i < 9; i++) {
            var axis = dir.yRot((float) i * 2.4f);
            Vec3 a = base.add(axis.scale(.15 + width * (.55 + .13 * (i % 3))));
            fx.line(
                    a,
                    a.add(axis.scale(.19 * distance))
                            .add(0, 4 * t * (1 - t) * (.34 + .13 * (i % 4)), 0),
                    .044f * fade,
                    rgb,
                    fade);
        }
    }

    private static int tone(int id) {
        return switch (id) {
            case 20, 23 -> 0xc193ff;
            case 21, 22, 26 -> 0xff682c;
            case 24, 25, 30, 36 -> 0x56e9ef;
            case 29 -> 0x8edfff;
            case 35, 37, 38 -> 0x83ff78;
            default -> 0xffc872;
        };
    }

    static void effects(Mob m, int id, AttackFrame f, AttackFx fx) {
        Vec3 o = fx.origin(),
                front =
                        Vec3.directionFromRotation(
                                0, Mth.rotLerp(f.age() % 1, m.yBodyRotO, m.yBodyRot)),
                right = front.cross(UP);
        double h = m.getBbHeight(), w = m.getBbWidth();
        Vec3 head = o.add(0, m.getEyeHeight(), 0).add(front.scale(.44 * w));
        float t = f.age(), a = t - f.impact(), q = f.envelope(2, 4), snap = f.pulse(f.impact(), 4);
        int c = tone(id);
        switch (f.key()) {
            case STOMP -> {
                var site = STOMPS.remove(m);
                if (site == null || !site.frame.equals(f) || a < 0) return;
                Vec3 foot =
                        o.add(0, .065, 0)
                                .add(front.scale(site.forward))
                                .add(right.scale(site.lateral));
                float strength = 1 - f.ramp(f.impact() + .4f, f.impact() + 2.5f);
                fx.glow(foot, .15f, c, .64f * strength);
                impact(fx, foot, front, Math.min(w * 1.16, 3.2), c, a - .7f);
            }
            case QUAKE -> {
                if (id == 23) {
                    // The three native wave origins alternate across the claws. Variant
                    // one is the separate single smash. Keep the last counter window clear.
                    int beat = f.variant();
                    double forward =
                            switch (beat) {
                                case 2 -> 2.2;
                                case 3 -> 1.8;
                                case 4 -> 1.7;
                                default -> 2.4;
                            };
                    double lateral =
                            switch (beat) {
                                case 2 -> -.2;
                                case 3 -> -1.5;
                                case 4 -> 1.3;
                                default -> -.4;
                            };
                    Vec3 claw =
                            o.add(0, .075, 0).add(front.scale(forward)).add(right.scale(-lateral));
                    double radius =
                            switch (beat) {
                                case 2 -> 1.65;
                                case 3 -> 2.02;
                                case 4 -> 2.46;
                                default -> 2.1;
                            };
                    impact(fx, claw, front, radius, c, a);
                    if (beat == 4 && a >= 0 && a < 4) {
                        fx.ring(claw, UP, .22 + a * .25, .052f, 0xffedff, .82f * (1 - a / 4));
                    }
                } else {
                    Vec3 foot =
                            o.add(0, .09, 0)
                                    .add(front.scale(w * .74))
                                    .add(right.scale(w * .13 * f.variant()));
                    impact(fx, foot, front, Math.min(w * 1.26, 3.4), c, a);
                }
            }
            case CLEAVE, KICK, SNATCH -> {
                if (snap <= .01) return;
                int side = f.key() == CLEAVE ? f.variant() : 1;
                double angle = -64 + f.ramp(f.impact() - 3, f.impact() + 3) * 136;
                double r = Math.min(3, Math.max(1.2, w * .83));
                Vec3 swing = f.key() == KICK ? UP : right.scale(side).add(0, .32, 0).normalize();
                Vec3 pivot = o.add(0, h * (id == 34 ? .19 : .57), 0);
                fx.arc(
                        pivot,
                        front.scale(r),
                        swing.scale(r),
                        angle - 59,
                        angle,
                        .07f,
                        c,
                        .65f * snap);
                fx.arc(
                        pivot,
                        front.scale(r + .06),
                        swing.scale(r + .06),
                        angle - 31,
                        angle,
                        .022f,
                        0xfff9df,
                        snap);
            }
            case CAST, HOWL, EAT, ROAR -> {
                float load = q * (1 - f.ramp(f.impact(), f.impact() + 4));
                fx.glow(head, .31f, c, load * .75f);
                if (a >= 0 && a < 6)
                    fx.ring(
                            head.add(front.scale(a * .28)),
                            front,
                            .21 + a * .19,
                            .041f,
                            c,
                            1 - a / 6);
            }
            case GAZE -> {
                float focus = q * (1 - f.ramp(11, 16) * .62f);
                head = head.add(front.scale(-.08));
                for (int sign : new int[] {-1, 1}) {
                    Vec3 eye = head.add(right.scale(.092 * sign));
                    fx.glow(eye, .145f, c, focus);
                    fx.line(eye, eye.add(right.scale(sign * (.09 + .24 * snap))), .019f, c, focus);
                    fx.arc(
                            head,
                            UP.scale(.44),
                            right.scale(.43),
                            sign * 20,
                            sign * 159,
                            .021f,
                            c,
                            .49f * focus);
                }
                fx.ring(head, front, .29 + .25 * (1 - f.ramp(1, 11)), .015f, c, .71f * focus);
            }
            case HYDRA -> {
                if (!(BossAccess.get(m, "headBoxes") instanceof Entity[] parts)) return;
                for (int i = 0; i < Math.min(parts.length, 9); i++) {
                    boolean strike = (f.variant() & (1 << i)) != 0;
                    if (!strike && (f.variant() & (512 << i)) == 0
                            || parts[i] == null
                            || parts[i].isRemoved()) continue;
                    Vec3 jaw =
                            parts[i].getPosition(t - (int) t).add(0, 1.33, 0).add(front.scale(.77));
                    fx.glow(jaw, .23f, c, strike ? snap : .46f + .23f * (float) Math.sin(t * .88));
                    if (strike) fx.line(jaw, jaw.add(front.scale(.58)), .046f, 0xf6fab3, snap);
                }
            }
            case BITE, BREATH, LEAP -> {
                if (BossAccess.get(m, "segments") instanceof Entity[] parts
                        && parts.length > 3
                        && parts[3] != null)
                    head =
                            parts[3].getPosition(t - (int) t)
                                    .add(0, parts[3].getBbHeight() * .55, 0);
                if (f.key() == LEAP)
                    fx.ring(o.add(0, .02, 0), UP, w * (.45 + t * .12), .067f, c, f.pulse(4, 4));
                else {
                    float power = f.key() == BITE ? snap : .68f * q;
                    fx.glow(head, .34f, c, power);
                    fx.ring(head, front, .15 + (t % 6) * .05, .03f, c, power);
                }
            }
            case MANDIBLES, STING -> {
                for (int sign : new int[] {-1, 1}) {
                    Vec3 start =
                            o.add(0, h * .49, 0)
                                    .add(front.scale(w * .38))
                                    .add(right.scale(.43 * sign));
                    Vec3 hit = start.add(front.scale(w * .51)).add(right.scale(-.38 * sign));
                    fx.line(start, hit, .045f, c, snap);
                    fx.glow(hit, .29f, c, snap);
                }
            }
        }
    }
}
