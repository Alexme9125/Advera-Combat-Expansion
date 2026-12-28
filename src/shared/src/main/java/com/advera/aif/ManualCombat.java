package com.advera.aif;

import static com.advera.aif.Manual.*;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.skill.Skill;

/** Transient, server-thread combat state. Only personal deadlines and book progress persist. */
public final class ManualCombat {
    private ManualCombat() {}

    private static final Map<ServerPlayer, State> states = new IdentityHashMap<>();
    private static final Map<Mob, Mark> marks = new WeakHashMap<>();
    private static final Map<Mob, UUID> distant = new WeakHashMap<>();

    private record Mark(UUID shooter, long made) {}

    static final class State {
        long raised = -100,
                release = -100,
                primed = -100,
                knock = -100,
                wind = -100,
                step = -100,
                pressed = -1;
        boolean guarding, blocked, airborne, usedWind, zephyr;
        Vec3 heading, anchor, airborneAt;
        long anchorUntil;
        ItemStack blade;
        ManualProjectiles.Screen screen;
        ManualTravel travel;
        ManualStrike strike;
        Mob beneficiary;
        float bonus;
        boolean basic, finisher, ranged;
        float lastHealth;
        net.minecraft.world.level.Level level;
    }

    static State state(ServerPlayer p) {
        var s = states.computeIfAbsent(p, k -> new State());
        if (s.level != p.level()) {
            if (s.anchor != null) cool(p, ANCHOR, 240);
            states.put(p, s = new State());
            s.level = p.level();
        }
        return s;
    }

    static long now(ServerPlayer p) {
        return p.level().getGameTime();
    }

    static void cool(ServerPlayer p, Manual m, int ticks) {
        ManualRewards.data(p).putLong("until_" + m.key, now(p) + ticks);
    }

    static boolean ready(ServerPlayer p, Manual m) {
        return now(p) >= ManualRewards.data(p).getLong("until_" + m.key);
    }

    static boolean spend(ServerPlayer p, Manual m, int cost) {
        var patch = PoiseWeapon.patch(p);
        return patch != null
                && m.worn(p)
                && patch.consumeForSkill(m.skill(), Skill.Resource.STAMINA, cost);
    }

    static boolean locked(ServerPlayer p) {
        var s = states.get(p);
        return s != null && (s.strike != null || s.travel != null);
    }

    static void press(ServerPlayer p, ManualInput input) {
        if (!input.valid()
                || !p.isAlive()
                || p.isPassenger()
                || p.isSpectator()
                || p.isSleeping()
                || p.isUsingItem()
                || !PoiseWeapon.battle(p)
                || PoiseCombat.held(p)) return;
        var s = state(p);
        long t = now(p);
        if (t == s.pressed) return;
        s.pressed = t;
        var patch = PoiseWeapon.patch(p);
        var actor = patch.getEntityState();
        if (actor.hurt() || actor.knockDown() || s.travel != null) return;
        if (s.strike != null) {
            if (input.key() == ManualInput.ART) s.strike.continueCombo(p);
            return;
        }
        if (input.key() == ManualInput.COUNTER) {
            if (input.forward() == 1
                    && !s.guarding
                    && t - s.release <= 5
                    && t - s.primed <= 12
                    && s.blade == p.getMainHandItem()
                    && ManualTravel.grounded(p)
                    && ready(p, SILVER)
                    && s.primed >= s.raised) {
                s.primed = -100;
                s.strike = ManualStrike.start(p, SILVER);
            }
            return;
        }
        if (!actor.canUseSkill() || patch.isHoldingAny()) return;
        int f = input.forward(), l = input.left();
        var dir =
                Vec3.directionFromRotation(
                        0, p.getYRot() - (float) Math.toDegrees(Math.atan2(l, f)));
        switch (input.key()) {
            case ManualInput.ART -> {
                if (ANCHOR.worn(p)) ManualTravel.anchor(p, s, t);
                else if (CRAB.worn(p) && ready(p, CRAB)) s.strike = ManualStrike.start(p, CRAB);
                else if (TAIL.worn(p) && ready(p, TAIL)) s.strike = ManualStrike.start(p, TAIL);
            }
            case ManualInput.MOVE -> {
                if (CLOSE.worn(p) && ready(p, CLOSE) && f > 0) ManualTravel.close(p, s);
                else if (WIND.worn(p) && ready(p, WIND) && (f != 0 || l != 0))
                    ManualTravel.wind(p, s, t, dir);
            }
            case ManualInput.STEP -> {
                if (COIL.worn(p)
                        && ready(p, COIL)
                        && p.onGround()
                        && !p.isInWater()
                        && !p.onClimbable()) ManualTravel.step(p, s, t, dir);
            }
            default -> {}
        }
    }

    static void raised(ServerPlayer p) {
        var s = state(p);
        s.guarding = true;
        s.raised = now(p);
        s.blocked = false;
        s.primed = -100;
        s.blade = p.getMainHandItem();
    }

