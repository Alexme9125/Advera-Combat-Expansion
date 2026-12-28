package com.advera.aif;

/** Shared server step distances and client stance timing, measured in blocks and game ticks. */
public final class BossFootwork {
    private BossFootwork() {}

    static final int THRUST_HIT = 13;
    static final int RIPOSTE_HIT = 6;
    static final int SPELL_WINDUP = 14;
    static final double BODY_CLEARANCE = 1.37;
    // The leading foot settles three ticks before the hit, allowing interpolation on observers.
    private static final double[] SHORT = {.13, .35, .36, .16};
    private static final double[] NORMAL = {.09, .23, .31, .26, .11};
    private static final double[] LONG = {.065, .16, .245, .25, .19, .09};
    private static final double[] COUNTER = {.24, .46, .30};

    static double travel(double distance) {
        return Math.max(0, Math.min(3.45, distance - 1.95));
    }

    private static double[] pattern(double length) {
        return length > 2.35 ? LONG : length > 1.15 ? NORMAL : SHORT;
    }

    static double step(double length, int age, boolean counter) {
        var steps = counter ? COUNTER : pattern(length);
        int first = counter ? 2 : THRUST_HIT - 2 - steps.length;
        int index = age - first;
        return index < 0 || index >= steps.length ? 0 : length * steps[index];
    }

    static double allowed(double step, double along, double side) {
        return Math.abs(side) < 1.05 ? Math.min(step, Math.max(0, along - BODY_CLEARANCE)) : step;
    }

    static boolean thrustContact(double along, double side, double width) {
        return along >= .2 && along <= 2.47 && Math.abs(side) <= .39 + width * .5;
    }

    static boolean counterContact(double along, double side, double width) {
        return along > 0 && along <= 2.98 && Math.abs(side) <= .47 + width * .5;
    }

    static int crabContact(int clock) {
        if (clock < 0 || clock > 56) return 0;
        int hit = clock <= 16 ? 16 : clock <= 36 ? 36 : 56;
        return hit - clock <= 6 ? hit : 0;
    }

    static boolean guardActive(int age) {
        return age >= 10 && age < 16;
    }

    /** The timed guard is still travelling across the chest on ticks six through nine. */
    public static float guardRaise(float age) {
        return .62f * ease(age / 7) + .38f * ease((age - 7) / 3);
    }

    private static float ease(float t) {
        t = Math.min(1, Math.max(0, t));
        return t * t * (3 - 2 * t);
    }

    /**
     * Foot plant follows the confirmed distance, including a thrust shortened by an approaching
     * opponent.
     */
    public static float stride(float age, float length) {
        float range = ease(length / 3.45f);
        float reach = Math.min(1, Math.max(0, length / 3.45f));
        float start = 7 - 2 * range;
        float spring = ease((age - start + 2) / 2.5f);
        float extend = ease((age - start - .5f) / (12 - start));
        float swing = (float) Math.sin(Math.PI * extend);
        float plant = ease((age - 10) / 3);
        float recover = ease((age - 14) / 7);
        return 8
                + (1 - recover)
                        * (spring * (6 + 9 * reach)
                                - swing * (13 + 39 * reach)
                                + plant * (6 + 18 * reach));
    }
}
