package com.advera.aif;

import java.util.UUID;

/** Server game-time deadlines. Never add independent stagger durations together. */
final class PoiseState {
    static final int NORMAL = 0, STAGGER = 1, BROKEN = 2, PROTECTED = 3, CLEAR = 4;
    static final int DOWN = 80, PRIORITY = 30, RECOVER = 20, DISENGAGE = 200;
    final int maximum;
    float current;
    long staggerEnd, nextStagger, breakEnd, guardEnd, lastCombat;
    boolean spent, pending;
    UUID breaker;

    PoiseState(int maximum, long now) {
        this.maximum = maximum;
        current = maximum;
        lastCombat = now;
    }

    static int size(float width, float height) {
        int units = Math.round(100 * Math.max(height, width * 1.6f));
        return units < 130 ? 60 : units < 220 ? 100 : units < 300 ? 140 : units < 450 ? 180 : 240;
    }

    int phase(long now) {
        if (breakEnd > now) return BROKEN;
        if (guardEnd > now) return PROTECTED;
        return staggerEnd > now ? STAGGER : NORMAL;
    }

    int left(long now) {
        return (int)
                Math.max(
                        0,
                        switch (phase(now)) {
                            case BROKEN -> breakEnd - now;
                            case STAGGER -> staggerEnd - now;
                            case PROTECTED -> guardEnd - now;
                            default -> 0L;
                        });
    }

    boolean canExecute(long now, UUID player) {
        return breakEnd > now
                && !spent
                && (breaker == null || priority(now) == 0 || breaker.equals(player));
    }

    int priority(long now) {
        return breaker == null ? 0 : (int) Math.max(0, breakEnd - DOWN + PRIORITY - now);
    }

    boolean reduce(long now, float amount, UUID player, boolean safe, boolean executing) {
        if (!(amount > 0) || !Float.isFinite(amount)) return false;
        lastCombat = now;
        if (current <= 0 || now < guardEnd) return false;
        float before = current;
        current = Math.max(0, current - amount);
        if (current == 0) {
            breaker = player;
            pending = true;
            if (safe) down(now, executing);
        } else if (safe
                && !executing
                && now >= nextStagger
                && (maximum == 180 && crossed(before, 90)
                        || maximum == 240 && (crossed(before, 160) || crossed(before, 80)))) {
            staggerEnd = now + (maximum == 240 ? 12 : 10);
            nextStagger = now + 20;
        }
        return true;
    }

    private boolean crossed(float old, int n) {
        return old > n && current <= n;
    }

    private void down(long now, boolean executing) {
        pending = false;
        staggerEnd = 0;
        breakEnd = now + DOWN;
        spent = executing;
    }

    // A finisher admitted on the last frame keeps its existing lock, never reopens the window.
    boolean advance(long now, boolean safe, boolean executing) {
        if (pending && safe) {
            down(now, executing);
            return true;
        }
        if (breakEnd != 0 && now >= breakEnd && !executing) {
            guardEnd = (spent ? now : breakEnd) + RECOVER;
            breakEnd = 0;
            current = maximum;
            breaker = null;
            spent = false;
            return true;
        }
        if (staggerEnd != 0 && now >= staggerEnd) {
            staggerEnd = 0;
            return true;
        }
        return false;
    }
}
