package com.advera.aif.client;

/** A pose sample in game ticks, interpolated at the same partial tick as the mob's native pose. */
public record AttackFrame(
        int key, int duration, int impact, int variant, float age, float yaw, float pitch) {
    private static float smooth(float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    /** Smoothly interpolate a normalized value over a range of ticks. */
    public float ramp(float start, float end) {
        if (end == start) return age >= end ? 1 : 0;
        return smooth((age - start) / (end - start));
    }

    /** Bell-shaped weight centered on a specific tick. */
    public float pulse(float peak, float radius) {
        return radius > 0 ? smooth(1 - Math.abs(age - peak) / radius) : 0;
    }

    /** Fade independently at the beginning and end of the attack. */
    public float envelope(float fadeIn, float fadeOut) {
        return (fadeIn <= 0 ? 1 : ramp(0, fadeIn))
                * (fadeOut <= 0 ? 1 : 1 - ramp(duration - fadeOut, duration));
    }
}
