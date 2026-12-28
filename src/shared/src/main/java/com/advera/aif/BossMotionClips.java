package com.advera.aif;

import com.advera.aif.BossMotionStyle.Stroke;
import com.advera.aif.ExecutionChoreography.Beat;
import com.advera.aif.ExecutionChoreography.Grip;
import com.advera.aif.ExecutionChoreography.Move;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import yesman.epicfight.api.animation.AnimationClip;

/** Bake a different attack line for the exposed part. All server-authored contacts stay put. */
final class BossMotionClips {
    private record Key(Move move, boolean variant, Stroke stroke, boolean swimming) {}

    private static final Map<Key, AnimationClip> CLIPS = new HashMap<>();

    private BossMotionClips() {}

    static AnimationClip clip(Move move, boolean variant, Stroke style, boolean wet) {
        return CLIPS.computeIfAbsent(new Key(move, variant, style, wet), BossMotionClips::bake);
    }

    private static AnimationClip bake(Key key) {
        var m = key.variant ? ExecutionChoreography.VARIANTS.get(key.move.name()) : key.move;
        var frames = new ArrayList<Beat>();
        int strike = m.hitTick();
        boolean high =
                key.swimming
                        || key.stroke == Stroke.JAW
                        || key.stroke == Stroke.LIFT
                        || key.stroke == Stroke.RISE;
        boolean across = key.swimming || key.stroke == Stroke.HEAVE || key.stroke == Stroke.RISE;
        boolean sideSlam = (m.name().equals("hammer") || m.name().equals("greatsword")) && across;
        boolean shortBlade = m.name().endsWith("dagger");
        boolean spear = m.name().equals("spear");
        boolean pull =
                m.name().equals("axe")
                        && !key.variant
                        && (key.stroke == Stroke.HOOK || key.stroke == Stroke.REVERSE);
        for (var b : m.beats()) {
            int offset = b.tick() - strike;
            if (b.tick() == 0 || b.tick() == m.duration()) {
                frames.add(b);
                continue;
            }
            if (sideSlam && offset >= -9 && offset <= 9) continue;
            if (pull && offset >= -7 && offset <= 6) continue;
            int angle = 0, rise = 0, twist = 0, out = 0;
            int depth = b.advance(),
                    dip = b.dip(),
                    turn = b.turn(),
                    bank = b.tilt(),
                    lean = b.lean();
            boolean load =
                    offset >= (m.quantum() || m.name().startsWith("dual_") ? -4 : -7)
                            && offset < 0
                            && !m.name().equals("glass");
            boolean drive = offset >= 0 && offset <= 3;
            if (load && !m.name().equals("energy_red")) {
                turn += (turn < 0 ? -7 : 7);
                dip += 6;
                depth -= 5;
            }
            if (drive) {
                depth += shortBlade ? 9 : spear ? 0 : 4;
                turn += turn >= 0 ? 4 : -4;
            }
            switch (m.name()) {
                case "energy_red" -> {
                    // Keep the tip planted through both pulses, including high weak points.
                    if (b.tick() >= 10 && b.tick() <= 22) {
                        rise = high ? 10 : 0;
                        angle = high ? 13 : 0;
                    }
                }
                case "quantum", "dual_quantum" -> {
                    // Raise only the finishing edge when the exposed jaw is high.
                    if (offset >= -2 && offset <= 2) {
                        int direction = high ? 1 : key.stroke == Stroke.REVERSE ? -1 : 0;
                        rise = direction * Math.min(11, 5 * (offset + 2));
                        angle = direction * (offset <= 0 ? 8 : 3);
                    }
                }
                case "dual_sword" -> {
                    if (offset >= -2 && offset <= 2) {
                        rise = high ? 14 : 0;
                        angle = high ? 12 : key.stroke == Stroke.REVERSE ? -7 : 0;
                    }
                }
                case "sword", "katana", "energy" -> {
                    if (offset >= -3 && offset <= 6) {
                        int direction = high ? 1 : key.stroke == Stroke.REVERSE ? -1 : 0;
                        rise = direction * Math.max(-16, Math.min(23, offset * 11));
                        angle = direction * Math.max(-17, Math.min(38, offset * 16));
                        bank += direction * offset * 2;
                        if (key.stroke == Stroke.DRIVE) twist = offset <= 0 ? 36 : 13;
                    }
                }
                case "dual_dagger" -> {
                    // Preserve a straight thrust and the recoil of the non-striking arm.
                    if (load || drive) {
                        rise = high ? 12 : 0;
                        angle = high ? 16 : 0;
                        twist = drive && key.stroke == Stroke.REVERSE ? 22 : 0;
                    }
                }
                case "dagger" -> {
                    if (load) {
                        rise = high ? -28 : 9;
                        angle = high ? 66 : -8;
                    }
                    if (drive) {
                        angle = high ? 53 : 9;
                        rise = high ? -4 : 8;
                        twist = key.stroke == Stroke.REVERSE ? 44 : 16;
                    }
                }
                case "spear", "longsword" -> {
                    if (load) {
                        rise = high ? -12 : -4;
                        angle = high ? -10 : 3;
                    }
                    if (drive) {
                        rise = high ? 10 : 0;
                        angle = high ? 24 : 6;
                        twist = 44;
                    }
                    if (key.stroke == Stroke.HEAVE && offset >= 5 && offset <= 9) {
                        depth -= 21;
                        dip -= 8;
                        lean -= 18;
                        rise += 15;
                    }
                    if (key.stroke == Stroke.BIND && b.tick() < strike - 7) {
                        angle -= 15;
                        rise -= 9;
                    }
                }
                case "greatsword", "hammer" -> {
                    if (load) {
                        dip -= 5;
                        rise = 2;
                    }
                    if (drive) {
                        angle += 21;
                        rise += 13;
                        dip -= 5;
                        lean -= 7;
                    }
                }
                case "fist" -> {
                    if (key.stroke == Stroke.BIND && b.tick() <= 9) rise = -10;
                    if (load) {
                        rise = -9;
                        dip += 5;
                    }
                    if (drive) {
                        rise += 12;
                        depth += 6;
                        dip -= 5;
                        lean -= 7;
                        twist += 36;
                    }
                }
                case "axe", "tool" -> {
                    if (drive) {
                        angle += high ? 34 : 12;
                        rise += 9;
                        dip -= 5;
                        lean -= 6;
                    }
                    if (key.stroke == Stroke.DRIVE && b.tick() <= 11) {
                        angle = -22;
                        twist = 31;
                    }
                }
                case "glass" -> {
                    if (b.tick() >= 8 && offset <= 1) {
                        twist = Math.min(50, 6 * Math.max(0, b.tick() - 16));
                        out += 4;
                    }
                    if (offset >= 1 && offset <= 5) {
                        depth -= 14;
                        lean -= 11;
                    }
                }
                default -> {
                    if (drive) twist = 24;
                }
            }
            if (key.swimming) {
                dip = Math.max(0, dip / 3);
                lean = lean * 2 / 3;
                bank += offset < 0 ? -7 : 12;
            }
            Grip g = b.main();
            Grip other = b.other();
            // Bimanual grips have no independent support trajectory; the rig solves both
            // palms after the new blade orientation has been selected.
            // Preserve the support arm's path. Moving both wrists would turn the
            // single finishing strike back into a paired attack on large targets.
            boolean left = m.leftLead();
            var hand = left ? g : adjust(g, rise, out, angle, twist);
            if (left) other = adjust(other, rise, out, angle, -twist);
            frames.add(new Beat(b.tick(), turn, lean, bank, dip, b.shift(), depth, hand, other));
        }
        if (sideSlam) across(frames, strike);
        if (pull) hook(frames, strike);
        frames.sort(java.util.Comparator.comparingInt(Beat::tick));
        return ExecutionRig.bake(
                new Move(
                        m.name(),
                        m.duration(),
                        strike,
                        m.gripGap(),
                        List.copyOf(frames),
                        m.leftLead()));
    }

