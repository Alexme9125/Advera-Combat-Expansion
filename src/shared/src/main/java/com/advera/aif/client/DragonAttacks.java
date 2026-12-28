package com.advera.aif.client;

import static com.advera.aif.DragonMoves.*;

import com.advera.aif.BossAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Secondary motion for the wild dragon's existing Tabula rig. Ground and air gestures share the
 * native attack clock. The model layer restores all local rotations after the render.
 */
public final class DragonAttacks {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int[] BEATS = {15, 25, 35};
    private static final String[] TAILS = {"Tail1", "Tail2", "Tail3", "Tail4"};
    private static final String[] NECK = {"Neck1", "Neck2", "Neck3"};

    private DragonAttacks() {}

    private static AttackFrame nativeTime(AttackFrame f) {
        int offset = Mth.clamp(f.variant() & 4095, 0, 1200 - f.duration());
        if (offset == 0) return f;
        int length = f.duration() + offset;
        int retained = f.variant() >>> 12;
        int peak = retained > 0 && retained <= length ? retained : f.impact() + offset;
        return new AttackFrame(f.key(), length, peak, 0, f.age() + offset, f.yaw(), f.pitch());
    }

    static void pose(Mob m, int id, BossMotionBones.Body b, AttackFrame frame, PoseStack stack) {
        if (!wild(m, id)) return;
        var f = nativeTime(frame);
        float weight = f.envelope(f.key() == LAND ? 1 : 3, f.key() == LAND ? 4 : 5);
        if (weight <= 0) return;
        float t = f.age();
        boolean ice = id == 32, bolt = id == 33;
        float kick = bolt ? f.pulse(f.impact() - 6, 1.5f) - f.pulse(f.impact() - 3, 1.4f) : 0;
        Joints joints = new Joints(b, weight);
        switch (f.key()) {
            case BITE -> {
                // Fire compresses the shoulders then drops its full weight onto the bite.
                // Ice hooks in from the side. Lightning snaps twice before committing.
                float pull = f.ramp(0, 10) * (1 - f.ramp(12, 16));
                float lunge = f.ramp(12, 16) * (1 - f.ramp(20, 28));
                float recoil = f.pulse(26, 5);
                float skew =
                        ice ? 21 * pull - 15 * lunge : bolt ? -11 * pull + 14 * kick : 5 * pull;
                joints.chest(
                        7 * pull - 5 * lunge,
                        skew * .36f,
                        ice ? -8 * pull : bolt ? 5 * kick : 3 * lunge);
                joints.neck(
                        -18 * pull + (ice ? 6 : 17) * lunge - 6 * recoil,
                        skew,
                        ice ? 12 * pull - 16 * lunge : 8 * kick);
                joints.jaw(17 * pull - 7 * lunge + 3 * recoil);
                joints.wings(8 * pull - 13 * lunge, 8 * pull, 10 * lunge, 6 * kick);
                joints.claws(14 * pull - 18 * lunge, -9 * lunge);
                joints.tail(t, 13 * pull - 8 * lunge, 5, 0);
            }
            case TAIL -> {
                float hold = f.ramp(0, 14) * (1 - f.ramp(16, 22));
                float sweep = f.ramp(17, 22) * (1 - f.ramp(25, 34));
                float unwind = f.pulse(32, 6);
                float wind = hold - sweep + .36f * unwind;
                joints.chest(4 * hold, 11 * wind, (ice ? 11 : 6) * wind);
                joints.neck(-6 * hold, -14 * wind, bolt ? 11 * kick : -6 * wind);
                joints.jaw(4 * hold + 8 * sweep);
                joints.wings(13 * sweep, 7 * hold, 10 * hold, 15 * wind);
                joints.claws(9 * hold - 13 * sweep, 13 * wind);
                for (int n = 0; n < 4; n++) {
                    // Momentum travels from the hip to the tip. Each joint settles later.
                    float shift = n * (bolt ? .87f : 1.29f);
                    float coil =
                            f.ramp(1 + shift, 12 + shift) * (1 - f.ramp(15 + shift, 20 + shift));
                    float whip = f.pulse(21 + shift, bolt ? 3.5f : 5.3f);
                    float echo = f.pulse(28 + shift, 4.2f);
                    float height =
                            ice
                                    ? 7 * coil - 11 * whip
                                    : bolt ? 9 * kick - 7 * whip : -8 * coil + 9 * whip;
                    joints.part(
                            TAILS[n],
                            height,
                            (11 + 2 * n) * coil - (16 + n) * whip + 7 * echo,
                            6 * wind);
                }
            }
            case WINGS -> {
                float lift = 0, press = 0, bounce = 0;
                for (int beat : BEATS) {
                    float mass = beat == 35 ? 1 : .78f;
                    lift += f.pulse(beat - 4, 4.3f) * mass;
                    press += f.pulse(beat, bolt ? 2 : 3) * mass;
                    bounce += f.pulse(beat + 2.8f, 2.3f) * mass;
                }
                float lead = bolt ? 8 * Mth.sin(.63f * (t - 14)) : ice ? 5 * (lift - press) : 0;
                joints.chest(-6 * lift + (bolt ? 6 : 10) * press, lead * .3f, lead * .42f);
                joints.wings(
                        (ice ? -14 : -19) * lift + 19 * press - 6 * bounce,
                        (bolt ? 23 : 16) * lift - 15 * press,
                        (ice ? 26 : 19) * lift - 22 * press + 7 * bounce,
                        lead);
                joints.claws(13 * lift - 19 * press, 7 * lead / 8);
                joints.neck(10 * lift - 9 * press, lead * .55f, 4 * press);
                joints.jaw(7 * lift + 5 * press);
                joints.tail(t, 6 * (lift - press), 8, 3);
            }
            case CHARGE, BREATH -> {
                boolean shot = f.key() == CHARGE;
                float beat = f.impact();
                float draw = f.ramp(0, beat - 4) * (1 - f.ramp(beat - 2, beat + .5f));
                float cast = f.pulse(beat + 1, 3.2f);
                float jet = shot ? 0 : f.ramp(beat - 1, beat + 3);
                float pulse = jet * Mth.sin((t - beat) * (bolt ? 1.7f : ice ? .62f : .46f));
                float sweep = jet * Mth.sin((t - beat) * (bolt ? .39f : ice ? .095f : .14f));
                float bank = ice ? 6 * draw - 4 * jet : bolt ? 9 * kick + 2 * pulse : 2 * draw;
                joints.chest((ice ? 3 : -5) * draw + 6 * cast + 1.8f * pulse, 3 * sweep, bank);
                // Fold the neck back in an S before the pulse. The opposite bend at the head
                // preserves the bearing of the dragon's own projectile emitter on release.
                joints.part(NECK[0], -9 * draw + 6 * cast, 3 * sweep, bank * .48f);
                joints.part(NECK[1], -4 * draw - 3 * cast + 2 * pulse, 2 * sweep, 0);
                joints.part(NECK[2], 11 * draw - 5 * cast - 1.5f * pulse, -2 * sweep, -bank * .31f);
                joints.part("Head", 3 * draw - 4 * cast, -4 * sweep + 6 * kick, -bank * .6f);
                joints.jaw((ice ? 7 : 13) * draw + 15 * cast + 5 * jet + 2 * pulse);
                joints.wings(
                        (ice ? 9 : -8) * draw + 11 * cast,
                        13 * draw + 4 * pulse,
                        14 * draw - 9 * cast,
                        bolt ? 9 * kick + 3 * pulse : 3 * sweep);
                joints.claws(13 * draw - 14 * cast, 5 * sweep);
                joints.tail(t, 8 * draw - 9 * cast, 7 * jet, ice ? 3 : 0);
            }
            case DIVE -> {
                float load = f.pulse(4, 4);
                float fold = f.ramp(2, 9);
                float dive = Mth.clamp((float) -m.getDeltaMovement().y * 2, 0, 1);
                float roll = Mth.clamp(Mth.wrapDegrees(m.yBodyRot - f.yaw()), -18, 18);
                float flare = bolt ? Mth.sin(t * 1.38f) * 4 : 0;
                joints.chest(-8 * load + 4 * dive, 0, roll * .33f);
                joints.wings(
                        -14 * load + (ice ? 6 : 14) * fold,
                        24 * load - 19 * fold,
                        17 * load - (ice ? 11 : 23) * fold,
                        roll * .54f + flare);
                joints.claws(14 * load - (bolt ? 34 : 26) * fold, roll * .47f);
                joints.neck(-11 * load + 5 * dive, -roll * .28f, flare);
                joints.jaw(8 * fold + 6 * load);
                joints.tail(t, -roll * .41f, ice ? 10 : 5, -8 * dive);
            }
            case LAND -> {
                float compress = f.pulse(1.7f, 3);
                float arrest = f.pulse(4, 3);
                joints.chest(12 * compress - 6 * arrest, 0, -3 * compress);
                joints.wings(-17 * arrest, 25 * arrest, 22 * arrest, 4 * compress);
                joints.claws(-23 * compress, 0);
                joints.neck(9 * compress - 12 * arrest, 0, 0);
                joints.tail(t, 8 * arrest, 3, 9 * compress);
            }
            case SHAKE -> {
                // Never pull a passenger away from its native attachment point.
                float toss = f.ramp(23, 29) * (1 - f.ramp(50, 55)) * Mth.sin((t - 25) * .25f);
                float bite = f.pulse(56, 3);
                joints.chest(4 * bite, 0, 5 * toss);
                joints.neck(4 * bite, 2 * toss, -8 * toss);
                joints.jaw(3 * f.pulse(19, 5) - 4 * bite);
                joints.wings(8 * bite, 11 * toss, 6 * bite, -11 * toss);
                joints.claws(-10 * bite, 9 * toss);
                joints.tail(t, -14 * toss, 6, 0);
            }
            case ROAR, EPIC_ROAR -> {
                float rise =
                        f.ramp(1, f.impact()) * (1 - f.ramp(f.duration() - 13, f.duration() - 3));
                float pulse = Mth.sin(t * (bolt ? 1.3f : .82f)) * rise;
                boolean large = f.key() == EPIC_ROAR;
                joints.chest(-5 * rise, 2 * pulse, 0);
                joints.neck(-7 * rise + 3 * pulse, ice ? 7 * rise : 3 * pulse, 4 * pulse);
                joints.jaw(7 * rise + 3 * pulse);
                joints.wings(-6 * rise, 13 * rise, (large ? 19 : 8) * rise, 3 * pulse);
                joints.claws(-9 * rise, 0);
                joints.tail(t, 5 * rise, 7, 1);
            }
            default -> {}
        }
    }