    static void guardContact(ServerPlayer p, boolean pass) {
        var s = state(p);
        s.blocked = pass;
        if (!pass) {
            s.primed = -100;
            return;
        }
        if (!s.guarding
                || !SILVER.worn(p)
                || now(p) - s.raised >= 5
                || !ready(p, SILVER)
                || !ManualTravel.grounded(p)) return;
        if (!ManualStrike.supports(p, SILVER)) return;
        s.primed = now(p);
        p.serverLevel()
                .sendParticles(
                        ParticleTypes.END_ROD,
                        p.getX(),
                        p.getEyeY(),
                        p.getZ(),
                        5,
                        .26,
                        .08,
                        .26,
                        0);
    }

    static void released(ServerPlayer p) {
        var s = state(p);
        if (s.guarding) s.release = now(p);
        s.guarding = false;
    }

    static void arc(ServerPlayer p, float yaw) {
        if (!ARC.worn(p)
                || !ready(p, ARC)
                || !p.onGround()
                || Math.abs(Math.sin(Math.toRadians(yaw - p.getYRot()))) < .68) return;
        var blade = p.getMainHandItem();
        if (PoiseWeapon.profile(p, blade) != PoisePower.ENERGY) return;
        state(p).screen = new ManualProjectiles.Screen(p, blade);
        cool(p, ARC, 100);
    }

    /** Track airborne players in the real path of a crab shockwave. */
    public static void quake(Projectile wave) {
        if (!wave.level().isClientSide()) ManualRewards.quake(wave);
    }

    /** A shielded hit or an invulnerable player does not invalidate the challenge. */
    public static void paid(ServerPlayer p, DamageSource source) {
        ManualRewards.damagedByWave(p, source);
    }

    static void incoming(ServerPlayer p, DamageSource src) {
        var s = state(p);
        if (src.getEntity() instanceof Mob m && PoiseTargets.eligible(m, p)) {
            s.knock = now(p);
            s.zephyr =
                    BuiltInRegistries.ENTITY_TYPE
                            .getKey(m.getType())
                            .toString()
                            .equals("aether:zephyr");
            if (s.zephyr) knocked(p);
        } else s.knock = -100;
    }

    /** Called after the native Aether snowball applied its own impulse. */
    public static void zephyr(ServerPlayer p) {
        State s = state(p);
        s.zephyr = true;
        s.knock = now(p);
        knocked(p);
    }

    static void knocked(ServerPlayer p) {
        var s = state(p);
        if (now(p) - s.knock <= 1 && !s.airborne) {
            s.wind = now(p);
            s.airborneAt = p.position();
            s.usedWind = false;
        }
    }

    static void transition(ServerPlayer p) {
        var s = states.get(p);
        if (s != null) {
            if (s.anchor != null) ManualTravel.unset(p, s);
            s.travel = null;
        }
    }

    static void attack(ServerPlayer p) {
        var s = states.get(p);
        if (s != null) {
            s.step = -100;
            s.blocked = true;
            s.primed = -100;
        }
    }

    static void executed(ServerPlayer p, Mob target, String kind) {
        ManualRewards.give(p, CLOSE, target);
        if (p.getUUID().equals(distant.remove(target))) ManualRewards.complete(p, CLOSE);
        if (kind.equals("energy") || ExecutionBeats.quantum(kind))
            ManualRewards.give(p, ARC, target);
    }

    static void reduced(ServerPlayer p, Mob m, PoiseState stats) {
        var s = state(p);
        if (s.finisher || stats.current == 0) ManualRewards.give(p, LISTEN, m);
        if (s.basic
                && stats.current > 0
                && stats.staggerEnd == now(p) + (stats.maximum == 240 ? 12 : 10))
            ManualRewards.complete(p, LISTEN);
        if (stats.current == 0) {
            distant.remove(m);
            marks.remove(m);
            if (s.ranged) ManualRewards.give(p, CLOSE, m);
        }
    }

    private static boolean available(Mob m) {
        if (BossCatalog.enabled(m)) return BossBattle.acceptsMark(m);
        var status = PoiseCombat.state(m);
        return status != null && status.current > 0 && status.guardEnd <= m.level().getGameTime();
    }

    static void ranged(
            ServerPlayer p,
            Mob target,
            Projectile arrow,
            boolean eligible,
            boolean far,
            boolean battle,
            float cost,
            boolean continuous) {
        var s = state(p);
        s.ranged = true;
        float old =
                BossCatalog.enabled(target)
                        ? BossBattle.current(target)
                        : PoiseCombat.state(target) == null
                                ? -1
                                : PoiseCombat.state(target).current;
        try {
            PoiseDamage.spend(target, p, cost, continuous, battle);
        } finally {
            s.ranged = false;
        }
        float after =
                BossCatalog.enabled(target)
                        ? BossBattle.current(target)
                        : PoiseCombat.state(target) == null
                                ? -1
                                : PoiseCombat.state(target).current;
        if (after == 0 && old != 0 && far) distant.put(target, p.getUUID());
        if (!eligible
                || !far
                || !available(target)
                || !battle
                || !WEDGE.worn(p)
                || !PoiseTargets.eligible(target, p)) return;
        Mark last = marks.get(target);
        if (last == null || now(p) - last.made >= 100)
            marks.put(target, new Mark(p.getUUID(), now(p)));
    }