    private static Grip adjust(Grip h, int y, int z, int pitch, int roll) {
        return new Grip(
                h.right(),
                h.up() + y,
                h.forward() + z,
                h.azimuth(),
                h.elevation() + pitch,
                h.twist() + roll);
    }

    private static Beat both(
            int t, int turn, int lean, int bank, int dip, int side, int advance, Grip g) {
        return new Beat(t, turn, lean, bank, dip, side, advance, g, null);
    }

    // A furnace rim or a submerged jaw takes a winding lateral blow. The long haft carries
    // the torso past the centre on the recoil instead of striking imaginary ground.
    private static void across(List<Beat> frames, int t) {
        frames.add(both(t - 9, -63, 22, -19, 22, 17, -14, new Grip(42, -26, -4, 115, -8, 62)));
        frames.add(both(t - 6, -85, 12, -21, 21, 19, -18, new Grip(38, -8, -17, 135, 8, 82)));
        frames.add(both(t - 3, -84, 9, -20, 24, 17, -18, new Grip(38, -5, -14, 128, 4, 91)));
        frames.add(both(t - 2, -52, 14, -13, 19, 14, -3, new Grip(42, -9, 8, 78, -3, 94)));
        frames.add(both(t - 1, -21, 18, -8, 16, 5, 12, new Grip(31, -14, 33, 41, -5, 92)));
        frames.add(both(t, 12, 21, 6, 17, -1, 24, new Grip(5, -13, 53, -3, -4, 88)));
        frames.add(both(t + 1, 32, 23, 11, 19, -8, 25, new Grip(-8, -15, 52, -29, -6, 89)));
        frames.add(both(t + 3, 76, 17, 24, 22, -17, 16, new Grip(-37, -7, 18, -109, 13, 73)));
        frames.add(both(t + 6, 82, 12, 25, 24, -18, 10, new Grip(-38, -11, 13, -119, 9, 63)));
        frames.add(both(t + 9, 33, 17, 11, 19, -9, 8, new Grip(-7, -23, 39, -43, -3, 48)));
    }

    private static void hook(List<Beat> keys, int t) {
        var brace = new Grip(-30, -15, 31, -12, 8, 0);
        keys.add(new Beat(t - 7, -33, 13, -13, 18, 7, -8, new Grip(47, 28, 13, 69, 51, 43), brace));
        keys.add(
                new Beat(t - 4, -51, -4, -17, 12, 9, -6, new Grip(55, 32, -7, 104, 43, 63), brace));
        keys.add(new Beat(t - 2, -16, 12, -6, 14, 1, 4, new Grip(42, 12, 33, 39, 22, 49), brace));
        keys.add(new Beat(t, 33, 23, 14, 21, -6, 27, new Grip(2, -7, 71, -8, -6, 49), brace));
        keys.add(new Beat(t + 2, 34, 25, 15, 23, -7, 26, new Grip(1, -10, 69, -11, -8, 87), brace));
        keys.add(
                new Beat(
                        t + 4, -27, 2, -7, 14, 11, -12, new Grip(49, -21, 10, 36, -24, 83), brace));
        keys.add(
                new Beat(
                        t + 6,
                        -58,
                        -3,
                        -21,
                        7,
                        16,
                        -21,
                        new Grip(59, -19, -18, 73, -21, 81),
                        brace));
    }
}
