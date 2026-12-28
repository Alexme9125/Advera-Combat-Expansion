package com.advera.aif;

import static com.advera.aif.Manual.*;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * Book entitlements survive death, full inventories and relogging. Challenge credit is personal.
 */
final class ManualRewards {
    private static final String DATA = "aif_manuals";
    private static final Map<Mob, Party> parties = new WeakHashMap<>();
    private static final Map<Mob, Map<UUID, EnumSet<Manual>>> receipts = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> sent = new WeakHashMap<>();

    private static final class Party {
        final Map<UUID, Boolean> members = new HashMap<>();
        final Set<UUID> fallen = new HashSet<>();
        boolean awarded;
        final Map<Long, Series> series = new HashMap<>();
    }

    // A crab emits a ring of projectiles per beat. Count distinct rings, never individual rays.
    private static final Map<Projectile, Ripple> waves = new WeakHashMap<>();

    private record Ripple(Series series, int bit) {}

    private static final class Series {
        int launched;
        final Map<UUID, Integer> avoided = new HashMap<>();
        final Set<UUID> damaged = new HashSet<>();

        boolean completed(UUID player) {
            return launched == 7
                    && !damaged.contains(player)
                    && Integer.bitCount(avoided.getOrDefault(player, 0)) >= 2;
        }
    }

    private ManualRewards() {}

    static CompoundTag data(Player p) {
        var tag = p.getPersistentData();
        if (!tag.contains(DATA)) tag.put(DATA, new CompoundTag());
        return tag.getCompound(DATA);
    }

    static void clone(Player from, ServerPlayer to) {
        to.getPersistentData().put(DATA, data(from).copy());
        sent.remove(to);
    }

    static void fallen(ServerPlayer p) {
        for (Party party : parties.values())
            if (party.members.containsKey(p.getUUID())) party.fallen.add(p.getUUID());
    }

    static boolean active(ServerPlayer p) {
        return !p.isSpectator()
                && p.getServer() != null
                && p.getServer().getPlayerList().getPlayer(p.getUUID()) == p;
    }

    static void give(ServerPlayer p, Manual type, Mob target) {
        if (!active(p)) return;
        var patch = PoiseWeapon.patch(p);
        if (patch == null || ManualPlatform.learned(patch, type.skill())) return;
        var tag = data(p);
        int bit = 1 << type.ordinal();
        if ((tag.getInt("pending") & bit) != 0) return;
        if ((tag.getInt("issued") & bit) != 0 && hasCopy(p, type)) return;
        if (!receipts.computeIfAbsent(target, k -> new HashMap<>())
                .computeIfAbsent(p.getUUID(), k -> EnumSet.noneOf(Manual.class))
                .add(type)) return;
        tag.putInt("pending", tag.getInt("pending") | bit);
        deliver(p);
    }

