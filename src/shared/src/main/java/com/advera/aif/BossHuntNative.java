package com.advera.aif;

import static com.advera.aif.BossAccess.*;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/** Optional native data used only by the encounters which own it. */
final class BossHuntNative {
    private BossHuntNative() {}

    static void resetScare(Mob mob) {
        if (get(mob, "getAnimation") != get(mob, "ANIMATION_SCARE")) return;
        try {
            mob.getClass().getMethod("setAnimationTick", int.class).invoke(mob, 0);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    private static Object config(Mob mob, String section, String field) {
        try {
            var type =
                    Class.forName(
                            "com.github.L_Ender.cataclysm.config.CMCommonConfig$" + section,
                            false,
                            mob.getClass().getClassLoader());
            return get(type, field);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    static int magazine(Mob mob) {
        return config(mob, "NetheriteMonstrosity", "Lavabombmagazine") instanceof Number n
                ? n.intValue()
                : 3;
    }

    static boolean waterShield(Mob mob) {
        return !mob.isUnderWater()
                && Boolean.TRUE.equals(config(mob, "Leviathan", "ImmuneOutofWater"));
    }

    static void stop(Mob mob, String method) {
        if (!method.startsWith("set")) return;
        try {
            mob.getClass().getMethod(method, boolean.class).invoke(mob, false);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Optional native flag missing on this version. Core still handles physical descent.
        }
    }

    static boolean frozen(ServerPlayer player) {
        if (player == null) return false;
        for (var effect : player.getActiveEffects()) {
            Object type = effect.getEffect();
            Object value = get(type, "value");
            if ((value == null ? type : value)
                    .getClass()
                    .getSimpleName()
                    .equals("FrozenStatusEffect")) return true;
        }
        try {
            Class<?> type =
                    Class.forName(
                            "com.github.alexthe666.iceandfire.entity.props.EntityDataProvider",
                            false,
                            player.getClass().getClassLoader());
            Object lazy = type.getMethod("getCapability", Entity.class).invoke(null, player);
            if (get(lazy, "resolve") instanceof Optional<?> result)
                return bool(get(result.orElse(null), "frozenData"), "isFrozen");
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Community Edition exposes freezing as a mob effect instead.
        }
        return false;
    }
}
