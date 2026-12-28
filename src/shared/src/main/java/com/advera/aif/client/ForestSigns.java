package com.advera.aif.client;

import static com.advera.aif.ForestMoves.*;

import com.advera.aif.BossAccess;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Local, depth-tested weapon paths and warning geometry. No particles or world modifications. */
final class ForestSigns {
    private static final int FROST = 0x9de9ff,
            WHITE = 0xe3fbff,
            JADE = 0x6ff6cb,
            AMBER = 0xffae68,
            EMBER = 0xff674a,
            ARCANE = 0xcc9bff;
    private static final Vec3 UP = new Vec3(0, 1, 0), X = new Vec3(1, 0, 0), Z = new Vec3(0, 0, 1);

    private ForestSigns() {}

    private static Vec3 radial(Vec3 a, Vec3 b, double angle) {
        return a.scale(Math.cos(angle)).add(b.scale(Math.sin(angle)));
    }

    // Open sectors leave the player and the weapon visible through the mark.
    private static void wheel(
            AttackFx fx,
            Vec3 o,
            Vec3 a,
            Vec3 b,
            double r,
            double angle,
            int count,
            int color,
            float alpha) {
        if (alpha < .01f) return;
        double span = 360.0 / count;
        for (int i = 0; i < count; i++) {
            double mark = angle + span * i;
            fx.arc(o, a.scale(r), b.scale(r), mark, mark + span * .66, .034f, color, alpha);
            Vec3 p = radial(a, b, Math.toRadians(mark));
            fx.line(o.add(p.scale(.83 * r)), o.add(p.scale(1.13 * r)), .026f, color, alpha * .82f);
        }
    }

    private static void sweep(
            AttackFx fx,
            Vec3 center,
            Vec3 a,
            Vec3 b,
            float progress,
            double span,
            int color,
            float strength) {
        if (strength < .01f) return;
        double tip = span * (progress - .50), tail = tip - 55;
        fx.arc(center, a, b, tail, tip, .094f, color, strength);
        fx.arc(
                center,
                a.scale(.94),
                b.scale(.94),
                tail + 12,
                tip - 3,
                .025f,
                WHITE,
                strength * .91f);
        fx.glow(center.add(radial(a, b, Math.toRadians(tip))), .14f, color, strength * .7f);
    }

    // Both ground checks are axis-aligned. The Minoshroom's native origin is the block corner.
    private static void ground(
            AttackFx fx, Vec3 center, double radius, int color, float load, float wave) {
        if (load > .01f) {
            for (int x : new int[] {-1, 1})
                for (int z : new int[] {-1, 1}) {
                    Vec3 edge = center.add(x * radius, 0, z * radius);
                    fx.line(edge, edge.add(-x * radius * .43, 0, 0), .055f, color, load);
                    fx.line(edge, edge.add(0, 0, -z * radius * .43), .055f, color, load);
                }
            wheel(fx, center, X, Z, 1.35 + 1.7 * (1 - load), 45, 4, color, load);
        }
        if (wave <= 0 || wave >= 1) return;
        float fade = .78f * (1 - wave);
        double r = .4 + radius * wave;
        fx.ring(center, UP, r, .12f, color, fade);
        for (int i = 0; i < 10; i++) {
            Vec3 dir = radial(X, Z, i * Math.PI / 5);
            Vec3 mid = center.add(dir.scale(r * .78)).add(dir.cross(UP).scale(.17));
            fx.line(center.add(dir.scale(.24 * r)), mid, .047f, color, fade);
            fx.line(mid, center.add(dir.scale(r)), .029f, WHITE, fade);
            fx.line(
                    center.add(dir.scale(r)),
                    center.add(dir.scale(r + .36)).add(0, .2 + wave, 0),
                    .045f,
                    color,
                    fade * .7f);
        }
    }