    private static boolean hasCopy(ServerPlayer p, Manual type) {
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (ManualPlatform.contains(stack) == type && ManualPlatform.owned(stack, p.getUUID()))
                return true;
        }
        return false;
    }

    static void tick(ServerPlayer p) {
        int completed = data(p).getInt("completed");
        if (!Objects.equals(sent.get(p), completed)) {
            PoiseSync.progress(p, completed);
            sent.put(p, completed);
        }
        if (p.tickCount % 10 == 0) deliver(p);
    }

    private static void deliver(ServerPlayer p) {
        var tag = data(p);
        int pending = tag.getInt("pending");
        if (pending == 0 || !p.isAlive()) return;
        var patch = PoiseWeapon.patch(p);
        if (patch == null) return;
        for (Manual m : values()) {
            int bit = 1 << m.ordinal();
            if ((pending & bit) == 0) continue;
            if (!ManualPlatform.learned(patch, m.skill())) {
                int slot = p.getInventory().getFreeSlot();
                if (slot < 0) return;
                int issued = tag.getInt("issued");
                var book = ManualPlatform.book(m, (issued & bit) == 0 ? null : p);
                p.getInventory().setItem(slot, book);
                p.getInventory().setChanged();
                tag.putInt("issued", issued | bit);
                p.sendSystemMessage(
                        Component.translatable(
                                "message.aif.manual",
                                Component.translatable(m.skill().getTranslationKey())));
            }
            pending &= ~bit;
            tag.putInt("pending", pending);
        }
    }

    static void complete(ServerPlayer p, Manual m) {
        var tag = data(p);
        int done = tag.getInt("completed");
        if ((done & (1 << m.ordinal())) != 0) return;
        tag.putInt("completed", done | (1 << m.ordinal()));
        p.sendSystemMessage(
                Component.translatable(
                        "message.aif.challenge",
                        Component.translatable(m.skill().getTranslationKey())));
    }

    static Manual prize(Mob m) {
        int id = BossCatalog.id(m);
        if (id == 0 || BossCatalog.friendly(m, id) || BossCatalog.juvenile(m, id)) return null;
        return switch (id) {
            case 1 -> COIL;
            case 2 -> MIRROR;
            case 10 -> SILVER;
            case 19 -> ANCHOR;
            case 23 -> CRAB;
            case 31, 32, 33 -> TAIL;
            case 34 -> WEDGE;
            default -> null;
        };
    }

    static void participate(Mob m, ServerPlayer p) {
        if (p == null || prize(m) == null || !active(p) || m.isAlliedTo(p)) return;
        parties.computeIfAbsent(m, k -> new Party()).members.putIfAbsent(p.getUUID(), false);
    }

    static void feat(Mob m, ServerPlayer p) {
        if (p == null || !active(p) || prize(m) == null) return;
        parties.computeIfAbsent(m, k -> new Party()).members.put(p.getUUID(), true);
    }

    static void launchQuake(Mob crab, Projectile shot, int frame) {
        int bit =
                switch (frame) {
                    case 16 -> 1;
                    case 36 -> 2;
                    case 56 -> 4;
                    default -> 0;
                };
        if (bit == 0) return;
        var party = parties.computeIfAbsent(crab, m -> new Party());
        long start = crab.level().getGameTime() - frame;
        party.series
                .entrySet()
                .removeIf(
                        e -> {
                            if (start - e.getKey() < 120) return false;
                            var old = e.getValue();
                            for (UUID uuid : old.avoided.keySet())
                                if (old.completed(uuid)) party.members.put(uuid, true);
                            return true;
                        });
        var series = party.series.computeIfAbsent(start, k -> new Series());
        series.launched |= bit;
        waves.put(shot, new Ripple(series, bit));
    }

    static void quake(Projectile shot) {
        var wave = waves.get(shot);
        if (wave == null || shot.tickCount % 5 != 0) return;
        var reach = shot.getBoundingBox().inflate(.5);
        for (ServerPlayer p : ((ServerLevel) shot.level()).players()) {
            if (p.onGround()
                    || !active(p)
                    || p.isPassenger()
                    || p.getAbilities().flying
                    || p.isFallFlying()
                    || p.isInWater()) continue;
            var feet = p.getBoundingBox();
            if (feet.minY <= shot.getY()
                    || feet.minY - shot.getY() > 1.5
                    || !feet.move(0, shot.getY() - feet.minY, 0).intersects(reach)) continue;
            wave.series.avoided.merge(p.getUUID(), wave.bit, (a, b) -> a | b);
        }
    }

    static void damagedByWave(ServerPlayer p, DamageSource source) {
        if (source.getDirectEntity() instanceof Projectile q) {
            var wave = waves.get(q);
            if (wave != null) wave.series.damaged.add(p.getUUID());
        }
    }

    static void death(Mob m, DamageSource src) {
        ServerPlayer killer = src.getEntity() instanceof ServerPlayer p ? p : null;
        if (killer != null
                && BuiltInRegistries.ENTITY_TYPE
                        .getKey(m.getType())
                        .toString()
                        .equals("aether:zephyr")) give(killer, WIND, m);
        Manual type = prize(m);
        if (type == null) return;
        participate(m, killer);
        Party party = parties.get(m);
        if (party == null || party.awarded) return;
        party.awarded = true;
        for (var entry : party.members.entrySet()) {
            var p = m.getServer().getPlayerList().getPlayer(entry.getKey());
            if (p == null || !active(p)) continue;
            if (!party.fallen.contains(entry.getKey())
                    && (p.level() != m.level() || p.distanceToSqr(m) > 128 * 128)) continue;
            give(p, type, m);
            if (entry.getValue()
                    || type == CRAB
                            && party.series.values().stream()
                                    .anyMatch(s -> s.completed(p.getUUID()))) complete(p, type);
        }
    }

    static void clear(Mob mob) {
        parties.remove(mob);
        receipts.remove(mob);
    }

    static void clear() {
        waves.clear();
        parties.clear();
        receipts.clear();
        sent.clear();
    }
}
