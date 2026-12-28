package com.advera.aif;

import java.util.UUID;

/** One encounter-wide round. A cleared gauge waits one tick for native transitions to settle. */
final class BossRound {
    final BossProfile profile;
    final int maximum;
    double current;
    long lastCombat, downSince, downUntil, guardUntil, stumbleUntil, zeroAt = -1, openedAt = -1;
    int queued, stumbleDuration;
    boolean spent, requiresNewHit;
    UUID breaker;

    BossRound(BossProfile p, int players, long now) {
        profile = p;
        maximum = p.maximum(players);
        current = maximum;
        lastCombat = now;
    }

    boolean pending() {
        return zeroAt >= 0 && downUntil == 0;
    }

    boolean spentWindow(long now) {
        return downUntil != 0 && now >= downUntil;
    }

    boolean down(long now) {
        return now < downUntil;
    }

    int priority(long now) {
        return breaker == null || !down(now) || spent
                ? 0
                : (int) Math.max(0, 30 - (now - downSince));
    }

    boolean reserve(UUID player, long now) {
        if (spent || !down(now) || (priority(now) > 0 && !player.equals(breaker))) return false;
        spent = true;
        return true;
    }

    boolean lose(long now, UUID player, double points, double fraction, boolean fresh) {
        if (now < guardUntil
                || downUntil != 0
                || pending()
                || !Double.isFinite(points)
                || !Double.isFinite(fraction)
                || points < 0
                || fraction < 0
                || points + fraction <= 0) return false;
        if (requiresNewHit && !fresh) return false;
        lastCombat = now;
        double before = current;
        current = requiresNewHit ? 0 : Math.max(0, current - points - fraction * maximum);
        requiresNewHit = false;
        if (current < .0001) {
            current = 0;
            zeroAt = now;
            breaker = player;
            queued = 0;
            stumbleUntil = 0;
        } else queued = Math.max(queued, profile.crossed(before, current, maximum));
        return true;
    }

    void transfer(long now) {
        if (current == 0) {
            current = 1;
            requiresNewHit = true;
        }
        queued = 0;
        stumbleUntil = 0;
        breaker = null;
        downSince = 0;
        downUntil = 0;
        zeroAt = -1;
        openedAt = -1;
        spent = false;
        lastCombat = now;
    }

    void open(long now) {
        downSince = now;
        downUntil = now + profile.ticks();
        lastCombat = now;
        spent = false;
    }

    void stumble(long now) {
        stumbleDuration = queued;
        stumbleUntil = now + queued;
        queued = 0;
    }

    int phase(long now) {
        if (down(now)) return 2;
        if (guardUntil > now) return 3;
        if (pending()) return 5;
        return stumbleUntil > now ? 1 : 0;
    }
}