    private record Joints(BossMotionBones.Body body, float weight) {
        void part(String name, float pitch, float yaw, float roll) {
            body.turn(weight * pitch, weight * yaw, weight * roll, name);
        }

        void chest(float pitch, float yaw, float roll) {
            part("BodyUpper", pitch, yaw, roll);
            part("BodyLower", -pitch * .48f, -yaw * .63f, -roll * .6f);
        }

        void neck(float pitch, float yaw, float roll) {
            part(NECK[0], pitch * .35f, yaw * .27f, roll * .14f);
            part(NECK[1], pitch * .29f, yaw * .32f, roll * .18f);
            part(NECK[2], pitch * .23f, yaw * .28f, roll * .25f);
            part("Head", pitch * .13f, yaw * .13f, roll * .43f);
        }

        void jaw(float gape) {
            part("Jaw", gape, 0, 0);
        }

        void wings(float pitch, float flare, float bank, float asymmetry) {
            part("armR1", pitch + asymmetry, flare, bank + asymmetry * .46f);
            part("armL1", pitch - asymmetry, -flare, -bank + asymmetry * .46f);
            part("armR2", -.66f * pitch, -.69f * flare, .47f * bank);
            part("armL2", -.66f * pitch, .69f * flare, -.47f * bank);
        }

