package com.advera.aif;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/**
 * Server-authored timing for one boss attack. Only starts and interruptions are transmitted. A
 * player entering tracking range mid-attack gets the elapsed time of that same action.
 */
public record BossAction(
        int actor,
        UUID uuid,
        int boss,
        int key,
        int duration,
        int impact,
        int variant,
        float yaw,
        float pitch,
        int age) {
    private record Started(BossAction cue, long start) {
        int elapsed(Mob m) {
            long delta = m.level().getGameTime() - start;
            return delta >= 0 && delta < cue.duration ? (int) delta : -1;
        }
    }

    private static final Map<Mob, Started> RUNNING = new WeakHashMap<>();
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(actor);
        buf.writeUUID(uuid);
        buf.writeVarInt(boss);
        buf.writeVarInt(key);
        buf.writeVarInt(duration);
        buf.writeVarInt(impact);
        buf.writeInt(variant);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeVarInt(age);
    }

    static BossAction read(FriendlyByteBuf buf) {
        return new BossAction(
                buf.readVarInt(),
                buf.readUUID(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readInt(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt());
    }

    /** Validate timing even if the remote end has different attack data. */
    public boolean valid() {
        return boss >= 1
                && boss <= 38
                && key >= 0
                && key <= 255
                && duration > 0
                && duration <= 1200
                && impact >= 0
                && impact <= duration
                && age >= 0
                && age < duration
                && Float.isFinite(yaw)
                && Float.isFinite(pitch);
    }

    private static void send(Mob m, BossAction cue) {
        var level = (ServerLevel) m.level();
        for (var viewer : level.getChunkSource().chunkMap.getPlayers(m.chunkPosition(), false))
            if (viewer.connection != null) PoiseSync.attack(viewer, cue);
    }

    /** Begin a distinct native attack, including a repeated swing with the same key. */
    public static void play(Mob m, int key, int duration, int impact, int variant) {
        if (key <= 0 || !(m.level() instanceof ServerLevel) || !BossBattle.canAnimate(m)) return;
        var cue =
                new BossAction(
                        m.getId(),
                        m.getUUID(),
                        BossCatalog.id(m),
                        key,
                        duration,
                        impact,
                        variant,
                        m.getYRot(),
                        m.getXRot(),
                        0);
        if (!cue.valid()) return;
        RUNNING.put(m, new Started(cue, m.level().getGameTime()));
        send(m, cue);
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_ATTACK] start={} boss={} key={} duration={} impact={} variant={} tick={}",
                    cue.actor,
                    cue.boss,
                    key,
                    duration,
                    impact,
                    variant,
                    m.tickCount);
    }

    /** The current action or zero after expiry, cancellation or removal. */
    public static int key(Mob m) {
        if (m.level().isClientSide()) return 0;
        var state = RUNNING.get(m);
        return state != null && state.elapsed(m) >= 0 ? state.cue.key : 0;
    }

    static int variant(Mob m) {
        var state = RUNNING.get(m);
        return state == null ? 0 : state.cue.variant;
    }

    /** End an action before its natural release, e.g. after a poise break. */
    public static void stop(Mob m) {
        if (m.level().isClientSide()) return;
        var state = RUNNING.remove(m);
        if (state == null || m.isRemoved() || state.elapsed(m) < 0) return;
        var c = state.cue;
        send(m, new BossAction(c.actor, c.uuid, c.boss, 0, 1, 0, 0, 0, 0, 0));
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_ATTACK] cancel={} boss={} key={} tick={}",
                    c.actor,
                    c.boss,
                    c.key,
                    m.tickCount);
    }

    /** Shorten a committed step without replaying the windup on current or late observers. */
    static void reviseVariant(Mob m, int key, int variant) {
        var state = RUNNING.get(m);
        if (state == null || state.cue.key != key || state.cue.variant == variant) return;
        int age = state.elapsed(m);
        if (age < 0) return;
        var c = state.cue;
        var updated =
                new BossAction(
                        c.actor,
                        c.uuid,
                        c.boss,
                        key,
                        c.duration,
                        c.impact,
                        variant,
                        c.yaw,
                        c.pitch,
                        age);
        RUNNING.put(m, new Started(updated, state.start));
        send(m, updated);
    }

    static void track(ServerPlayer p, Mob m) {
        var state = RUNNING.get(m);
        if (state == null || p.connection == null) return;
        int age = state.elapsed(m);
        if (age < 0) return;
        var c = state.cue;
        PoiseSync.attack(
                p,
                new BossAction(
                        c.actor,
                        c.uuid,
                        c.boss,
                        c.key,
                        c.duration,
                        c.impact,
                        c.variant,
                        c.yaw,
                        c.pitch,
                        age));
    }

    static void tick(Mob m, int id) {
        if (!BossBattle.canAnimate(m)) {
            stop(m);
            return;
        }
        var state = RUNNING.get(m);
        if (state != null && state.elapsed(m) < 0) RUNNING.remove(m);
        if (id <= 8) ForestMoves.tick(m, id);
        else if (id <= 11) AetherMoves.tick(m, id);
        else if (id >= 31 && id <= 33) DragonMoves.tick(m, id);
        else HuntMoves.tick(m, id);
    }

    static void clear() {
        RUNNING.clear();
    }
}
