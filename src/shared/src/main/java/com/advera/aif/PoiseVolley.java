package com.advera.aif;

import java.util.ArrayDeque;

/** A per-shooter, per-victim rolling projectile budget in unscaled combat-mode units. */
final class PoiseVolley {
    private record Spend(long tick, float value) {}

    private final ArrayDeque<Spend> recent = new ArrayDeque<>();
    private long nextPulse;
    private float total;

    float take(long tick, float cost, boolean continuous, boolean battle) {
        while (!recent.isEmpty() && recent.getFirst().tick() <= tick - 20) {
            total -= recent.removeFirst().value();
        }
        if (recent.isEmpty()) total = 0;
        if (continuous && tick < nextPulse) return 0;
        float amount = Math.min(cost, 20 - total);
        if (!(amount > 0)) return 0;
        recent.addLast(new Spend(tick, amount));
        total += amount;
        if (continuous) nextPulse = tick + 5;
        // Debit before scaling, so changing mode cannot grant a second pool.
        return battle ? amount : amount * .5f;
    }
}
