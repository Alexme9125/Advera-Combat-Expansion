package com.advera.aif.client;

/** Model-space distances for Cataclysm's one-block laser sprite, in blocks along the shot. */
public final class GatlingPath {
    private GatlingPath() {}

    static final double HALF = .5;
    private static final double STRAIGHT = 6;
    static final double JOIN = 10;
    private static final double FOCUS = (STRAIGHT + JOIN) / 2;

    /** The back edge stays at the muzzle until the whole bolt has emerged. */
    public static double tail(double distance) {
        return Math.max(0, distance - HALF);
    }

    /**
     * Fraction of the muzzle offset to retain. Keep the near section straight and ease out the last
     * part with a matching slope at both ends.
     */
    public static double weight(double distance) {
        if (distance <= STRAIGHT) return 1 - Math.max(0, distance) / FOCUS;
        double left = Math.max(0, JOIN - distance);
        return left * left / (2 * FOCUS * (JOIN - STRAIGHT));
    }
}
