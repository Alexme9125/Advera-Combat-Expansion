package com.advera.aif;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Per-mob bridge to the original game's encounter. All calls are server-only. */
public interface BossAdapter {
    /** Observe native states each tick, including while held. Call bonus for native events. */
    default void tick(Mob m, ServerPlayer last) {}

    /** True if legitimately fighting or in an active dungeon. Prevents timeout after 200 ticks. */
    default boolean active(Mob m) {
        return false;
    }

    /** True when a disabled, unstarted, friendly or reset encounter must be discarded. */
    default boolean reset(Mob m) {
        return false;
    }

    /**
     * Modify regular loss for active windows, parts, immunity. Null source for parry or indirect
     * bonus. May also call bonus.
     */
    default float hit(Mob m, ServerPlayer player, DamageSource source, float base) {
        return base;
    }

    /**
     * Extra, unscaled parry points. Negative means suppress generic parry, e.g. a real Naga stun.
     */
    default float parry(Mob m, ServerPlayer player) {
        return 0;
    }

    /**
     * Current phase ordinal, change triggers 1 point rule on coincident break. Do not include
     * routine attacks.
     */
    default int phase(Mob m) {
        return 0;
    }

    /** True during a mandatory phase transition. */
    default boolean transition(Mob m) {
        return false;
    }

    /** True while the current action must finish before hit reactions can play. */
    default boolean busy(Mob m) {
        return false;
    }

    /** Original control remaining in ticks, if any. */
    default int nativeStun(Mob m) {
        return 0;
    }

    /**
     * A forced landing may suppress flight here. Core also moves down until floor or shallow hover.
     */
    default void land(Mob m) {}

    /** Current living weak part, if one exists, otherwise null. */
    default Entity part(Mob m, ServerPlayer player) {
        return null;
    }

    /** Desired contact in world coordinates; null uses core body/face. */
    default Vec3 point(Mob m, ServerPlayer player) {
        return null;
    }

    /** Special preflight, e.g. hydra protection. */
    default boolean canExecute(Mob m, ServerPlayer player, String weapon) {
        return true;
    }

    /** Native opening actions when the core opens an actual execution window. */
    default void broken(Mob m, ServerPlayer breaker) {}

    /** True replaces the body reaction with an isolated part stagger. */
    default boolean stagger(Mob m, int ticks) {
        return false;
    }

    /** End of current break. */
    default void recover(Mob m) {}

    /**
     * Repeating HUD hint: 1 active parry windup, 2 parry, 3 opening, 4 cauterize, 5 protected, 6
     * shields.
     */
    default int hint(Mob m) {
        return 0;
    }

    /** Lich only, current shield count, 0 when exposed. */
    default int shields(Mob m) {
        return 0;
    }

    /** Lich only, max shield count. */
    default int layers(Mob m) {
        return 6;
    }
}
