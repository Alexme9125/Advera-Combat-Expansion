package com.advera.aif;

import com.advera.aif.Fighters.Move;
import com.advera.aif.Fighters.Spec;
import java.lang.reflect.Field;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.item.HoeItem;

/**
 * Read-only intent for attacks which emit their actual signal on contact. A countdown or
 * approaching jump can be interrupted. The cue therefore fades to rest without ever lunging.
 */
final class NativeWarning {
    private static final NativeWarning NONE = new NativeWarning(null);
    private final Move move;
    private int nextWarning;
    private boolean airborne;

    private NativeWarning(Move move) {
        this.move = move;
    }

    static NativeWarning forSpec(Spec spec) {
        for (Move move : spec.moves) if (move.prepare != null) return new NativeWarning(move);
        return NONE;
    }

    // Only fixed, known integer fields are observed. Resolve once even on an incompatible build.
    private static final ClassValue<Field> COUNTDOWN =
            new ClassValue<>() {
                @Override
                protected Field computeValue(Class<?> type) {
                    String[] names =
                            switch (type.getSimpleName()) {
                                case "Royal_DraugrAttackGoal" ->
                                        new String[] {"ticksUntilNextAttack"};
                                case "EntityDreadLich", "DreadLichEntity" ->
                                        new String[] {"fireCooldown"};
                                default ->
                                        type == RangedAttackGoal.class
                                                ? new String[] {"attackTime", "f_25760_"}
                                                : new String[0];
                            };
                    for (String name : names) {
                        try {
                            Field field = type.getDeclaredField(name);
                            if (field.getType() == int.class && field.trySetAccessible())
                                return field;
                        } catch (ReflectiveOperationException | RuntimeException ignored) {
                            // Missing signal leaves contact or projectile as the only trigger.
                        }
                    }
                    return null;
                }
            };

    private static int ticks(Object owner) {
        Field counter = COUNTDOWN.get(owner.getClass());
        if (counter == null) return -1;
        try {
            return counter.getInt(owner);
        } catch (IllegalAccessException ignored) {
            return -1;
        }
    }

    Move poll(Mob mob) {
        if (move == null) return null;
        if (mob.onGround()) airborne = false;
        if (mob.tickCount < nextWarning) return null;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || !mob.canAttack(target)) return null;
        boolean ready =
                switch (move.name) {
                    case "masonry_bounce" -> approaching(mob, target);
                    case "targe_riposte", "thorn_release", "skull_recoil" -> windingUp(mob, target);
                    default -> false;
                };
        if (!ready || !mob.hasLineOfSight(target)) return null;
        nextWarning = mob.tickCount + 10;
        if (move.name.equals("masonry_bounce")) airborne = true;
        return move;
    }

    private boolean approaching(Mob mob, LivingEntity target) {
        if (airborne || mob.onGround()) return false;
        var velocity = mob.getDeltaMovement();
        var delta = target.position().subtract(mob.position());
        double radius = (mob.getBbWidth() + target.getBbWidth()) * .5;
        if (Math.abs(delta.y) > Math.max(target.getBbHeight(), mob.getBbHeight()) + .8
                || delta.horizontalDistance() <= radius) return false;
        // An actual leap headed into contact, never proximity to a stationary slime.
        return (velocity.x * delta.x + velocity.z * delta.z) > 0
                && delta.subtract(velocity.scale(5)).horizontalDistance() < radius + .32;
    }

    private boolean windingUp(Mob mob, LivingEntity target) {
        for (var wrapped : mob.goalSelector.getAvailableGoals()) {
            if (!wrapped.isRunning()) continue;
            Goal goal = wrapped.getGoal();
            String name = goal.getClass().getSimpleName();
            if (move.name.equals("thorn_release")) {
                if (goal.getClass() != RangedAttackGoal.class
                        || !(mob.getMainHandItem().getItem() instanceof HoeItem)
                        || mob.distanceToSqr(target) > 25) continue;
            } else if (move.name.equals("targe_riposte")) {
                if (!name.equals("Royal_DraugrAttackGoal")
                        || mob.distanceToSqr(target)
                                > Math.pow(2.25 * mob.getBbWidth() + .55, 2) + target.getBbWidth())
                    continue;
            } else if (!name.equals("DreadLichAIStrife") && !name.equals("DreadLichAIStrifeGoal")) {
                continue;
            }
            int left = ticks(move.projectile ? mob : goal);
            if (left >= 1 && left <= 6) return true;
        }
        return false;
    }
}