        void claws(float curl, float lead) {
            part("ClawR", curl + lead, 4 * lead / 9, -curl * .24f);
            part("ClawL", curl - lead, 4 * lead / 9, curl * .24f);
            part("ThighR", -.34f * curl + lead * .7f, 0, -3);
            part("ThighL", -.34f * curl - lead * .7f, 0, 3);
            part("LegR", .48f * curl, 0, 0);
            part("LegL", .48f * curl, 0, 0);
        }

        void tail(float t, float root, float ripple, float lift) {
            for (int i = 0; i < 4; i++) {
                float shift = t * .31f - i * .81f;
                part(
                        TAILS[i],
                        lift * .6f + .4f * ripple * Mth.cos(shift),
                        root * .57f + (.35f + i * .23f) * ripple * Mth.sin(shift),
                        root * .18f);
            }
        }
    }

    static void effects(Mob m, int id, AttackFrame frame, AttackFx fx) {
        if (!wild(m, id)) return;
        var f = nativeTime(frame);
        float weight = f.envelope(f.key() == LAND ? 1 : 2, 4);
        if (weight <= 0) return;
        var a = new Flare(m, id, f, fx, weight);
        switch (f.key()) {
            case BITE, SHAKE -> a.bite();
            case TAIL -> a.tail();
            case WINGS -> a.wingBlast();
            case CHARGE, BREATH -> a.breath();
            case DIVE -> a.dive();
            case LAND -> a.landing();
            case ROAR, EPIC_ROAR -> a.roar();
            default -> {}
        }
    }

