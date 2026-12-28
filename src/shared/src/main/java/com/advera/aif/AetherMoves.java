package com.advera.aif;

import static com.advera.aif.BossAccess.bool;
import static com.advera.aif.BossAccess.get;
import static com.advera.aif.BossAccess.num;
import static com.advera.aif.BossFootwork.THRUST_HIT;
import static com.advera.aif.BossFootwork.travel;

import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Per-boss animation cues. A sword action commits a target and direction before the native hit. */
public final class AetherMoves {
    public static final int BRACE = 1,
            SLIDE = 2,
            CRASH = 3,
            CUT = 4,
            DIVE = 5,
            THUNDER = 6,
            GUARD = 7,
            RIPOSTE = 8,
            RECOVERY = 9,
            FIRE = 10,
            ICE = 11,
            THRUST = 12;
    private static final double CUT_RANGE = 2.60, THRUST_MIN = 2.80, THRUST_MAX = 5.50;
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");
    private int attack, nextAttack, nextThrust, thunderDue;
    private double travelBudget;
    private Vec3 origin, plantedAt;
    private boolean plantedEarly;
    private static final int WINDUP = 6;
    private UUID victim;
    private Vec3 direction;
    private int strikeAt, variant, thunderAt = -100, takeoff = -100;
    private boolean delivering;
    private Direction travel;
    private int crashAt = -100, bracedAt = -100;

    AetherMoves() {}

    private static boolean ready(Mob m) {
        return m.isAlive()
                && !m.isRemoved()
                && BossBattle.current(m) > 0
                && !BossBattle.held(m)
                && !m.isPassenger()
                && !m.isVehicle()
                && bool(m, "isBossFight");
    }

    /**
     * Called after the native boss observer. Held and transitioning actors are skipped by the
     * owner.
     */
    public static void tick(Mob m, int id) {
        var realm = BossRealm.of(m);
        if (realm == null) return;
        var sky = realm.sky;
        if (id == 9) sky.moves.slider(m);
        else if (id == 10) sky.moves.finish(m, sky);
    }

    /** The native melee goal can also initiate this attack, but cannot strike a second time. */
    public static boolean delay(Mob m, Entity target) {
        var r = BossRealm.of(m);
        if (r == null
                || !(target instanceof LivingEntity hit)
                || r.sky.moves.delivering
                || r.sky.countering()
                || !bool(m, "isReady")
                || !bool(m, "isBossFight")) return false;
        var moves = r.sky.moves;
        int choice = moves.choice(m, hit, r.sky, false);
        if (choice != 0) moves.start(m, hit, choice);
        return true;
    }

    boolean winding() {
        return victim != null;
    }

    boolean occupied(Mob m) {
        return winding()
                || switch (BossAction.key(m)) {
                    case CUT, THRUST, RIPOSTE, THUNDER, DIVE -> true;
                    default -> false;
                };
    }

    /** Prevent a vanilla swing during the short gap between recovery and the next legal cut. */
    boolean restingClose(Mob m) {
        var target = m.getTarget();
        return target != null
                && target.isAlive()
                && m.distanceToSqr(target) <= CUT_RANGE * CUT_RANGE
                && (m.tickCount < nextAttack || BossAction.key(m) == THUNDER);
    }

    boolean stormSoon(Mob m, int ticks) {
        return thunderDue >= m.tickCount
                && thunderDue - m.tickCount <= ticks
                && m.tickCount - thunderAt <= 2;
    }

    private static boolean viable(Mob m, LivingEntity hit) {
        return hit != null
                && hit == m.getTarget()
                && hit.isAlive()
                && !hit.isRemoved()
                && hit.level() == m.level()
                && !hit.isInvulnerable()
                && !hit.isSpectator()
                && (!(hit instanceof ServerPlayer p)
                        || !p.isCreative() && BossRealmAether.room(m, p))
                && m.canAttack(hit)
                && m.hasLineOfSight(hit);
    }

    /** The dead band permits ordinary pursuit without changing strike type mid-motion. */
    int choice(Mob m, LivingEntity target, BossRealmAether sky, boolean automatic) {
        if (!ready(m)
                || !BossBattle.canAnimate(m)
                || !bool(m, "isReady")
                || occupied(m)
                || m.tickCount < nextAttack
                || sky.waitingToGuard()
                || !viable(m, target)) return 0;
        if (automatic
                && (m.isNoAi()
                        || m.hurtTime > 0
                        || m.swinging
                        || m.isUsingItem()
                        || !BossRealm.grounded(m))) return 0;
        Vec3 offset = target.position().subtract(m.position());
        double dist = offset.horizontalDistance();
        if (Math.abs(offset.y) > 1.2 || dist > THRUST_MAX) return 0;
        if (dist <= CUT_RANGE) return stormSoon(m, 26) ? 0 : CUT;
        if (dist < THRUST_MIN
                || m.tickCount < nextThrust
                || stormSoon(m, 36)
                || !BossRealm.grounded(m)
                || Math.abs(offset.y) > .65
                || m.isInWater()
                || m.isInLava()) return 0;
        Vec3 aim = offset.multiply(1, 0, 1).normalize();
        return clear(m, aim, travel(dist)) ? THRUST : 0;
    }

