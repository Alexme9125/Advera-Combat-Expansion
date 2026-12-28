package com.advera.aif;

import com.advera.aif.client.AttackFrame;
import com.advera.aif.client.GatlingPath;

/** Validate sub-tick interpolation and the shortest interruption/release paths. */
public final class AttackFrameCheck {
    private AttackFrameCheck() {}

    private static void close(float value, float expected) {
        if (!Float.isFinite(value) || Math.abs(value - expected) > .00001F)
            throw new AssertionError(value);
    }

    public static void main(String[] args) {
        // A laser must not protrude behind the muzzle or jump when it rejoins the real path.
        close((float) GatlingPath.tail(0), 0);
        close((float) GatlingPath.tail(.5), 0);
        close((float) GatlingPath.tail(1.5), 1);
        close((float) GatlingPath.weight(0), 1);
        close((float) GatlingPath.weight(12), 0);
        for (int i = 0; i <= 192; i++) {
            double t = i / 16.0;
            double w = GatlingPath.weight(t);
            if (!(w >= 0 && w <= 1) || w > GatlingPath.weight(t - .0625))
                throw new AssertionError(t);
            if (t <= 6) close((float) w, (float) (1 - t / 8));
            double tail = GatlingPath.tail(t);
            double back = tail + 1.5 * GatlingPath.weight(tail);
            double front = t + .5 + 1.5 * GatlingPath.weight(t + .5);
            if (!(back >= 1.5 && front > back)) throw new AssertionError(t);
        }
        for (double edge : new double[] {6, 10}) {
            double a = GatlingPath.weight(edge - .0001),
                    b = GatlingPath.weight(edge),
                    c = GatlingPath.weight(edge + .0001);
            close((float) ((b - a) * 10000), (float) ((c - b) * 10000));
        }
        for (int duration : new int[] {1, 6, 10, 16, 24, 35, 50, 80, 1200}) {
            int peak = duration / 2;
            for (int n = 0; n <= duration * 8; n++) {
                float t = n / 8f;
                var f = new AttackFrame(4, duration, peak, 0, t, -30, 10);
                close(f.ramp(0, duration) + f.ramp(duration, 0), 1);
                float alpha = f.envelope(2, 4);
                if (!Float.isFinite(alpha) || alpha < 0 || alpha > 1) throw new AssertionError();
                if (t == 0 || t == duration) close(alpha, 0);
                if (t == peak) close(f.pulse(peak, 2), 1);
                if (Math.abs(t - peak) >= 2) close(f.pulse(peak, 2), 0);
                close(f.ramp(peak, peak), t >= peak ? 1 : 0);
                close(f.pulse(peak, 0), 0);
                close(f.envelope(0, 0), 1);
            }
        }
    }
}
