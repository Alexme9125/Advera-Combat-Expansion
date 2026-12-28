package com.advera.aif;

import com.advera.aif.Fighters.Move;
import com.advera.aif.Fighters.Spec;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.Mob;

/**
 * The optional mods expose different animation libraries. Resolve symbols once per Java class and
 * spec. Previous samples are always per entity, never global.
 */
final class NativeSignals {
    private static final ClassValue<Map<Spec, Symbols>> CACHE =
            new ClassValue<>() {
                @Override
                protected Map<Spec, Symbols> computeValue(Class<?> type) {
                    return new HashMap<>();
                }
            };
    private final Symbols symbols;
    private int previous;
    private Object lastAnimation;
    private boolean secondaryActive;
    private int nextOrbit;

    private record Symbols(
            Method value,
            Method animation,
            Method friendly,
            Method orbit,
            Map<String, Field> moves) {}

    private static Symbols find(Class<?> type, Spec spec) {
        try {
            Method read =
                    switch (spec.signal) {
                        case "contact", "projectile", "swing", "attackAnim" -> null;
                        default -> type.getMethod(spec.signal);
                    };
            Method animation = null, friendly = null;
            Map<String, Field> moves = new HashMap<>();
            if ("getAnimationTick".equals(spec.signal)) {
                animation = type.getMethod("getAnimation");
                for (Move move : spec.moves)
                    if (move.animation != null) {
                        for (String name : move.animation) {
                            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                                try {
                                    Field f = c.getDeclaredField(name);
                                    if (f.trySetAccessible()) moves.put(name, f);
                                    break;
                                } catch (NoSuchFieldException ignored) {
                                }
                            }
                            if (!moves.containsKey(name))
                                Fighters.LOG.warn("[aif] Missing {}.{}", spec.key(), name);
                        }
                    }
            }
            if ("hasPrey".equals(spec.signal)) friendly = type.getMethod("isFriendly");
            Method orbit =
                    spec.moves.stream().anyMatch(m -> "isSwingingChain".equals(m.secondary))
                            ? type.getMethod("isSwingingChain")
                            : null;
            return new Symbols(read, animation, friendly, orbit, moves);
        } catch (ReflectiveOperationException e) {
            Fighters.LOG.warn("[aif] Cannot observe {} on {}", spec.signal, type.getName(), e);
            return new Symbols(null, null, null, null, Map.of());
        }
    }

    static NativeSignals of(Class<?> type, Spec spec) {
        Map<Spec, Symbols> cache = CACHE.get(type);
        synchronized (cache) {
            return new NativeSignals(cache.computeIfAbsent(spec, s -> find(type, s)));
        }
    }

    private NativeSignals(Symbols symbols) {
        this.symbols = symbols;
    }

    private boolean failed;

    Move poll(Mob mob, Spec spec) {
        return poll(mob, spec, false);
    }

    /** Match the native animation clock including the one tick spent in the EF link. */
    int offset(Move move) {
        int start = symbols.animation != null ? previous + 1 : 1;
        return Math.max(0, Math.min(move.duration() - 1, start));
    }

    Move poll(Mob mob, Spec spec, boolean emitted) {
        if (failed || "contact".equals(spec.signal)) return null;
        try {
            if ("projectile".equals(spec.signal)) {
                boolean swung = mob.swinging && !mob.isUsingItem();
                boolean begin = swung && !secondaryActive;
                secondaryActive = swung;
                if (begin) for (Move m : spec.moves) if ("swing".equals(m.secondary)) return m;
                return null;
            }
            Object raw = symbols.value == null ? mob.swinging : symbols.value.invoke(mob);
            int value = raw instanceof Number n ? n.intValue() : Boolean.TRUE.equals(raw) ? 1 : 0;
            if (symbols.friendly != null && Boolean.TRUE.equals(symbols.friendly.invoke(mob)))
                value = 0;
            if (symbols.orbit != null
                    && value == 0
                    && mob.tickCount >= nextOrbit
                    && mob.getTarget() != null
                    && mob.distanceToSqr(mob.getTarget()) <= 9
                    && Boolean.TRUE.equals(symbols.orbit.invoke(mob))) {
                for (Move move : spec.moves)
                    if ("isSwingingChain".equals(move.secondary)) {
                        nextOrbit = mob.tickCount + move.duration();
                        previous = 0;
                        return move;
                    }
            }
            Object animation = symbols.animation == null ? null : symbols.animation.invoke(mob);
            // Some myrmex attacks emit mobAttack on frame zero. Do not retrigger
            // when the normal poll sees frame one of that very same animation.
            if (emitted && value == 0 && animation != null) value = 1;
            boolean changed =
                    value > 0
                            && (previous <= 0
                                    || animation != lastAnimation
                                    || (symbols.animation != null && value < previous)
                                    || ("getAttackState".equals(spec.signal) && value != previous));
            lastAnimation = animation;
            previous = value;
            if (!changed || (spec.states != null && !Fighters.contains(spec.states, value)))
                return null;
            for (Move move : spec.moves) {
                if (move.projectile || move.secondary != null) continue;
                if (move.states != null && !Fighters.contains(move.states, value)) continue;
                if (move.animation == null) return move;
                for (String name : move.animation) {
                    Field f = symbols.moves.get(name);
                    if (f != null && animation != null && f.get(mob) == animation) return move;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            failed = true;
            Fighters.LOG.warn("[aif] Leaving {} with its original animation", spec.key(), ex);
        }
        return null;
    }
}