    /** Handmade, deterministic geometry. No projectile, sound or world particle is spawned. */
    private static final class Flare {
        final Mob dragon;
        final AttackFx fx;
        final AttackFrame frame;
        final Vec3 body, forward, side, mouth, aim, across, above;
        final int edge, core;
        final float t, size, weight;
        final boolean ice, bolt;

        Flare(Mob mob, int id, AttackFrame f, AttackFx fx, float weight) {
            this.fx = fx;
            dragon = mob;
            frame = f;
            this.weight = weight;
            t = f.age();
            size = Mth.clamp(mob.getBbWidth() * .31f, .68f, 1.9f);
            ice = id == 32;
            bolt = id == 33;
            edge = bolt ? 0x9673ff : ice ? 0x44cfff : 0xff5521;
            core = bolt ? 0xf1e3ff : ice ? 0xc3fcff : 0xffdf77;
            body = fx.origin();
            forward = Vec3.directionFromRotation(0, mob.yBodyRot);
            side = UP.cross(forward).normalize();
            // Use the actual breath origin. The server's native fireball starts at this
            // socket, which is farther forward than the centre of the multipart head.
            var fallback = body.add(0, mob.getBbHeight() * .71, 0).add(forward.scale(4.8 * size));
            Vec3 source =
                    BossAccess.get(mob, "getHeadPosition") instanceof Vec3 p
                                    && p.distanceToSqr(body) < 2048
                            ? p.add(body.subtract(mob.position()))
                            : fallback;
            Vec3 ray = mob.getLookAngle();
            if (f.key() == TAIL || f.key() == WINGS || f.key() == DIVE || f.key() == LAND)
                mouth = source;
            else {
                Vec3 lips = DragonSockets.take(mob, f.key(), fx, source);
                float handoff = f.key() == CHARGE ? f.ramp(f.impact() - 1, f.impact() + 3) : 0;
                mouth = lips.add(ray.scale(.31 * size)).lerp(source, handoff);
            }
            if (bolt && f.key() == BREATH && BossAccess.bool(mob, "hasLightningTarget")) {
                Vec3 endpoint =
                        new Vec3(
                                coordinate("getLightningTargetX"),
                                coordinate("getLightningTargetY"),
                                coordinate("getLightningTargetZ"));
                var delta = endpoint.subtract(mouth);
                if (delta.lengthSqr() > .01 && delta.lengthSqr() < 65536) ray = delta.normalize();
            }
            aim = ray;
            across = Math.abs(ray.y) < .98 ? UP.cross(ray).normalize() : side;
            above = ray.cross(across).normalize();
        }