    /**
     * Sweep the complete body, including supporting terrain, before committing and on each step.
     */
    static boolean clear(Mob m, Vec3 aim, double length) {
        int n = (int) Math.ceil(length / .22);
        for (int i = 1; i <= n; i++) {
            Vec3 step = aim.scale(length * i / n);
            AABB body = m.getBoundingBox().move(step).deflate(.015);
            if (!m.level().noCollision(m, body)
                    || m.level().containsAnyLiquid(body)
                    || !m.level().getWorldBorder().isWithinBounds(body)) return false;
            double x = m.getX() + step.x, z = m.getZ() + step.z, y = m.getY();
            AABB foot = new AABB(x - .16, y - .22, z - .16, x + .16, y + .01, z + .16);
            if (!m.level().getBlockCollisions(m, foot).iterator().hasNext()) return false;
        }
        return true;
    }

    void start(Mob m, LivingEntity hit, int key) {
        boolean thrust = key == THRUST;
        attack = key;
        int impact = thrust ? THRUST_HIT : WINDUP;
        strikeAt = m.tickCount + impact;
        direction = hit.position().subtract(m.position()).multiply(1, 0, 1).normalize();
        if (direction.lengthSqr() < .01) direction = Vec3.directionFromRotation(0, m.getYRot());
        plantedAt = origin = m.position();
        plantedEarly = false;
        double distance = hit.position().subtract(origin).horizontalDistance();
        travelBudget = thrust ? travel(distance) : 0;
        victim = hit.getUUID();
        nextAttack = m.tickCount + (thrust ? 32 : 22);
        if (thrust) nextThrust = m.tickCount + 54;
        plant(m);
        BossAction.play(
                m,
                key,
                thrust ? 24 : 16,
                impact,
                thrust ? (int) Math.round(travelBudget * 100) : variant++ & 1);
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_AETHER] windup={} queen={} target={} due={} key={} range={} travel={}",
                    m.tickCount,
                    m.getId(),
                    hit.getId(),
                    strikeAt,
                    key,
                    distance,
                    travelBudget);
    }

    void interrupt() {
        victim = null;
        travel = null;
        attack = 0;
        origin = direction = plantedAt = null;
    }

    private void plant(Mob m) {
        m.getNavigation().stop();
        m.setXxa(0);
        m.setZza(0);
        m.setSpeed(0);
        m.getMoveControl().setWantedPosition(m.getX(), m.getY(), m.getZ(), 0);
        m.setDeltaMovement(m.getDeltaMovement().multiply(0, 1, 0));
        if (direction != null) {
            float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
            m.setYRot(yaw);
            m.setYHeadRot(Mth.approachDegrees(m.getYHeadRot(), yaw, 35));
            m.yBodyRot = Mth.approachDegrees(m.yBodyRot, yaw, 25);
        }
    }

    void brace(Mob m) {
        if ((attack == CUT || attack == THRUST) && BossAction.key(m) == attack) plant(m);
        else if (m.getTarget() != null && restingClose(m))
            m.getLookControl().setLookAt(m.getTarget(), 30, 30);
    }

    private void cancel(Mob m) {
        if (attack != 0 && BossAction.key(m) == attack) BossAction.stop(m);
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_AETHER] cancel={} queen={} key={}", m.tickCount, m.getId(), attack);
        interrupt();
    }

    private void finish(Mob m, BossRealmAether sky) {
        if (BossAction.key(m) == THUNDER && thunderAt >= 0 && m.tickCount - thunderAt > 1) {
            BossAction.stop(m);
            thunderAt = -100;
        }
        if (attack == 0) return;
        // xo can already include a goal's teleport. Compare against our own last planted
        // position, after accounting for a deliberate step, including during recovery.
        if (plantedAt == null || plantedAt.distanceToSqr(m.position()) > 2.25) {
            cancel(m);
            return;
        }
        if (victim == null) {
            if (BossAction.key(m) != attack) interrupt();
            else if (m.tickCount - strikeAt < 5) plant(m);
            return;
        }
        LivingEntity current = m.getTarget();
        if (!ready(m)
                || !bool(m, "isReady")
                || BossAction.key(m) != attack
                || sky.holding(m)
                || current == null
                || !current.getUUID().equals(victim)
                || !current.isAlive()
                || current.level() != m.level()
                || current.isRemoved()
                || current.isSpectator()
                || m.tickCount > strikeAt
                || (attack == THRUST && !BossRealm.grounded(m))) {
            cancel(m);
            return;
        }
        plant(m);
        int remaining = strikeAt - m.tickCount;
        if (attack == THRUST && !plantedEarly) {
            int age = THRUST_HIT - remaining;
            double step = BossFootwork.step(travelBudget, age, false);
            if (step > 0) {
                Vec3 delta = current.position().subtract(m.position());
                double distance =
                        BossFootwork.allowed(step, delta.dot(direction), delta.cross(direction).y);
                if (distance > .001) {
                    if (!clear(m, direction, distance)) {
                        cancel(m);
                        return;
                    }
                    m.move(MoverType.SELF, direction.scale(distance));
                }
                plantedEarly = distance < step - .001;
                plantedAt = m.position();
                if (plantedEarly || age == THRUST_HIT - 3) {
                    double advance = m.position().subtract(origin).dot(direction);
                    BossAction.reviseVariant(
                            m, THRUST, (int) Math.round(Mth.clamp(advance, 0, travelBudget) * 100));
                }
            }
        }
        if (remaining > 0) return;
        victim = null;
        Vec3 offset = current.position().subtract(m.position());
        double along = offset.dot(direction);
        double side = Math.abs(offset.cross(direction).y);
        boolean legal =
                viable(m, current)
                        && m.getBoundingBox()
                                .inflate(1.86, .43, 1.86)
                                .intersects(current.getBoundingBox());
        if (attack == THRUST)
            legal &= BossFootwork.thrustContact(along, side, current.getBbWidth());
        else
            legal &=
                    offset.horizontalDistanceSqr() <= CUT_RANGE * CUT_RANGE
                            && (offset.horizontalDistanceSqr() < .16
                                    || along >= .32 * offset.horizontalDistance());
        if (AUDIT)
            Fighters.LOG.info(
                    "[AIF_AETHER] contact={} queen={} target={} eligible={} key={} advance={}"
                            + " side={}",
                    m.tickCount,
                    m.getId(),
                    current.getId(),
                    legal,
                    attack,
                    m.position().subtract(origin).dot(direction),
                    side);
        if (!legal) return;
        delivering = true;
        try {
            m.doHurtTarget(current);
        } finally {
            delivering = false;
        }
    }

    boolean thrusting(Mob m) {
        return attack == THRUST && delivering;
    }

    /** The native lunge is a pursuit goal. Do not launch across an adjacent opponent. */
    public static boolean closeOrBraced(Mob m) {
        if (BossCatalog.id(m) != 10 || !BossBattle.active(m)) return false;
        var r = BossRealm.of(m);
        if (r == null) return false;
        var target = m.getTarget();
        int key = BossAction.key(m);
        return r.sky.holding(m)
                || key == CUT
                || key == THRUST
                || key == RIPOSTE
                || key == THUNDER
                || target != null
                        && target.position().subtract(m.position()).horizontalDistanceSqr()
                                < THRUST_MIN * THRUST_MIN;
    }

    /** Leave the native teleport timer due while the queen is committed to an action. */
    public static boolean deferTeleport(Mob m) {
        if (BossCatalog.id(m) != 10 || !BossBattle.active(m)) return false;
        var r = BossRealm.of(m);
        return r != null && (r.sky.holding(m) || r.sky.moves.occupied(m) || BossBattle.held(m));
    }

    /** Emergency unsticking has priority. Never let an old strike continue from a new location. */
    public static void relocated(Mob m) {
        var r = BossRealm.of(m);
        if (r == null || !BossBattle.active(m)) return;
        r.sky.stopGuard();
        var moves = r.sky.moves;
        BossAction.stop(m);
        moves.interrupt();
        moves.thunderAt = -100;
        moves.nextAttack = Math.max(moves.nextAttack, m.tickCount + 5);
    }

    /**
     * The goal still creates exactly one native projectile. Hold only its final windup during a
     * committed sword action. Rebuild an interrupted cast before allowing release.
     */
    public static int spellDelay(Mob m, int remaining) {
        int lead = BossFootwork.SPELL_WINDUP + 1;
        if (remaining > lead || !BossBattle.active(m)) return remaining;
        var r = BossRealm.of(m);
        if (r == null) return remaining;
        var moves = r.sky.moves;
        if (!ready(m)
                || r.sky.holding(m)
                || moves.winding()
                || switch (BossAction.key(m)) {
                    case CUT, THRUST, RIPOSTE, DIVE, GUARD, RECOVERY -> true;
                    default -> false;
                }) return -1;
        if (remaining < lead && (BossAction.key(m) != THUNDER || m.tickCount - moves.thunderAt > 1))
            return lead;
        return remaining;
    }

    /** Observe the real thunder goal counter only on ticks in which its target is in range. */
    public static void thunder(Mob m, int remaining, boolean fired) {
        var r = BossRealm.of(m);
        if (r == null || !ready(m)) return;
        var moves = r.sky.moves;
        moves.thunderDue = fired ? 0 : m.tickCount + remaining;
        if (!fired && remaining > BossFootwork.SPELL_WINDUP) moves.thunderAt = m.tickCount;
        if (r.sky.holding(m) || moves.winding()) return;
        if (fired) {
            moves.thunderAt = -100;
            BossAction.play(m, THUNDER, 10, 1, 1);
        } else if (remaining > 0 && remaining <= BossFootwork.SPELL_WINDUP) {
            if (moves.thunderAt != m.tickCount - 1 || BossAction.key(m) != THUNDER)
                BossAction.play(m, THUNDER, remaining + 1, remaining, 0);
            moves.thunderAt = m.tickCount;
        }
    }

    /**
     * Read the original upward approach and the original eight-tick lunge. Never move the entity.
     */
    public static void flight(Mob m, int flyingTicks) {
        if (BossCatalog.id(m) != 10) return;
        var r = BossRealm.of(m);
        if (r == null
                || !ready(m)
                || r.sky.holding(m)
                || r.sky.moves.winding()
                || BossAction.key(m) == CUT
                || BossAction.key(m) == THRUST
                || BossAction.key(m) == RIPOSTE
                || BossAction.key(m) == THUNDER) return;
        var target = m.getTarget();
        if (target == null
                || !target.isAlive()
                || m.distanceToSqr(target) < THRUST_MIN * THRUST_MIN) return;
        int now = m.tickCount;
        var moves = r.sky.moves;
        if (flyingTicks == 7) {
            BossAction.play(m, DIVE, 12, 1, 1);
        } else if (flyingTicks == 0
                && m.getDeltaMovement().y >= .2
                && m.distanceToSqr(target) <= 256
                && now - moves.takeoff > 8) {
            moves.takeoff = now;
            BossAction.play(m, DIVE, 6, 4, 0);
        }
    }

    private static Direction axis(Vec3 d) {
        double x = Math.abs(d.x), y = Math.abs(d.y), z = Math.abs(d.z);
        if (y > x && y > z) return d.y > 0 ? Direction.UP : Direction.DOWN;
        if (x > z) return d.x > 0 ? Direction.EAST : Direction.WEST;
        return d.z > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** Called where CollideGoal applies attack cooldown, after the original damage was accepted. */
    public static void collision(Mob m) {
        var r = BossRealm.of(m);
        if (r != null && ready(m)) r.sky.moves.crash(m);
    }

    private void crash(Mob m) {
        if (crashAt == m.tickCount) return;
        Direction d = get(m, "getMoveDirection") instanceof Direction dir ? dir : travel;
        if (d == null && m.getTarget() != null)
            d = axis(m.getTarget().position().subtract(m.position()));
        if (d == null) return;
        crashAt = m.tickCount;
        travel = null;
        BossAction.play(m, CRASH, 8, 1, d.ordinal());
    }

    private void slider(Mob m) {
        if (!ready(m) || !bool(m, "isAwake") || m.isNoAi() || crashAt == m.tickCount) return;
        int delay = num(m, "getMoveDelay");
        var movement = m.getDeltaMovement();
        if (travel != null && (m.horizontalCollision || m.verticalCollision)) {
            crash(m);
            return;
        }
        if (delay <= 0
                && movement.lengthSqr() > .0001
                && get(m, "getMoveDirection") instanceof Direction dir) {
            if (travel != dir || BossAction.key(m) != SLIDE)
                BossAction.play(m, SLIDE, 24, 4, dir.ordinal());
            travel = dir;
            return;
        }
        if (travel != null) {
            travel = null;
            if (BossAction.key(m) == SLIDE) BossAction.stop(m);
        }
        if (delay > 0
                && delay <= 7
                && m.tickCount - crashAt >= 3
                && m.tickCount - bracedAt > 7
                && get(m, "findTargetPoint") instanceof Vec3 target) {
            bracedAt = m.tickCount;
            BossAction.play(
                    m, BRACE, delay + 2, delay, axis(target.subtract(m.position())).ordinal());
        }
    }
}
