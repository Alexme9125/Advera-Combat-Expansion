package com.advera.aif.client;

/** A pose envelope on the game clock. Repeated passes over one frame never integrate twice. */
public final class RecoveryCurve {
    private double lastTime = Double.NEGATIVE_INFINITY;
    private double transition;
    private float from, last;
    private int phase;
    private boolean executing;

    private static float smooth(float x) {
        float t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }

    /** Phase 0 is free movement. The return value is a visual weight only. */
    public float sample(
            double now,
            int state,
            boolean claimed,
            float age,
            float remaining,
            float enter,
            float rise,
            float lean) {
        if (now - lastTime > rise || now < lastTime - 1) {
            phase = 0;
            executing = false;
            from = last = 0;
            transition = now - Math.max(0, age);
            lastTime = Double.NEGATIVE_INFINITY;
        }
        if (phase != state || executing != claimed) {
            from = last;
            transition = Double.isFinite(lastTime) ? now : now - Math.max(0, age);
            phase = state;
            executing = claimed;
        }
        float elapsed = (float) Math.max(0, now - transition);
        lastTime = now;
        if (phase == 0) return last = from * (1 - smooth(elapsed / rise));
        float goal = claimed ? lean : lean * smooth(remaining / rise);
        float ramp = claimed && from > 0 ? Math.min(3, enter) : enter;
        return last = from + (goal - from) * smooth(elapsed / ramp);
    }
}