        private double coordinate(String method) {
            return BossAccess.get(dragon, method) instanceof Number n
                    ? n.doubleValue()
                    : Double.NaN;
        }

        private Vec3 socket(String key, Vec3 fallback) {
            if (BossAccess.get(dragon, key) instanceof Entity part
                    && !part.isRemoved()
                    && part.level() == dragon.level()) {
                var center =
                        part.getBoundingBox().getCenter().add(body.subtract(dragon.position()));
                double distance = center.distanceToSqr(body);
                if (distance > size * size
                        && distance < 1024
                        && center.distanceToSqr(fallback) < size * size * 12) return center;
            }
            return fallback;
        }

        private Vec3 radial(double phase) {
            return across.scale(Math.cos(phase)).add(above.scale(Math.sin(phase)));
        }

        private void spark(Vec3 start, Vec3 end, float energy, int seed) {
            if (energy <= .01) return;
            Vec3 prev = start;
            for (int i = 1; i <= 5; i++) {
                float q = i * .2f;
                float j = Mth.sin((int) (t * 1.35f) * 13 + i * 4.5f + seed) * size * .14f;
                Vec3 next =
                        i == 5
                                ? end
                                : start.lerp(end, q).add(above.scale(j)).add(across.scale(j * .65));
                fx.line(prev, next, .043f * size, edge, energy * .8f);
                fx.line(prev, next, .014f * size, core, energy);
                if (i == 3)
                    fx.line(
                            next,
                            next.add(above.scale(2 * j)).add(aim.scale(.21 * size)),
                            .018f * size,
                            core,
                            energy * .81f);
                prev = next;
            }
        }

        private void bite() {
            boolean grab = frame.key() == SHAKE;
            float peak = frame.impact();
            float tell =
                    frame.ramp(peak - 12, peak - 4) * (1 - frame.ramp(peak - 2, peak)) * weight;
            float close = frame.pulse(peak + 1, 3.5f) * weight;
            var origin = mouth;
            // Opposing crescents converge at the first active frame. The passenger remains
            // attached to the native mouth during the intermediate shaking motion.
            for (int s : new int[] {1, -1}) {
                var blade = across.scale(size * .66);
                var arch = above.scale(size * s * (.16 + .54 * tell)).add(aim.scale(size * .46));
                fx.arc(origin, blade, arch, 14, 166, .052f * size, edge, tell * .84f);
                fx.line(
                        origin.add(blade.scale(.75 * s)).add(above.scale(s * .55 * size)),
                        origin.add(above.scale(-s * .23 * size)),
                        .073f * size,
                        core,
                        close * .88f);
                if (bolt) spark(origin.add(blade.scale(s)), origin.add(arch), tell * .8f, s);
            }
            fx.glow(origin, size * (grab ? .78f : .53f), core, close);
        }

        private void tail() {
            float load = frame.ramp(5, 17) * (1 - frame.ramp(20, 25));
            float sweep = frame.ramp(17, 23) * (1 - frame.ramp(26, 31));
            float turn = frame.ramp(17, 28);
            Vec3 root = body.add(0, size * 1.22, 0);
            Vec3 tip =
                    DragonSockets.take(
                            dragon,
                            TAIL,
                            fx,
                            socket("tail4Part", root.subtract(forward.scale(size * 5.7))));
            Vec3 aft = tip.subtract(root);
            if (aft.lengthSqr() < .1) return;
            Vec3 lateral =
                    UP.cross(aft)
                            .normalize()
                            .scale(aft.length() * .89)
                            .add(0, (ice ? -.74 : .6) * size, 0);
            fx.glow(tip, .51f * size, edge, weight * (load * .76f + sweep));
            float angle = -73 + turn * 154;
            float span = bolt ? 37 : 54;
            fx.arc(
                    root,
                    aft,
                    lateral,
                    angle - span,
                    angle,
                    .124f * size,
                    edge,
                    weight * sweep * .82f);
            fx.arc(
                    root,
                    aft.scale(.94),
                    lateral.scale(.95),
                    angle - span * .63,
                    angle,
                    .036f * size,
                    core,
                    weight * sweep);
            for (int n = 0; n < 3; n++) {
                Vec3 base = tip.add(0, (n - 1) * .13 * size, 0);
                Vec3 along = base.add(lateral.scale((.17 + n * .04) * load));
                if (bolt) spark(base, along, weight * load, n);
                else fx.line(base, along, .029f * size, core, weight * load * .87f);
            }
        }

