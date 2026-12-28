package com.advera.aif.client;

import com.advera.aif.PoiseSnapshot;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Client-thread snapshots. Never advance combat or change health from rendering code. */
public final class PoiseClient {
    // Tracking can start one packet before the spawn; use the UUID to guard recycled network IDs.
    private static final Map<Level, Cache> WORLDS = new WeakHashMap<>();
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");

    private static final class Cache {
        final Map<Integer, View> entries = new HashMap<>();
        long nextSweep;
    }

    static final class View {
        final PoiseSnapshot state;
        final long receipt, since, hitAt, recentAt, descentSince;
        final int from;
        private int reported;

        View(PoiseSnapshot next, View old, long now) {
            state = next;
            receipt = now;
            since =
                    old != null
                                    && old.state.phase() == next.phase()
                                    && (old.controlled(now) && controlled(now)
                                            || next.phase() == PoiseSnapshot.WAITING
                                                    && old.state.hint() == next.hint())
                            ? old.since
                            : now;
            // Retain the approach clock through the first planted frames. A phase packet
            // can arrive between model passes or just before a new execution reservation.
            descentSince =
                    next.phase() == PoiseSnapshot.WAITING && next.hint() == PoiseSnapshot.DESCENDING
                            ? since
                            : old != null && next.phase() == PoiseSnapshot.BROKEN
                                    ? old.descentSince
                                    : -1;
            boolean lost = next.current() < (old == null ? next.maximum() : old.state.current());
            from =
                    lost
                            ? (old == null ? next.maximum() : old.state.current())
                            : old == null ? next.current() : old.from;
            hitAt = lost ? now : old == null ? now - 20 : old.hitAt;
            recentAt =
                    next.recent()
                            ? (lost || old == null || !old.state.recent() ? now : old.recentAt)
                            : old != null && old.state.recent()
                                    ? Math.min(old.recentAt, now - 55)
                                    : now - 60;
            if (AUDIT) {
                if (old != null
                        && old.state.phase() == next.phase()
                        && old.state.current() == next.current()
                        && old.state.executionPlayerId() == next.executionPlayerId()
                        && old.state.spent() == next.spent()) {
                    reported = old.reported;
                } else {
                    audit(1, "receive", now);
                }
            }
        }

        void audit(int flag, String event, long now) {
            if (!AUDIT || (reported & flag) != 0) return;
            reported |= flag;
            LogUtils.getLogger()
                    .info(
                            "[AIF_POISE_CLIENT] {} id={} {}/{} phase={} left={} spent={} executor={} recent={}",
                            event,
                            state.id(),
                            state.current(),
                            state.maximum(),
                            state.phase(),
                            remaining(now),
                            state.spent(),
                            state.executionPlayerId(),
                            state.recent());
        }

        boolean executing(long now) {
            return state.executionPlayerId() >= 0 && now - receipt <= 46;
        }

        boolean controlled(long now) {
            return executing(now)
                    || ((state.phase() == PoiseSnapshot.STAGGER
                                    || state.phase() == PoiseSnapshot.BROKEN
                                    || state.phase() == PoiseSnapshot.WAITING && state.boss() == 0)
                            && remaining(now) > 0);
        }

        long remaining(long now) {
            return Math.max(0, state.ticksLeft() - (now - receipt));
        }

        float recentOpacity(long now, float partial) {
            return Mth.clamp((60 - (now - recentAt) - partial) / 10f, 0, 1);
        }
    }

    private PoiseClient() {}

    /** Receive one clientbound update after it has been handed to the main thread. */
    public static void receive(PoiseSnapshot state) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        Cache cache = WORLDS.computeIfAbsent(level, l -> new Cache());
        long now = level.getGameTime();
        if (cache.nextSweep <= now) {
            cache.entries.values().removeIf(view -> now - view.receipt > 140);
            cache.nextSweep = now + 100;
        }
        View old = cache.entries.get(state.id());
        if (old != null && !old.state.uuid().equals(state.uuid())) old = null;
        if (state.phase() == PoiseSnapshot.CLEAR) {
            if (old != null) cache.entries.remove(state.id());
        } else if (state.maximum() > 0
                && state.current() >= 0
                && state.current() <= state.maximum()
                && (state.phase() <= PoiseSnapshot.PROTECTED
                        || state.phase() == PoiseSnapshot.WAITING)) {
            cache.entries.put(state.id(), new View(state, old, now));
        }
    }

    static View view(LivingEntity entity) {
        Cache cache = WORLDS.get(entity.level());
        if (cache == null) return null;
        View view = cache.entries.get(entity.getId());
        if (view == null || !view.state.uuid().equals(entity.getUUID())) return null;
        long age = entity.level().getGameTime() - view.receipt;
        return age < 0 || age > 140 ? null : view;
    }

    /** Local prediction for disabling actions while the server owns the execution. */
    public static boolean isExecuting(Player player) {
        return executionTarget(player) != null;
    }

    /**
     * Return the living recipient for visual corrections without changing camera or target lock.
     */
    public static LivingEntity executionTarget(Player player) {
        Cache cache = WORLDS.get(player.level());
        if (cache == null || !player.isAlive()) return null;
        long now = player.level().getGameTime();
        for (View view : cache.entries.values()) {
            if (view.state.executionPlayerId() == player.getId() && view.executing(now)) {
                var target = player.level().getEntity(view.state.id());
                if (target instanceof LivingEntity living
                        && living.isAlive()
                        && living.getUUID().equals(view.state.uuid())) return living;
            }
        }
        return null;
    }
}