    static void melee(ServerPlayer p, Mob m, float amount, boolean ground, boolean finisher) {
        var s = state(p);
        try {
            s.basic = ground;
            s.finisher = ground && finisher;
            Mark mark = marks.get(m);
            if (ground
                    && mark != null
                    && mark.shooter != null
                    && now(p) - mark.made < 60
                    && available(m)) {
                ServerPlayer shooter = p.getServer().getPlayerList().getPlayer(mark.shooter);
                if (shooter == p || shooter != null && p.isAlliedTo(shooter)) {
                    marks.put(m, new Mark(null, mark.made));
                    s.beneficiary = m;
                    s.bonus = 18;
                    p.serverLevel()
                            .sendParticles(
                                    ParticleTypes.CRIT,
                                    m.getX(),
                                    m.getY(.6),
                                    m.getZ(),
                                    12,
                                    .2,
                                    .2,
                                    .2,
                                    .12);
                }
            }
            PoiseCombat.reduce(m, p, amount);
        } finally {
            s.basic = s.finisher = false;
            s.beneficiary = null;
            s.bonus = 0;
        }
    }

    static float consumeBonus(Mob m, ServerPlayer p) {
        var s = states.get(p);
        if (s == null || s.beneficiary != m) return 0;
        s.beneficiary = null;
        return s.bonus;
    }

    static int withBonus(Mob m, ServerPlayer p, int normal) {
        return Math.max(normal, (int) consumeBonus(m, p));
    }

    static void before(MinecraftServer server) {
        for (var p : server.getPlayerList().getPlayers())
            if (p.isAlive() && states.containsKey(p)) ManualProjectiles.scan(p);
    }

    static void tick(MinecraftServer server) {
        states.keySet().removeIf(p -> p.isRemoved() || !p.isAlive() || !ManualRewards.active(p));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isAlive()) continue;
            ManualRewards.tick(p);
            var s = state(p);
            long t = now(p);
            float health = p.getHealth() + p.getAbsorptionAmount();
            // EF sets hurtTime for a successful guard as well as for a landed hit.
            boolean hit = health < s.lastHealth;
            s.lastHealth = health;
            if (s.primed >= 0
                    && (s.blade != p.getMainHandItem()
                            || !ManualTravel.grounded(p)
                            || !SILVER.worn(p)
                            || t - s.primed > 12)) s.primed = -100;
            if (s.step >= 0 && !ManualTravel.grounded(p)) s.step = -100;
            if (hit) {
                s.blocked = true;
                s.step = -100;
                s.primed = -100;
            }
            if (t - s.wind <= 12 && !p.onGround() && !p.isPassenger()) s.airborne = true;
            if (s.guarding && s.blade != p.getMainHandItem()) {
                s.guarding = false;
                s.blocked = true;
            }
            if (s.zephyr
                    && s.airborne
                    && s.airborneAt != null
                    && p.position().distanceToSqr(s.airborneAt) > 16 * 16) s.zephyr = false;
            if (s.airborne) {
                if (p.isPassenger() || p.isFallFlying() || p.getAbilities().flying)
                    s.zephyr = false;
                if (p.onGround()) {
                    if (s.zephyr && t - s.wind <= 60) ManualRewards.complete(p, WIND);
                    s.airborne = s.zephyr = false;
                    s.wind = -100;
                }
            }
            if (!PoiseWeapon.battle(p)
                    || PoiseCombat.held(p)
                    || p.isPassenger()
                    || p.isSpectator()) {
                if (s.anchor != null) ManualTravel.unset(p, s);
                s.travel = null;
                s.strike = null;
                s.screen = null;
                s.primed = -100;
                s.guarding = false;
                s.blocked = true;
                continue;
            }
            if (s.anchor != null) ManualTravel.tickAnchor(p, s, t);
            if (s.travel != null && s.travel.tick(p, hit)) s.travel = null;
            if (s.strike != null && s.strike.tick(p)) s.strike = null;
            if (s.screen != null && s.screen.tick(p, t)) s.screen = null;
            ManualProjectiles.scan(p);
        }
        marks.entrySet()
                .removeIf(
                        entry -> {
                            Mob m = entry.getKey();
                            Mark mark = entry.getValue();
                            long age = m.level().getGameTime() - mark.made;
                            if (age >= 100 || !m.isAlive()) return true;
                            if (mark.shooter != null && (!available(m) || age >= 60))
                                entry.setValue(new Mark(null, mark.made));
                            else if (mark.shooter != null && age % 4 == 0)
                                ((ServerLevel) m.level())
                                        .sendParticles(
                                                ParticleTypes.END_ROD,
                                                m.getX(),
                                                m.getY(.7),
                                                m.getZ(),
                                                2,
                                                .22,
                                                .14,
                                                .22,
                                                0);
                            return false;
                        });
    }

    static void clear() {
        states.clear();
        marks.clear();
        distant.clear();
        ManualRewards.clear();
        ManualProjectiles.clear();
    }
}
