package com.advera.aif;

/** Probe continuous turns, the final wing impact and tall or shallow descents. */
public final class PoiseTravelCheck {
    private PoiseTravelCheck() {}

    private static void check(boolean value) {
        if (!value) throw new AssertionError("impact travel");
    }

    /** No integer step may tunnel through a floor or exhaust a normal landing in midair. */
    public static void main(String[] args) {
        check(!ImpactTravel.wingOpening(27, 28, false));
        check(!ImpactTravel.wingOpening(33, 34, false));
        check(ImpactTravel.wingOpening(34, 35, false));
        check(ImpactTravel.wingOpening(33, 36, false));
        check(!ImpactTravel.wingOpening(35, 36, false));
        check(!ImpactTravel.wingOpening(2, 36, true));
        for (int i = 0; i <= 38; i++) {
            for (double initial : new double[] {-2, 0, 1, 3}) {
                double remaining = 68.4;
                for (int t = 0; t < 112 && remaining > 0; t++) {
                    double step = ImpactTravel.drop(t, initial, remaining, i);
                    check(step > 0 && step <= Math.min(1.7, remaining));
                    remaining -= step;
                }
                check(remaining < 1e-6);
            }
        }
        for (int i = 1; i <= 9; i++) {
            double a = ImpactTravel.turn(12, -180, i - 1), b = ImpactTravel.turn(12, -180, i);
            check(b < a && a - b < 30);
        }
        check(ImpactTravel.turn(12, -180, 9) == -168);
        check(ImpactTravel.neck(0, 7) == 0 && ImpactTravel.neck(10, 7) == 7);
        check(ImpactTravel.drift(9, 10) == 0);
    }
}