        private void wingBlast() {
            for (int beat : BEATS) {
                if (t < beat - 8 || t >= beat + 8) continue;
                float brace = frame.pulse(beat - 3, 4) * weight;
                float cut =
                        frame.ramp(beat - 2, beat + 1)
                                * (1 - frame.ramp(beat + 2, beat + 8))
                                * weight;
                float travel = frame.ramp(beat - 1, beat + 7);
                for (int s : new int[] {1, -1}) {
                    Vec3 out = side.scale(s);
                    Vec3 shoulder = body.add(0, size * 1.6, 0).add(out.scale(2 * size));
                    Vec3 tip =
                            socket(
                                    s == 1 ? "leftWingLowerPart" : "rightWingLowerPart",
                                    shoulder.add(out.scale(2.25 * size)).add(0, .68 * size, 0));
                    Vec3 wake = out.scale((1.4 + travel) * size);
                    fx.arc(
                            shoulder,
                            wake,
                            UP.scale(1.27 * size),
                            -12,
                            61,
                            .065f * size,
                            edge,
                            brace * .75f);
                    fx.glow(tip, .51f * size, core, brace * .87f);
                    if (bolt) spark(shoulder, tip, brace, s);
                    Vec3 blast =
                            body.add(0, dragon.onGround() ? .18 : size, 0)
                                    .add(out.scale((.7 + 1.12 * travel) * size));
                    double depth = (1 + travel * (beat == 35 ? 4.5 : 3.4)) * size;
                    fx.arc(blast, forward.scale(depth), wake, -55, 66, .082f * size, core, cut);
                    fx.arc(
                            blast,
                            forward.scale(depth * .87),
                            wake.scale(.86),
                            -35,
                            63,
                            .156f * size,
                            edge,
                            cut * .49f);
                }
            }
        }

