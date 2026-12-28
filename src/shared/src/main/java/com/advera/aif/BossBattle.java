package com.advera.aif;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * Server ownership of boss encounters, including multipart targets and a shared knight formation.
 */
public final class BossBattle {
    private static final String KEY = "aif:encounter";
    private static final Map<Mob, BossBattle> ALL = new IdentityHashMap<>();
    private static final Map<Mob, BossAdapter> HOOKS = new IdentityHashMap<>();
    private static final Set<BossBattle> FIGHTS =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");
    private static DamageSource hitting;
    private static boolean lastSwing;
    private final int id;
    private final Set<Mob> members = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<UUID, Long> roster = new HashMap<>();
    private BossRound round;
    private Mob primary, recipient;
    private UUID last, restoredTarget;
    private int phase, hint = -1, shield = -1;
    private long sent = -100, nativeEnd;
    private boolean transition, dirty = true, started, grounding;
    private Vec3 anchor;
    private Entity part;
    private Execution execution;
    private float yaw, turnFrom, turnDelta;
    private long turningAt = -1;
    private int approach;
    private BreakFall fall, coast;

    private void resetApproach() {
        grounding = false;
        approach = 0;
        turningAt = -1;
        coast = fall = null;
    }

    private void approaching(int mode) {
        if (approach != mode) dirty = true;
        approach = mode;
        grounding = true;
    }

    private BossBattle(Mob m) {
        id = BossCatalog.id(m);
        primary = m;
        bind(m);
    }

    private static long time(Entity m) {
        return m.level().getGameTime();
    }

    private void bind(Mob mob) {
        if (mob.isAlive() && !mob.isRemoved() && !ALL.containsKey(mob)) {
            members.add(mob);
            ALL.put(mob, this);
        }
    }

    /** Get the native observer without forcing an encounter to start. */
    public static BossAdapter adapter(Mob m) {
        return HOOKS.get(m);
    }

    private static BossAdapter ensure(Mob m) {
        return HOOKS.computeIfAbsent(
                m, key -> BossCatalog.id(key) <= 11 ? new BossRealm() : new BossHunt());
    }

    static void join(Mob m) {
        if (!BossCatalog.enabled(m)
                || BossCatalog.friendly(m, BossCatalog.id(m))
                || PoiseTargets.excluded(m)) return;
        ensure(m);
        var data = m.getPersistentData();
        if (!data.contains(KEY)) return;
        CompoundTag tag = data.getCompound(KEY);
        long now = time(m);
        int players = tag.getInt("players");
        if (players < 1 || players > 10000 || tag.getInt("id") != BossCatalog.id(m)) {
            data.remove(KEY);
            return;
        }
        BossBattle b = new BossBattle(m);
        var p = BossCatalog.profile(m, b.id);
        BossRound r = new BossRound(p, players, now);
        r.current = Math.min(1, Math.max(0, tag.getDouble("ratio"))) * r.maximum;
        if (!Double.isFinite(r.current)) r.current = r.maximum;
        r.requiresNewHit = tag.getBoolean("fresh");
        r.guardUntil = Math.min(now + 20, tag.getLong("guard"));
        if (r.current == 0) {
            r.zeroAt = now;
            long end = tag.getLong("end");
            if (end > now) {
                r.downUntil = Math.min(now + p.ticks(), end);
                r.downSince = r.downUntil - p.ticks();
                r.spent = tag.getBoolean("spent");
                if (tag.hasUUID("breaker")) r.breaker = tag.getUUID("breaker");
                b.recipient = m;
                b.yaw = m.getYRot();
            } else if (end != 0) {
                r.current = r.maximum;
                r.zeroAt = -1;
                r.guardUntil = now + 20;
            }
        }
        b.round = r;
        b.phase = tag.getInt("phase");
        b.restoredTarget = tag.hasUUID("target") ? tag.getUUID("target") : null;
        b.started = false;
        FIGHTS.add(b);
    }

