package com.advera.aif.client;

import com.advera.aif.BossMotionStyle;
import com.advera.aif.PoiseSnapshot;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;

/** Keep just the last visible pose across late reservations, stagger breaks and releases. */
final class ExecutionRecovery {
    private static final Map<LivingEntity, Track> TRACKS = new WeakHashMap<>();

    record Blend(PoiseSnapshot state, float age, float weight, boolean releasing) {}

    private static final class Track {
        final RecoveryCurve curve = new RecoveryCurve();
        PoiseSnapshot state;
        long since;
    }

    private ExecutionRecovery() {}

    static void clear(LivingEntity entity) {
        TRACKS.remove(entity);
    }

    static Blend sample(LivingEntity entity, PoiseClient.View view, float partial, int rise) {
        long now = entity.level().getGameTime();
        if (!entity.isAlive() || entity.isRemoved()) {
            clear(entity);
            return null;
        }
        boolean active = view != null && view.controlled(now);
        var track = TRACKS.get(entity);
        if (active) {
            if (track == null) {
                track = new Track();
                TRACKS.put(entity, track);
            }
            track.state = view.state;
            track.since = view.since;
        } else if (track == null) return null;
        var state = track.state;
        boolean boss = state.boss() != 0;
        boolean stumble = state.phase() == PoiseSnapshot.STAGGER && state.executionPlayerId() < 0;
        boolean descending = !boss && state.phase() == PoiseSnapshot.WAITING;
        boolean claimed = active && view.executing(now);
        float age = Math.max(0, now - track.since + partial);
        float remaining = active ? Math.max(0, view.remaining(now) - partial) : 0;
        float enter = descending ? 4 : stumble ? 2.2f : 5;
        float lean = descending ? .54f : stumble ? .49f : 1;
        if (boss) {
            var style = BossMotionStyle.of(state.boss());
            boolean swimming = style != null && style.roll != 0 && entity.isInWater();
            enter = stumble ? 2.4f : swimming ? 12 : 7;
            if (stumble) lean = state.current() <= state.maximum() * .345f ? .77f : .55f;
        }
        float weight =
                track.curve.sample(
                        now + (double) partial,
                        active ? (descending ? 3 : stumble ? 1 : 2) : 0,
                        claimed,
                        age,
                        remaining,
                        enter,
                        stumble ? (boss ? 3 : 5) : rise,
                        lean);
        if (!active && weight < .001f) {
            clear(entity);
            return null;
        }
        return new Blend(state, age, weight, !active);
    }
}
