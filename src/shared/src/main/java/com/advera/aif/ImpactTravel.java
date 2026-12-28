package com.advera.aif;

/** Tick-space trajectories shared by authoritative movement and pose tests. */
final class ImpactTravel {
    private ImpactTravel() {}

    static final int THIRD_WING = 35;
    static final int TURN_TICKS = 9;

    static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    static float turn(float start, float delta, int tick) {
        return start + delta * (float) smooth((double) tick / TURN_TICKS);
    }

    // Ease into the fall, then flare over the last few blocks. Never overshoot the surface.
    static double drop(int tick, double initial, double clearance, int boss) {
        double terminal =
                switch (boss) {
                    case 31, 32, 33 -> 1.7;
                    case 6, 11 -> 1.02;
                    case 9, 15 -> 1.53;
                    case 0 -> 1.15;
                    default -> 1.28;
                };
        double start = .12 + Math.min(.56, Math.max(0, initial));
        double accelerating = start + (terminal - start) * smooth(tick / 8.0);
        double braking = .16 + (terminal - .16) * smooth(clearance / 3.2);
        return Math.max(0, Math.min(clearance, Math.min(accelerating, braking)));
    }

    static double drift(int tick, int duration) {
        return 1 - smooth((tick + 1.0) / duration);
    }

    static double neck(int tick, double height) {
        return height * smooth(tick / 10.0);
    }

    static boolean wingOpening(int previous, int current, boolean changed) {
        return current == THIRD_WING || !changed && previous < THIRD_WING && current > THIRD_WING;
    }
}
