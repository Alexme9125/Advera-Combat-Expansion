package com.advera.aif;

import com.advera.aif.MobMotion.Part;
import com.advera.aif.MobMotion.Style;

/** Geometry, warning cancellation, cadence and follow-through. Runs on a bare JDK 17. */
public final class MobMotionCheck {
    private MobMotionCheck() {}

    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }

    private static void clip(Style style, int first, int end, int... repeats) {
        float step = 0;
        for (int i = 0; i <= end * 8; i++) {
            float t = i / 8f;
            var pose = MobMotion.sample(style, first, end, repeats, t);
            for (Part part : Part.values()) {
                var w = pose.at(part);
                check(w.draw() >= 0 && w.draw() <= 1 && w.hit() >= 0 && w.hit() <= 1, "weight");
                if (i == 0 || t == end) check(w.draw() == 0 && w.hit() == 0, "seam");
            }
            if (t < first) check(pose.edge().hit() < 1, "early peak");
            if (t == first) check(pose.edge().hit() == 1, "missing strike");
            float next = MobMotion.step(style, first, t);
            check(next >= step && next <= 1, "sliding backwards");
            step = next;
        }
        check(step == 1, "unplanted");
        int last = first, number = 0;
        for (int beat : repeats) {
            var middle = MobMotion.sample(style, first, end, repeats, (last + beat) * .5f);
            var point = MobMotion.sample(style, first, end, repeats, beat);
            boolean reverse = style == Style.FLURRY && ++number % 2 == 1;
            check((reverse ? point.edge().draw() : point.edge().hit()) == 1, "missing echo");
            check((reverse ? middle.edge().draw() : middle.edge().hit()) < .8f, "flat combo");
            last = beat;
        }
    }

    public static void main(String[] args) {
        // Same target, two different opportunities to evade the Valkyrie's attacks.
        check(Style.THRUST.covers(2.32, .3, 2.5, 0), "point too short");
        check(!Style.SWEEP.covers(2.32, .3, 2.5, 0), "sweep too long");
        check(!Style.THRUST.covers(2.32, .3, 1.7, .75), "sidestep caught by point");
        check(Style.SWEEP.covers(2.32, .3, 1.7, .75), "sidestep outside sweep");
        check(
                Style.SWEEP.preference(.45, 0, false) > Style.THRUST.preference(.45, 0, false),
                "near");
        check(Style.THRUST.preference(.9, 0, false) > Style.SWEEP.preference(.9, 0, false), "far");
        check(
                Style.SWEEP.preference(.7, .19, false) > Style.THRUST.preference(.7, .19, false),
                "orbit");
        for (Style first : Style.values()) {
            if (first.halfAngle == 0) continue;
            for (Style second : Style.values()) {
                if (second.halfAngle == 0) continue;
                int initial = MobMotion.select(first, second, 2, .3, 1, 0, 0, 0, 0);
                check(initial >= 0, "missing entry");
                check(
                        MobMotion.select(first, second, 2, .3, 1, 0, 0, initial, 2) == 1 - initial,
                        "variant never selected");
                check(
                        MobMotion.select(first, second, 2, .3, -1, 0, 0, initial, 2) == -1,
                        "forced invalid variant");
            }
        }
        check(
                MobMotion.select(Style.SWEEP, Style.THRUST, 2.32, .3, 2.5, 0, 0, 1, 2) == 1,
                "repetition cannot extend a second move");
        for (Style style : Style.values()) {
            check(!style.covers(3, .3, -1.1, 0), "behind");
            check(!style.covers(3, .3, 3.31, 0), "reach");
            for (int w : new int[] {2, 5, 9, 17, 37}) {
                clip(style, w, w + 2);
                clip(style, w, w + 19);
            }
            for (int i = 0; i <= 80; i++) {
                var warning = MobMotion.warning(style, i / 8f);
                check(warning.drive() <= 0 && warning.edge().hit() == 0, "phantom attack");
                if (i >= 72) check(warning.edge().draw() == 0, "uncancelled warning");
            }
        }
        clip(Style.FLURRY, 9, 22, 19);
        clip(Style.FLURRY, 5, 24, 10, 15, 20);
        clip(Style.FLAP, 7, 21, 14);
        clip(Style.FLAP, 6, 23, 11, 16, 21);
        clip(Style.THRUST, 35, 55, 42, 48);
        clip(Style.THRUST, 10, 27, 17, 24);
        clip(Style.THRUST, 6, 21, 16);
        check(MobMotion.recoil(0, 0) == 0 && MobMotion.recoil(1, 0) > .95f, "stun");
        check(MobMotion.recoil(8, 0) > 0 && MobMotion.recoil(12, 3) == 0, "stun release");
        var held = MobMotion.sample(Style.CRUSH, 17, 37, null, 12);
        var release = MobMotion.sample(Style.CRUSH, 17, 37, null, 16);
        check(held.edge().draw() == 1 && held.edge().hit() == 0, "no hammer hold");
        check(
                release.foot().hit() > release.core().hit()
                        && release.core().hit() > release.edge().hit()
                        && release.edge().hit() > release.trail().hit(),
                "phase order");
    }
}