        private void breath() {
            float peak = frame.impact();
            float gather = frame.ramp(0, peak - 3) * (1 - frame.ramp(peak - 1, peak + 1));
            float stream = frame.key() == BREATH ? frame.ramp(peak - 1, peak + 2) : 0;
            float release = frame.pulse(peak + 1, 3);
            float v = (gather + .54f * stream) * weight;
            fx.glow(
                    mouth,
                    size * (.18f + gather * .48f + stream * .28f + release * .69f),
                    edge,
                    weight * (.89f * gather + release + .73f * stream));
            // Different tells at the muzzle. Flame spirals inward, frost crystals lock into
            // opposing pairs, and charge branches jump from both sides of the skull.
            if (v > .04f) {
                fx.glow(mouth, size * .41f, core, v);
                if (ice)
                    fx.ring(mouth, aim, size * (.93 - .34 * gather), .035f * size, edge, .65f * v);
            }
            int count = bolt ? 4 : ice ? 6 : 5;
            for (int n = 0; n < count; n++) {
                double phase = n * Math.PI * 2 / count + (ice ? .08 : bolt ? .33 * t : .17 * t);
                Vec3 direction = radial(phase);
                Vec3 at =
                        mouth.add(direction.scale(size * (1.11 - .32 * gather)))
                                .subtract(aim.scale(.26 * size));
                if (bolt) {
                    spark(at, mouth, v, n);
                } else if (ice) {
                    Vec3 tip = at.add(aim.scale(.58 * size));
                    var branch = direction.scale(.24 * size);
                    fx.line(at.subtract(branch), tip, .046f * size, core, v);
                    fx.line(at.add(branch), tip, .079f * size, edge, v);
                } else {
                    Vec3 prev = at;
                    for (int k = 1; k <= 4; k++) {
                        Vec3 p =
                                mouth.add(radial(phase + .28 * k).scale(size * (1 - k * .19)))
                                        .subtract(aim.scale(.18 * size * (4 - k)));
                        fx.line(prev, p, (.019f + k * .014f) * size, k > 2 ? core : edge, v * .87f);
                        prev = p;
                    }
                }
            }
            if (release > 0) {
                float fly = frame.ramp(peak, peak + 4);
                fx.ring(
                        mouth.add(aim.scale(fly * size * 1.17)),
                        aim,
                        size * (.26 + fly * .85),
                        .082f * size,
                        core,
                        release * weight);
            }
            if (stream > 0) {
                // Keep the far end to the original breath and its terrain occlusion.
                for (int n = 0; n < 3; n++) {
                    double u = (t * .105 + n / 3.0) % 1;
                    float light = (float) Math.sin(u * Math.PI) * stream * weight;
                    var start = mouth.add(aim.scale(u * size * 1.24));
                    Vec3 direction = radial(n * 2.09 + .28 * t);
                    var from = start.add(direction.scale(size * (.22 + u * .23)));
                    var end = from.add(aim.scale(size * .58));
                    if (bolt) spark(from, end, light, n + 1);
                    else fx.line(from, end, .046f * size, core, light * .8f);
                }
            }
        }

        private void dive() {
            Vec3 v = dragon.getDeltaMovement();
            Vec3 flight = v.lengthSqr() > .03 ? v.normalize() : aim;
            float bank = frame.ramp(0, 6) * weight;
            for (int s : new int[] {1, -1}) {
                Vec3 wing =
                        socket(
                                s == 1 ? "leftWingLowerPart" : "rightWingLowerPart",
                                body.add(0, size * 1.46, 0).add(side.scale(s * size * 3.9)));
                for (int n = 0; n < 3; n++) {
                    var start = wing.add(side.scale(s * size * .22 * n));
                    var end =
                            start.subtract(
                                    flight.scale(
                                            size * (2.6 - .39 * n + .38 * Mth.sin(t * .6f + n))));
                    fx.line(
                            start,
                            end,
                            (.067f - .014f * n) * size,
                            n == 0 ? core : edge,
                            bank * (.77f - .16f * n));
                    if (bolt && n == 0) spark(start, end, bank * .82f, s);
                }
            }
        }

        private void landing() {
            float v = frame.ramp(0, 8);
            fx.ring(
                    body.add(0, .145, 0),
                    UP,
                    (.42 + 3.7 * v) * size,
                    .116f * size,
                    edge,
                    weight * (1 - v));
            for (int n = 0; n < 8; n++) {
                var radial = Vec3.directionFromRotation(0, 45 * n + frame.yaw());
                var at = body.add(radial.scale((.8 + v) * size));
                var end =
                        at.add(radial.scale(v * size * 1.74))
                                .add(0, (ice ? 1.17 : .65) * size * Mth.sin(t * .29f), 0);
                if (bolt) spark(at, end, weight * (1 - v), n);
                else fx.line(at, end, .056f * size, core, weight * (1 - v));
            }
        }

        private void roar() {
            float first = frame.impact();
            int n = frame.key() == EPIC_ROAR ? 3 : 2;
            for (int i = 0; i < n; i++) {
                float speed = frame.ramp(first - 2 + 6 * i, first + 9 + 6 * i);
                float force = Mth.sin(speed * Mth.PI) * weight;
                Vec3 at = mouth.add(aim.scale(speed * 2.7 * size));
                fx.ring(at, aim, (.33 + speed * 1.42) * size, .053f * size, edge, .64f * force);
            }
        }
    }
}