    private void persist() {
        var r = round;
        if (r == null) return;
        for (Mob m : members) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("id", id);
            tag.putInt("players", (5 * r.maximum / r.profile.base() - 2) / 3);
            tag.putDouble("ratio", r.current / r.maximum);
            tag.putBoolean("fresh", r.requiresNewHit);
            tag.putInt("phase", phase);
            tag.putLong("end", r.downUntil);
            tag.putLong("guard", r.guardUntil);
            tag.putBoolean("spent", r.spent);
            if (r.breaker != null) tag.putUUID("breaker", r.breaker);
            if (recipient != null) tag.putUUID("target", recipient.getUUID());
            m.getPersistentData().put(KEY, tag);
        }
    }

    private void gather() {
        if (id != 5) return;
        for (Mob sibling : BossRealm.knights(primary)) {
            if (!sibling.isAlive() || sibling.isRemoved() || members.contains(sibling)) continue;
            BossBattle other = ALL.get(sibling);
            if (other != null && other != this) {
                if (other.execution != null) continue;
                for (var e : other.roster.entrySet())
                    roster.merge(e.getKey(), e.getValue(), Math::max);
                for (Mob m : other.members) {
                    ALL.put(m, this);
                    members.add(m);
                }
                FIGHTS.remove(other);
            } else bind(sibling);
            ensure(sibling);
        }
    }

    private ServerPlayer resolve(UUID key) {
        if (key == null || !(primary.level() instanceof ServerLevel level)) return null;
        if (level.getPlayerByUUID(key) instanceof ServerPlayer p
                && p.isAlive()
                && !p.isSpectator()
                && !p.isRemoved()
                && p.distanceToSqr(primary) < 96 * 96
                && !p.isAlliedTo(primary)) return p;
        return null;
    }

    private void count(Entity entity, long now) {
        if (entity instanceof ServerPlayer p
                && !p.isSpectator()
                && p.isAlive()
                && p.distanceToSqr(primary) < 96 * 96) roster.put(p.getUUID(), now);
    }

    private void newRound(long now, boolean recovered) {
        gather();
        for (Mob m : members) {
            count(m.getTarget(), now);
            if (m.tickCount - m.getLastHurtByMobTimestamp() <= 200)
                count(m.getLastHurtByMob(), now);
            var room =
                    id >= 9 && id <= 11
                            ? BossAccess.get(BossAccess.get(m, "getDungeon"), "roomBounds")
                            : null;
            if (room instanceof AABB box)
                for (ServerPlayer actor : ((ServerLevel) m.level()).players())
                    if (box.contains(actor.position()) && !actor.isCreative()) count(actor, now);
            for (ServerPlayer p : ((ServerLevel) m.level()).players()) {
                if ((p.getLastHurtMob() == m && p.tickCount - p.getLastHurtMobTimestamp() <= 200)
                        || (p.getLastHurtByMob() == m
                                && p.tickCount - p.getLastHurtByMobTimestamp() <= 200))
                    count(p, now);
            }
        }
        roster.entrySet().removeIf(e -> now - e.getValue() > 240 || resolve(e.getKey()) == null);
        round = new BossRound(BossCatalog.profile(primary, id), Math.max(1, roster.size()), now);
        phase = ensure(primary).phase(primary);
        if (recovered) round.guardUntil = now + 20;
        anchor = null;
        part = null;
        recipient = null;
        dirty = true;
        resetApproach();
        nativeEnd = 0;
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_BOSS] round={} target={} max={} party={} recover={}",
                    id,
                    primary.getId(),
                    round.maximum,
                    Math.max(1, roster.size()),
                    recovered);
    }

    /** Register only real actions, never mere proximity. */
    public static void watch(Mob m, ServerPlayer p) {
        if (m == null
                || m.level().isClientSide()
                || m.isRemoved()
                || !m.isAlive()
                || !BossCatalog.enabled(m)
                || PoiseTargets.excluded(m)) return;
        if (p != null && !PoiseTargets.eligible(m, p)) return;
        BossBattle b = ALL.get(m);
        if (b == null) {
            if (BossCatalog.id(m) == 5)
                for (Mob k : BossRealm.knights(m))
                    if (ALL.get(k) != null) {
                        b = ALL.get(k);
                        b.bind(m);
                        break;
                    }
            if (b == null) b = new BossBattle(m);
            FIGHTS.add(b);
        }
        long now = time(m);
        if (p != null) {
            ManualRewards.participate(m, p);
            b.count(p, now);
            b.last = p.getUUID();
        }
        if (b.round == null) b.newRound(now, false);
        b.round.lastCombat = now;
    }

    /** Record a teammate's actual aid, including an applied beneficial effect. */
    public static void support(ServerPlayer from, ServerPlayer to) {
        if (from == to || from.level() != to.level() || from.isSpectator()) return;
        for (BossBattle b : FIGHTS)
            if (b.roster.containsKey(to.getUUID())
                    && b.primary.level() == to.level()
                    && time(to) - b.roster.get(to.getUUID()) < 200) b.count(from, time(to));
    }

    public static boolean active(Mob m) {
        return ALL.containsKey(m);
    }

    public static float current(Mob m) {
        var b = ALL.get(m);
        return b == null || b.round == null ? -1 : (float) b.round.current;
    }

    public static float ratio(Mob m) {
        var b = ALL.get(m);
        return b == null || b.round == null ? 1 : (float) (b.round.current / b.round.maximum);
    }

    public static boolean open(Mob m) {
        var b = ALL.get(m);
        return b != null && b.recipient == m && b.round != null && b.round.down(time(m));
    }

    public static ServerPlayer performer(Mob m) {
        var b = ALL.get(m);
        return b != null && b.execution != null && b.execution.target == m
                ? b.execution.player
                : null;
    }

    public static boolean striking(Mob m) {
        var b = ALL.get(m);
        return b != null && b.execution != null && b.execution.striking && b.execution.target == m;
    }

    public static boolean finisher() {
        return lastSwing;
    }

    public static float limit(Mob mob, float cap) {
        var b = ALL.get(mob);
        if (!striking(mob) || cap == Float.MAX_VALUE) return cap;
        return (float)
                Math.min(Float.MAX_VALUE, (double) cap * 2.5 / b.execution.beats.multiplier());
    }

    static boolean held(Mob m) {
        var b = ALL.get(m);
        return b != null
                && b.recipient == m
                && b.round != null
                && (b.execution != null
                        || b.round.down(time(m))
                        || b.round.stumbleUntil > time(m)
                        || b.grounding);
    }

    static boolean canAnimate(Mob m) {
        var b = ALL.get(m);
        return b != null
                && b.round != null
                && !b.transition
                && (!b.round.pending() || b.round.openedAt < 0 && ensure(m).busy(m))
                && (b.round.downUntil == 0 || b.id == 5 && m != b.recipient)
                && !held(m)
                && !m.isRemoved()
                && m.isAlive()
                && !BossCatalog.friendly(m, b.id)
                && BossCatalog.enabled(m);
    }

    static void hitSource(Mob m, DamageSource src) {
        var old = hitting;
        boolean fin = lastSwing;
        try {
            hitting = src;
            lastSwing = false;
            PoiseHits.hit(m, src);
        } finally {
            hitting = old;
            lastSwing = fin;
        }
    }

    static void finalSwing(boolean fin) {
        lastSwing = fin;
    }

    static float parry(Mob m, ServerPlayer player) {
        if (!BossCatalog.enabled(m)) return 36;
        watch(m, player);
        if (!active(m)) return 0;
        float extra = ensure(m).parry(m, player);
        return extra < 0 ? 0 : 36 + extra;
    }

    static void reduce(Mob m, ServerPlayer p, float value) {
        watch(m, p);
        BossBattle b = ALL.get(m);
        if (b == null || b.id == 11 || b.execution != null || b.round == null) return;
        BossAdapter nativeBoss = ensure(m);
        if (nativeBoss.reset(m)
                || b.round.downUntil > 0
                || nativeBoss.transition(m) && b.transition
                || b.id == 2 && nativeBoss.shields(m) > 0) return;
        boolean fresh =
                hitting != null && hitting.getDirectEntity() == p && hitting.getEntity() == p;
        if (b.round.requiresNewHit && !fresh) return;
        float amount = nativeBoss.hit(m, p, hitting, value);
        if (amount > 0) amount += ManualCombat.consumeBonus(m, p);
        b.apply(m, p, amount, 0, fresh);
    }

    /** A native status change, never an independent damage request. */
    public static void bonus(Mob m, ServerPlayer p, float fraction, float points) {
        watch(m, p);
        BossBattle b = ALL.get(m);
        if (b == null || b.execution != null || b.round == null || b.transition) return;
        if (p != null && !PoiseTargets.eligible(m, p)) return;
        if (p != null && !PoiseWeapon.battle(p)) points *= .5f;
        b.apply(m, p, points, fraction, false);
    }

    private void apply(Mob m, ServerPlayer p, double value, double fraction, boolean fresh) {
        if (round.lose(time(m), p == null ? null : p.getUUID(), value, fraction, fresh)) {
            if (round.pending() || round.queued > 0) recipient = m;
            dirty = true;
            persist();
            if (AUDIT)
                Fighters.LOG.info(
                        "[AIF_BOSS] loss={} value={} bonus={} left={} max={}",
                        m.getId(),
                        value,
                        fraction,
                        round.current,
                        round.maximum);
        }
    }

    private boolean needsLanding(Mob m) {
        if (PoiseTargets.aquatic(m, id) || m.onGround()) return false;
        return switch (id) {
            case 5, 6, 8, 9, 10, 11, 15, 18, 19, 31, 32, 33 -> true;
            default -> false;
        };
    }

    private boolean lower(Mob m, long now) {
        if (id == 4) {
            ensure(m).land(m);
            if (!((BossRealm) ensure(m)).headReady()) {
                approaching(PoiseSnapshot.LOWER_HEAD);
                return false;
            }
        }
        if (!needsLanding(m)) return true;
        if (fall == null) fall = new BreakFall(m);
        ensure(m).land(m);
        if (m.getY() <= m.level().getMinBuildHeight() + 1) return false;
        double y = m.getY();
        if (fall.land(m, id)) return true;
        approaching(PoiseSnapshot.DESCENDING);
        // Count obstruction time only. A long, unobstructed descent must not eat the opening.
        if (!fall.stalled() && m.getY() < y - .01) round.openedAt = now;
        return false;
    }

    private boolean exposesBack(Mob m) {
        return id == 14 && !BossAccess.bool(m, "getIsShieldBreak")
                || id == 35
                || id == 21 && ensure(m).shields(m) > 0;
    }

    private Vec3 shoulder(Mob m, float heading) {
        return m.position()
                .add(0, Math.min(1.36, m.getBbHeight() * .52), 0)
                .add(Vec3.directionFromRotation(0, heading).scale(-m.getBbWidth() * .43));
    }

    private void face(Mob m, float heading) {
        m.setYRot(heading);
        m.setYBodyRot(heading);
        m.setYHeadRot(heading);
    }

    // Choose a reachable shoulder before committing the feet. Never chase a circling player.
    private boolean turn(Mob m, ServerPlayer breaker, long now) {
        if (turningAt < 0) {
            float back =
                    (float)
                            Math.toDegrees(
                                    Math.atan2(
                                            breaker.getX() - m.getX(), m.getZ() - breaker.getZ()));
            float bias = id == 35 ? 0 : 35;
            float heading = back + bias;
            if (!accessible(m, shoulder(m, heading))) {
                heading = back - bias;
                if (bias == 0 || !accessible(m, shoulder(m, heading))) return false;
            }
            turnFrom = m.yBodyRot;
            turnDelta = Mth.wrapDegrees(heading - turnFrom);
            turningAt = now;
        }
        int tick = Math.abs(turnDelta) < 1 ? ImpactTravel.TURN_TICKS : (int) (now - turningAt);
        yaw = ImpactTravel.turn(turnFrom, turnDelta, tick);
        face(m, yaw);
        anchor = shoulder(m, yaw);
        approaching(turnDelta < 0 ? PoiseSnapshot.TURN_LEFT : PoiseSnapshot.TURN_RIGHT);
        return tick >= ImpactTravel.TURN_TICKS;
    }

    private Mob choose() {
        if (id != 5) return recipient != null ? recipient : primary;
        ServerPlayer p = resolve(round.breaker);
        if (recipient != null
                && recipient.isAlive()
                && members.contains(recipient)
                && BossRealm.charging(recipient)) return recipient;
        Mob nearest = null;
        for (var m : members)
            if (m.isAlive()
                    && BossRealm.charging(m)
                    && (nearest == null
                            || p != null && m.distanceToSqr(p) < nearest.distanceToSqr(p)))
                nearest = m;
        if (nearest != null) return nearest;
        if (recipient != null && recipient.isAlive() && members.contains(recipient))
            return recipient;
        return time(primary) - round.zeroAt < 40 ? null : primary;
    }

    private static boolean visible(LivingEntity p, Vec3 point) {
        var start = p.getEyePosition();
        return p.level()
                        .clip(
                                new ClipContext(
                                        start,
                                        point,
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        p))
                        .getType()
                == HitResult.Type.MISS;
    }

    private Vec3 body(Mob m, ServerPlayer player) {
        var pos = ensure(m).point(m, player);
        if (pos != null && Double.isFinite(pos.lengthSqr())) return pos;
        if (part != null && !part.isRemoved()) return part.getBoundingBox().getCenter();
        double y = Math.min(1.36, Math.max(.34, m.getBbHeight() * .52));
        if (PoiseTargets.aquatic(m, id)) y = m.getBbHeight() * .5;
        Vec3 face =
                player != null
                        ? player.position().subtract(m.position()).multiply(1, 0, 1).normalize()
                        : Vec3.directionFromRotation(0, m.getYRot());
        return m.position().add(0, y, 0).add(face.scale(Math.max(.04, m.getBbWidth() * .47)));
    }

    private boolean accessible(Mob m, Vec3 point) {
        boolean swimming = PoiseTargets.aquatic(m, id);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            Vec3 foot = point.add(1.18 * Math.cos(angle), -1, 1.18 * Math.sin(angle));
            for (int c = 0; c < 5; c++) {
                BlockPos b = BlockPos.containing(foot).offset(0, 2 - c, 0);
                double base = b.getY();
                if (swimming) {
                    if (m.level().getFluidState(b).isEmpty()) continue;
                } else {
                    var shape =
                            m.level()
                                    .getBlockState(b.below())
                                    .getCollisionShape(m.level(), b.below());
                    if (shape.isEmpty()) continue;
                    base += shape.max(net.minecraft.core.Direction.Axis.Y) - 1;
                }
                Vec3 feet = new Vec3(foot.x, base + .015, foot.z);
                AABB standing =
                        new AABB(
                                feet.x - .3,
                                feet.y,
                                feet.z - .3,
                                feet.x + .3,
                                feet.y + (swimming ? .6 : 1.8),
                                feet.z + .3);
                if (m.level().getBlockState(b).is(net.minecraft.world.level.block.Blocks.FIRE)
                        || m.level().getFluidState(b).is(net.minecraft.tags.FluidTags.LAVA)
                        || !m.level().noCollision(null, standing)) continue;
                Vec3 eye = feet.add(0, swimming ? .4 : 1.55, 0);
                if (eye.distanceToSqr(point) <= 7.84
                        && m.level()
                                        .clip(
                                                new ClipContext(
                                                        eye,
                                                        point,
                                                        ClipContext.Block.COLLIDER,
                                                        ClipContext.Fluid.NONE,
                                                        m))
                                        .getType()
                                == HitResult.Type.MISS) return true;
            }
        }
        return false;
    }

    private void openWindow(Mob m, long now) {
        var r = round;
        if (r.openedAt < 0) r.openedAt = now;
        var nativeBoss = ensure(m);
        ServerPlayer breaker = resolve(r.breaker);
        part = nativeBoss.part(m, breaker);
        if (id == 4 && part == null) {
            if (now - r.openedAt > 40) {
                r.transfer(now);
                dirty = true;
                resetApproach();
                nativeBoss.recover(m);
                return;
            }
            nativeBoss.land(m);
            return;
        }
        boolean landed = lower(m, now);
        anchor = body(m, breaker);
        if (landed && (turningAt >= 0 || breaker != null && exposesBack(m))) {
            landed = turn(m, breaker, now);
        }
        // Ice and Fire initially copies the parent position into every multipart hitbox.
        // Wait for the real head or neck offset after spawn, a size change or a reload.
        boolean unplacedDragonHead =
                id >= 31
                        && id <= 33
                        && (part == null
                                || part.position().subtract(m.position()).horizontalDistanceSqr()
                                        < .25);
        if (!landed || unplacedDragonHead || !accessible(m, anchor)) {
            if (now - r.openedAt < 40) return;
            if (id == 11) {
                // In malformed rooms only, try the first clear lower platform near the arena.
                boolean found = false;
                for (int distance = 0; distance < 8 && !found; distance++)
                    for (int i = 0; i < 8; i++) {
                        Vec3 at =
                                m.position()
                                        .add(
                                                distance * Math.sin(i * Math.PI / 4),
                                                0,
                                                distance * Math.cos(i * Math.PI / 4));
                        if (m.level()
                                        .noCollision(
                                                m,
                                                m.getBoundingBox().move(at.subtract(m.position())))
                                && accessible(m, at.add(0, 1, 0))) {
                            m.teleportTo(at.x, at.y, at.z);
                            anchor = body(m, breaker);
                            found = true;
                            break;
                        }
                    }
                if (!found) {
                    r.openedAt = now;
                    return;
                }
            } else {
                r.transfer(now);
                dirty = true;
                resetApproach();
                nativeBoss.recover(m);
                part = null;
                anchor = null;
                return;
            }
        }
        resetApproach();
        yaw = m.getYRot();
        r.open(now);
        if (breaker == null) r.breaker = null;
        nativeBoss.broken(m, breaker);
        PoiseCombat.reaction(m, 2);
        dirty = true;
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_BOSS] break={} id={} ticks={} point={} part={}",
                    m.getId(),
                    id,
                    r.profile.ticks(),
                    anchor,
                    part == null ? -1 : part.getId());
    }

    private void brace() {
        Mob m = recipient;
        if (m == null || !held(m)) return;
        if (!grounding) face(m, yaw);
        if (coast != null && round.stumbleUntil > time(m)) {
            if (!needsLanding(m)) coast = null;
            else coast.coast(m, round.stumbleDuration);
        }
        m.getNavigation().stop();
        m.setDeltaMovement(Vec3.ZERO);
        m.setSpeed(0);
        m.setZza(0);
        m.setXxa(0);
        m.setYya(0);
        m.fallDistance = 0;
    }

    static void tick(MinecraftServer server) {
        if (HOOKS.isEmpty() && FIGHTS.isEmpty()) return;
        for (var entry : List.copyOf(HOOKS.entrySet())) {
            Mob m = entry.getKey();
            if (!m.isAlive() || m.isRemoved() || m.getServer() != server) {
                leave(m);
                continue;
            }
            BossAdapter a = entry.getValue();
            var b = ALL.get(m);
            if (b == null
                    && (m.getTarget() instanceof ServerPlayer || a.active(m))
                    && !a.reset(m)) {
                watch(m, m.getTarget() instanceof ServerPlayer p ? p : null);
                b = ALL.get(m);
            }
            a.tick(m, b == null ? null : b.resolve(b.last));
        }
        for (var b : List.copyOf(FIGHTS)) if (FIGHTS.contains(b)) b.update();
    }

    private void update() {
        if (members.isEmpty()) {
            FIGHTS.remove(this);
            return;
        }
        if (!members.contains(primary)) primary = members.iterator().next();
        long now = time(primary);
        if (id == 5 && (!started || now % 20 == 0)) gather();
        if (!started && round.down(now)) {
            if (restoredTarget != null) {
                recipient =
                        members.stream()
                                .filter(k -> k.getUUID().equals(restoredTarget))
                                .findFirst()
                                .orElse(null);
                if (recipient == null) {
                    newRound(now, true);
                }
            }
            if (recipient != null) {
                part = ensure(recipient).part(recipient, resolve(round.breaker));
                anchor = body(recipient, resolve(round.breaker));
                yaw = recipient.getYRot();
            }
        }
        started = true;
        BossAdapter a = ensure(primary);
        if (!BossCatalog.enabled(primary) || PoiseTargets.excluded(primary) || a.reset(primary)) {
            discard();
            return;
        }
        for (var m : members)
            if (m.getTarget() instanceof ServerPlayer p && p.isAlive() && !p.isSpectator()) {
                count(p, now);
                round.lastCombat = now;
            }
        if (a.active(primary)) round.lastCombat = now;
        if (now - round.lastCombat >= 200
                && execution == null
                && round.downUntil == 0
                && !round.pending()) {
            discard();
            return;
        }
        int nextPhase = a.phase(primary);
        boolean forcing = a.transition(primary);
        if (phase != nextPhase || (!transition && forcing)) {
            for (var id : roster.keySet()) {
                var actor = resolve(id);
                if (actor != null) ManualCombat.transition(actor);
            }
            if (execution != null) PoiseCombat.end(execution, true);
            if (round.spent) newRound(now, true);
            else round.transfer(now);
            resetApproach();
            recipient = null;
            anchor = null;
            part = null;
            dirty = true;
        }
        phase = nextPhase;
        transition = forcing;
        if (round.priority(now) > 0 && resolve(round.breaker) == null) {
            round.breaker = null;
            dirty = true;
        }
        if (round.pending() && now > round.zeroAt && !transition) {
            var m = choose();
            if (m != null && PoiseTargets.safe(m) && !ensure(m).busy(m) && !m.isInvisible()) {
                recipient = m;
                openWindow(m, now);
            }
        } else if (round.queued > 0
                && !transition
                && recipient != null
                && PoiseTargets.safe(recipient)
                && !ensure(recipient).busy(recipient)) {
            yaw = recipient.getYRot();
            int ticks = round.queued;
            if (ensure(recipient).stagger(recipient, ticks)) round.queued = 0;
            else {
                round.stumble(now);
                if (needsLanding(recipient)) coast = new BreakFall(recipient);
            }
            PoiseCombat.reaction(recipient, 1);
            dirty = true;
        }
        if (round.stumbleUntil != 0 && now >= round.stumbleUntil) {
            round.stumbleUntil = 0;
            coast = null;
            dirty = true;
        }
        if (round.guardUntil != 0 && now >= round.guardUntil) {
            round.guardUntil = 0;
            dirty = true;
        }
        if (round.spentWindow(now) && execution == null) {
            if (recipient != null && ensure(recipient).nativeStun(recipient) > 0) {
                if (nativeEnd == 0)
                    nativeEnd = now + Math.min(200, ensure(recipient).nativeStun(recipient));
            }
            if (nativeEnd <= now) {
                if (recipient != null) ensure(recipient).recover(recipient);
                newRound(now, true);
            }
        }
        if (id == 4
                && part != null
                && round.down(now)
                && recipient != null
                && (part.isRemoved()
                        || ensure(recipient).part(recipient, resolve(round.breaker)) == null)) {
            if (execution != null) PoiseCombat.end(execution, true);
            newRound(now, true);
        }
        brace();
        for (Mob m : members) BossAction.tick(m, id);
        int nextHint = a.hint(primary), nextShield = a.shields(primary);
        if (nextHint != hint || shield != nextShield) {
            hint = nextHint;
            shield = nextShield;
            dirty = true;
        }
        if (dirty || now - sent >= (round.down(now) ? 5 : 20)) {
            dirty = false;
            sent = now;
            persist();
            broadcast(false);
        }
    }

    static boolean valid(Execution exec) {
        var b = ALL.get(exec.target);
        return b != null
                && b.execution == exec
                && !b.transition
                && !ensure(exec.target).transition(exec.target)
                && (b.id != 4 || ensure(exec.target).part(exec.target, exec.player) == b.part)
                && !ensure(exec.target).reset(exec.target)
                && (b.part == null || !b.part.isRemoved())
                && b.anchor != null
                && exec.player.getEyePosition().distanceToSqr(b.anchor) < 18
                && visible(exec.player, b.anchor);
    }

    static Entity hitTarget(Mob m) {
        var b = ALL.get(m);
        if (b != null && b.id == 4 && b.part != null) return b.part;
        return m;
    }

    static void ended(Execution e) {
        var b = ALL.get(e.target);
        if (b == null || b.execution != e) return;
        b.execution = null;
        b.dirty = true;
        if (!e.connected && ensure(e.target).transition(e.target)) b.round.spent = false;
        b.persist();
    }

    static boolean replace(ServerPlayerPatch patch, LivingEntity chosen) {
        var p = patch.getOriginal();
        if (!p.onGround() && !p.isInWater() || FIGHTS.isEmpty()) return false;
        BossBattle nearest = null;
        double shortest = Double.POSITIVE_INFINITY;
        String kind = PoiseWeapon.kind(p);
        if (kind == null) return false;
        for (var b : FIGHTS) {
            Mob m = b.recipient;
            if (m == null
                    || m.level() != p.level()
                    || b.execution != null
                    || b.round.spent
                    || !b.round.down(time(m))
                    || b.transition
                    || b.anchor == null) continue;
            if (chosen != null && chosen != m && chosen != b.part) continue;
            if (!PoiseTargets.eligible(m, p)
                    || !PoiseTargets.safe(m)
                    || m.isInvisibleTo(p)
                    || !ensure(m).canExecute(m, p, kind)) continue;
            if (!p.onGround() && !PoiseTargets.aquatic(m, b.id)) continue;
            double reach = Math.min(2.85, PoisePlatform.reach(p));
            Vec3 delta = b.anchor.subtract(p.getEyePosition());
            double d = delta.lengthSqr();
            if (d > reach * reach
                    || !ExecutionReach.boss(p, b.anchor, kind)
                    || d > shortest
                    || d > .25 && p.getLookAngle().dot(delta.normalize()) < .62
                    || !visible(p, b.anchor)) continue;
            if (b.round.priority(time(m)) > 0 && !p.getUUID().equals(b.round.breaker)) continue;
            nearest = b;
            shortest = d;
        }
        if (nearest == null) return false;
        Mob m = nearest.recipient;
        long now = time(m);
        Execution action = new Execution(p, m, kind, now);
        if (!ExecutionMotions.play(p, action.motion) || !nearest.round.reserve(p.getUUID(), now))
            return false;
        nearest.execution = action;
        nearest.count(p, now);
        nearest.round.lastCombat = now;
        PoiseCombat.startBoss(action);
        nearest.persist();
        nearest.broadcast(false);
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_BOSS] execute={} player={} kind={} part={}",
                    m.getId(),
                    p.getId(),
                    kind,
                    nearest.part == null ? -1 : nearest.part.getId());
        return true;
    }

    static boolean acceptsMark(Mob m) {
        var b = ALL.get(m);
        return b != null
                && b.round != null
                && b.id != 11
                && !b.transition
                && !b.round.requiresNewHit
                && b.round.current > 0
                && b.round.guardUntil <= time(m)
                && b.round.downUntil == 0
                && (b.id != 2 || ensure(m).shields(m) == 0);
    }

    static boolean closing(Mob m, ServerPlayer p, String kind) {
        var b = ALL.get(m);
        return b != null
                && b.recipient == m
                && b.round != null
                && b.round.down(time(m))
                && !b.round.spent
                && b.execution == null
                && !b.transition
                && b.anchor != null
                && PoiseTargets.safe(m)
                && ensure(m).canExecute(m, p, kind)
                && (b.round.priority(time(m)) <= 0 || p.getUUID().equals(b.round.breaker))
                && visible(p, b.anchor);
    }

    static Vec3 anchor(Mob m) {
        var b = ALL.get(m);
        return b == null ? null : b.anchor;
    }

    static int maximum(Mob m) {
        var b = ALL.get(m);
        return b == null || b.round == null ? 0 : b.round.maximum;
    }

    static void track(ServerPlayer p, Mob m) {
        var b = ALL.get(m);
        if (b != null && b.round != null) {
            b.send(p, m, false);
            BossAction.track(p, m);
        }
    }

    private void send(ServerPlayer viewer, Mob m, boolean clear) {
        var r = round;
        long now = time(m);
        boolean selected = m == recipient;
        var own = resolve(r.breaker);
        int status = clear ? 4 : r.phase(now);
        if (id == 5 && !selected && (status == 1 || status == 2)) status = 0;
        int duration = status == 1 ? r.stumbleDuration : r.profile.ticks();
        int ticks =
                (int)
                        Math.max(
                                0,
                                switch (status) {
                                    case 1 -> r.stumbleUntil - now;
                                    case 2 -> r.downUntil - now;
                                    case 3 -> r.guardUntil - now;
                                    default -> 0L;
                                });
        int actor = selected && execution != null ? execution.player.getId() : -1;
        if (!clear && actor >= 0 && status != 2) {
            status = 2;
            ticks = (int) Math.max(0, execution.ends - now);
        }
        int layers = shield > 0 ? Math.max(1, ensure(m).layers(m)) : 0;
        boolean recent = now - roster.getOrDefault(viewer.getUUID(), -1000L) < 80;
        var point = selected && anchor != null ? anchor : m.getBoundingBox().getCenter();
        PoiseSync.sync(
                viewer,
                new PoiseSnapshot(
                        m.getId(),
                        m.getUUID(),
                        (int) Math.ceil(r.current),
                        r.maximum,
                        status,
                        ticks,
                        own == null ? -1 : own.getId(),
                        r.priority(now),
                        r.spent,
                        actor,
                        recent,
                        id,
                        duration,
                        r.profile.nodes(),
                        selected && part != null ? part.getId() : -1,
                        point,
                        transition
                                ? 5
                                : selected && status == PoiseSnapshot.WAITING && approach != 0
                                        ? approach
                                        : hint,
                        Math.max(0, shield),
                        layers));
    }

    private void broadcast(boolean clear) {
        for (var m : members)
            if (!m.isRemoved()) {
                for (ServerPlayer p :
                        ((ServerLevel) m.level())
                                .getChunkSource()
                                .chunkMap
                                .getPlayers(m.chunkPosition(), false))
                    if (clear || p.distanceToSqr(m) < 128 * 128) send(p, m, clear);
            }
    }

    static void leave(Mob m) {
        BossAction.stop(m);
        HOOKS.remove(m);
        var b = ALL.get(m);
        if (b == null) return;
        if (b.execution != null
                && b.execution.target == m
                && !b.execution.striking
                && !b.execution.killed) PoiseCombat.end(b.execution, true);
        b.members.remove(m);
        ALL.remove(m);
        if (b.members.isEmpty()) {
            FIGHTS.remove(b);
            return;
        }
        if (b.primary == m) b.primary = b.members.iterator().next();
        if (b.recipient == m) {
            b.recipient = null;
            b.execution = null;
            if (b.round.downUntil != 0) b.newRound(time(b.primary), true);
        }
        b.dirty = true;
    }

    private void discard() {
        if (execution != null) PoiseCombat.end(execution, true);
        if (round != null) broadcast(true);
        for (var m : members) {
            BossAction.stop(m);
            m.getPersistentData().remove(KEY);
            ManualRewards.clear(m);
            ALL.remove(m);
            var hook = HOOKS.remove(m);
            if (hook != null) hook.recover(m);
            if (m.isAlive()
                    && !m.isRemoved()
                    && BossCatalog.enabled(m)
                    && !PoiseTargets.excluded(m)) ensure(m);
        }
        FIGHTS.remove(this);
    }

    static void clear() {
        ALL.clear();
        HOOKS.clear();
        FIGHTS.clear();
        BossAction.clear();
        hitting = null;
        lastSwing = false;
    }
}