    static void draw(Mob mob, AttackFrame f, AttackFx fx) {
        float t = f.age(), h = f.impact(), p = t % 1;
        boolean release = h == 0;
        float a = f.envelope(release ? 0 : 4, 5);
        float draw = release ? 0 : f.ramp(0, Math.max(1, h - 1));
        float pulse = f.pulse(h + .9f, 5);
        float arc = f.ramp(h - 3, h + 6);
        Vec3 origin = fx.origin();
        Vec3 aim = mob.getViewVector(p);
        Vec3 front = Vec3.directionFromRotation(0, Mth.rotLerp(p, mob.yBodyRotO, mob.yBodyRot));
        Vec3 flank = new Vec3(front.z, 0, -front.x);
        Vec3 chest = origin.add(0, mob.getBbHeight() * .64, 0);
        Vec3 floor = origin.add(0, .085, 0);
        switch (f.key()) {
            case COIL, RUSH -> {
                boolean run = f.key() == RUSH;
                int hue = f.variant() == 1 ? EMBER : 0xb3f474;
                Vec3 start = run ? chest : floor;
                for (int side : new int[] {-1, 1}) {
                    Vec3 at = start.add(flank.scale(side * .73));
                    double length = run ? -2.8 : 1.5 + 4 * draw;
                    fx.line(at, at.add(front.scale(length)), .055f, hue, a * .62f);
                    fx.line(
                            at.add(front.scale(length)),
                            start.add(front.scale(length + (run ? -.6 : .85))),
                            .035f,
                            hue,
                            a * .74f);
                }
            }
            case BOLT, BOMB -> {
                int hue = f.key() == BOMB ? 0xff9764 : 0xabec91;
                Vec3 hand = origin.add(flank.scale(.65)).add(0, mob.getBbHeight() * .82, 0);
                double r = release ? .29 + .58 * arc : .13 + .29 * draw;
                wheel(fx, hand, flank, UP, r, t * 4, f.key() == BOMB ? 3 : 6, hue, a * .83f);
                if (release) {
                    fx.line(hand, hand.add(aim.scale(.45 + arc)), .072f, WHITE, .76f * pulse);
                    fx.ring(hand, aim, .18 + .51 * arc, .028f, hue, .6f * a);
                } else {
                    fx.glow(hand, (float) r * .68f, hue, a * .53f);
                    fx.ring(hand, front, r * .76, .022f, ARCANE, .41f * a);
                }
            }
            case DRAIN, CALL, VANISH -> {
                int color = f.key() == DRAIN ? 0xf577b6 : f.key() == CALL ? 0x9aed76 : ARCANE;
                wheel(fx, floor, X, Z, 1.09, -t * 3, 5, color, a * .63f);
                for (int i = 0; i < 4; i++) {
                    Vec3 v = radial(front, flank, t * .073 + Math.PI * i / 2);
                    fx.line(floor.add(v), chest.add(v.scale(.55)), .024f, color, .5f * a);
                }
                fx.glow(chest, .35f, color, .48f * pulse);
            }
            case SABER ->
                    sweep(
                            fx,
                            chest,
                            front.scale(1.6),
                            flank.scale(1.6).add(0, -.55, 0),
                            arc,
                            154,
                            ARCANE,
                            a * .83f);
            case QUAKE -> {
                Vec3 o = new Vec3(mob.getBlockX(), mob.getBlockY() + .075, mob.getBlockZ());
                // Preserve the native square warning area. The first visible impact is
                // between the two hooves, then the wave propagates across the target area.
                float warning = release ? 0 : a * (.17f + .25f * draw) * (1 - f.ramp(h - 4, h));
                ground(fx, o, 7.5, AMBER, warning, release ? f.ramp(1.2f, 13) : 0);
                if (release) {
                    Vec3 hooves = floor.add(front.scale(.34));
                    float fade = 1 - f.ramp(.5f, 4.3f);
                    for (int sign : new int[] {-1, 1}) {
                        Vec3 hoof = hooves.add(flank.scale(.27 * sign));
                        fx.ring(hoof, UP, .09 + .54 * f.ramp(.1f, 4.2f), .053f, AMBER, fade);
                        fx.glow(hoof, .115f, WHITE, fade * .76f);
                    }
                }
            }
            case HORNS -> {
                for (int side : new int[] {-1, 1}) {
                    Vec3 near = floor.add(flank.scale(.85 * side));
                    fx.line(near, near.add(front.scale(1.2 + 4 * draw)), .052f, AMBER, .6f * a);
                    fx.line(
                            chest.add(flank.scale(side * .65)),
                            chest.add(front.scale(.96)),
                            .036f,
                            WHITE,
                            .52f * pulse);
                }
            }
            case CLEAVE ->
                    sweep(
                            fx,
                            chest,
                            front.scale(2.22),
                            flank.scale(2.1).add(0, -1.1, 0),
                            arc,
                            156,
                            AMBER,
                            a * .86f);
            case BITE, FIRE, MORTAR -> hydra(mob, fx, f, p, a);
            case MUSTER -> {
                float r = .8f + .32f * draw;
                wheel(fx, chest, flank, UP, r, -t * 1.8, 3, JADE, a * .51f);
                if (f.variant() == 0)
                    fx.line(chest, chest.add(front.scale(1 + 2.3 * draw)), .032f, JADE, .62f * a);
                else if (f.variant() == 1) fx.arc(chest, UP, front, 10, 102, .051f, JADE, a * .62f);
                else wheel(fx, chest, X, Z, 1.32, t * 1.8, 8, JADE, a * .43f);
            }
            case LUNGE, BASH -> {
                Vec3 far = chest.add(front.scale(1.68));
                fx.line(chest, far, .103f, JADE, .77f * pulse);
                fx.ring(far, front, .23 + .54 * arc, .037f, WHITE, .6f * pulse);
                for (int s : new int[] {-1, 1})
                    fx.line(chest.add(flank.scale(s * .43)), far, .024f, JADE, .6f * a);
            }
            case AXE, PICKS -> {
                float cycle = t / Math.max(4, f.variant());
                float turn = cycle - (int) cycle;
                // Smooth travelling arcs instead of a flash per flying pick.
                if (f.key() == AXE) {
                    Vec3 shoulder = chest.add(flank.scale(.55));
                    fx.arc(
                            shoulder,
                            UP.scale(.8),
                            front.scale(.95),
                            360 * turn,
                            360 * turn + 92,
                            .058f,
                            JADE,
                            a * .65f);
                } else wheel(fx, chest, X, Z, 1.04 + turn * .36, 45 * cycle, 8, JADE, a * .55f);
            }
            case VOLLEY, RAIN -> {
                Vec3 face = chest.add(front.scale(mob.getBbWidth() * .5));
                if (f.key() == RAIN) {
                    for (int i = 0; i < 8; i++) {
                        Vec3 start =
                                origin.add(
                                        radial(X, Z, i * Math.PI / 4 + t * .019)
                                                .scale(mob.getBbWidth() * .42));
                        fx.line(start, start.add(0, -1.7, 0), .046f, 0xff8399, .43f * a);
                    }
                } else {
                    wheel(
                            fx,
                            face,
                            UP,
                            flank,
                            release ? 1 + 2 * arc : 2.1 - 1.12 * draw,
                            5 * t,
                            3,
                            EMBER,
                            a * .79f);
                    fx.glow(face, release ? .84f : .4f + .4f * draw, AMBER, .63f * a);
                }
            }
            case ICE, TOSS -> {
                Vec3 palm = chest.add(0, .7, 0);
                if (!release) wheel(fx, palm, UP, front, .84, t * 3, 6, FROST, a * .68f);
                else sweep(fx, palm, front.scale(2), UP.scale(-1.9), arc, 112, FROST, a * .74f);
            }
            case FRENZY, LAND -> {
                double radius = 5 + mob.getBbWidth() * .5;
                if (f.key() == LAND) ground(fx, floor, radius, FROST, 0, f.ramp(-1, 10));
                else wheel(fx, chest, X, Z, radius * .35, t * 3, 4, FROST, a * .52f);
            }
            case SUMMON -> {
                Vec3 crown = chest.add(0, 1.08, 0);
                wheel(fx, crown, X, Z, release ? .8 + arc : .82, t * 2.2, 6, FROST, .7f * a);
                fx.glow(crown, .32f, WHITE, .46f * a);
            }
            case DROP, CRUSH -> {
                Vec3 target =
                        f.key() == CRUSH
                                ? floor
                                : new Vec3(origin.x, f.variant() / 16.0 + .07, origin.z);
                wheel(fx, target, X, Z, 1.35 + arc, t * 2.8, 6, FROST, a * .77f);
                fx.ring(target, UP, .94, .028f, WHITE, .56f * a);
                if (f.key() == CRUSH) fx.ring(target, UP, .5 + 2.42 * arc, .114f, FROST, a * .55f);
                else
                    for (int s : new int[] {-1, 1}) {
                        Vec3 foot = target.add(flank.scale(s * .94));
                        fx.line(
                                foot,
                                foot.add(0, Math.max(.05, Math.min(4, origin.y - target.y)), 0),
                                .034f,
                                FROST,
                                a * .4f);
                    }
            }
            case BEAM -> {
                Vec3 src = origin.add(0, .25, 0);
                Vec3 cross = aim.cross(flank).normalize();
                wheel(
                        fx,
                        src.add(aim.scale(.82)),
                        flank,
                        cross,
                        release ? .55 : .77 - .24 * draw,
                        t * 2.4,
                        6,
                        FROST,
                        .81f * a);
                fx.line(
                        src,
                        src.add(aim.scale(release ? 20 : 2 + draw * 5)),
                        release ? .065f : .028f,
                        release ? WHITE : FROST,
                        (release ? .77f : .41f) * a);
                if (release) fx.line(src, src.add(aim.scale(20)), .2f, FROST, .23f * a);
            }
            case SKATE ->
                    sweep(fx, chest, front.scale(1.5), flank.scale(1.5), arc, 159, FROST, a * .8f);
            default -> {}
        }
    }

    private static void hydra(Mob m, AttackFx fx, AttackFrame f, float partial, float opacity) {
        if (!(BossAccess.get(m, "hc") instanceof Object[] heads)) return;
        for (int i = 0; i < heads.length; i++) {
            if (!(BossAccess.get(heads[i], "headEntity") instanceof Entity head)
                    || head.isRemoved()) continue;
            String state = String.valueOf(BossAccess.get(head, "getState"));
            int key =
                    switch (state) {
                        case "BITE_READY", "BITING" -> BITE;
                        case "FLAME_BEGINNING", "FLAMING" -> FIRE;
                        case "MORTAR_BEGINNING", "MORTAR_SHOOTING" -> MORTAR;
                        default -> 0;
                    };
            if (key == 0) continue;
            Vec3 forward = head.getViewVector(partial);
            Vec3 mouth =
                    head.getPosition(partial)
                            .add(0, head.getBbHeight() * .43, 0)
                            .add(forward.scale(1.31));
            int color = key == BITE ? AMBER : key == MORTAR ? 0xffd369 : EMBER;
            float amount = opacity * (i == f.variant() ? .78f : .54f);
            fx.ring(mouth, forward, key == BITE ? .68 : .47, .043f, color, amount);
            if (key != BITE) fx.glow(mouth, .37f, color, .61f * amount);
            else fx.line(mouth, mouth.add(forward.scale(1.28)), .052f, WHITE, .69f * amount);
        }
    }
}
