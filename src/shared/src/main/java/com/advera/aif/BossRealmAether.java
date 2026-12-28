package com.advera.aif;

import static com.advera.aif.BossAccess.bool;
import static com.advera.aif.BossAccess.get;
import static com.advera.aif.BossAccess.num;

import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** State is per physical boss. A distinct token also invalidates reflected shots on a reload. */
final class BossRealmAether {
    final AetherMoves moves = new AetherMoves();
    private static final double FRONT = Math.cos(Math.toRadians(50));
    Object round = new Object();
    private int clock, frozenAt, lowering;
    private double lastHeight = Double.POSITIVE_INFINITY;
    private boolean frozen, started;
    int lunge;
    private UUID attacker;
    private int lastHit = -1000, cooldown, start, block, thrustUntil;
    private boolean armed, guarding, countering, exploited;
    private Vec3 locked = Vec3.ZERO, counterOrigin;
    private double counterStep;

    private static AABB bounds(Mob m) {
        Object box = get(get(m, "getDungeon"), "roomBounds");
        return box instanceof AABB room ? room : null;
    }

    static boolean room(Mob m, ServerPlayer p) {
        var room = bounds(m);
        return p != null
                && p.isAlive()
                && !p.isSpectator()
                && m.level() == p.level()
                && (room == null ? p.distanceToSqr(m) <= 48 * 48 : room.contains(p.position()));
    }

    void sun(Mob m) {
        if (!(m instanceof BossRealm.Sun sun)) return;
        if (!bool(m, "isBossFight")) {
            if (started) recover(sun);
            return;
        }
        if (!BossBattle.active(m)) BossBattle.watch(m, null);
        if (!BossBattle.active(m)) return;
        started = true;
        if (BossBattle.current(m) == 0) {
            if (!frozen) {
                frozen = true;
                frozenAt = m.tickCount;
            }
            // During descent the original AI's countdown must not thaw the boss.
            if (!BossBattle.open(m) || num(m, "getFrozenDuration") <= 1) sun.aif$freeze(175, false);
            return;
        }
        if (frozen || bool(m, "isFrozen")) recover(sun);
        int tick = ++clock;
        if (tick >= 6 && (tick - 6) % 30 == 0)
            BossAction.play(
                    m, (tick - 6) % 60 == 0 ? AetherMoves.FIRE : AetherMoves.ICE, 24, 14, 0);
        if (tick >= 20 && (tick - 20) % 30 == 0) {
            boolean ice = (tick - 20) % 60 != 0;
            sun.aif$fire(ice);
            if (Boolean.getBoolean("aif.audit"))
                Fighters.LOG.info("[AIF_SUN] boss={} tick={} ice={}", m.getId(), tick, ice);
        }
    }

    void reflect(Mob m, ServerPlayer p, BossRealm.Crystal crystal) {
        if (!(crystal instanceof Projectile shot)
                || !(m instanceof BossRealm.Sun sun)
                || shot.isRemoved()
                || shot.getOwner() != p
                || shot.level() != m.level()
                || !room(m, p)
                || !crystal.aif$consume(round, p)) return;
        shot.discard();
        if (frozen || BossBattle.current(m) <= 0) return;
        float before = BossBattle.current(m);
        BossBattle.bonus(m, p, .5f, 0);
        if (BossBattle.current(m) >= before) return;
        m.playSound(SoundEvents.GLASS_BREAK, 1.7f, .75f);
        if (BossBattle.current(m) > 0) return;
        frozen = true;
        frozenAt = m.tickCount;
        round = new Object();
        sun.aif$freeze(175, true);
        var type =
                BuiltInRegistries.ENTITY_TYPE.getOptional(
                        ResourceLocation.parse("aether:fire_minion"));
        if (type.isPresent() && type.get().create(m.level()) instanceof Mob minion) {
            minion.setPos(m.position());
            minion.setTarget(p);
            m.level().addFreshEntity(minion);
        }
    }

    void lower(Mob m) {
        // Only use the room fallback after sustained obstruction, never midway through a glide.
        if (lastHeight - m.getY() > .01) frozenAt = m.tickCount;
        lastHeight = m.getY();
        if (m.tickCount - frozenAt < 39 || lowering++ % 20 != 0) return;
        AABB room = bounds(m);
        if (room == null) return;
        Vec3 center = room.getCenter();
        // Use the first unoccupied floor immediately around the room centre.
        for (int radius = 0; radius <= 3; radius++) {
            for (int dx = -radius; dx <= radius; dx++)
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (double y = Math.floor(room.minY);
                            y <= room.maxY - m.getBbHeight();
                            y += 1) {
                        Vec3 pos = new Vec3(center.x + dx, y, center.z + dz);
                        AABB shifted = m.getBoundingBox().move(pos.subtract(m.position()));
                        if (room.contains(shifted.getCenter())
                                && m.level().noCollision(m, shifted)
                                && !m.level().noCollision(m, shifted.move(0, -.15, 0))) {
                            m.setPos(pos);
                            m.setDeltaMovement(Vec3.ZERO);
                            return;
                        }
                    }
                }
        }
    }

    void recover(BossRealm.Sun sun) {
        round = new Object();
        frozen = started = false;
        clock = lowering = 0;
        lastHeight = Double.POSITIVE_INFINITY;
        sun.aif$freeze(0, false);
    }

    private static boolean melee(Mob m, ServerPlayer p, DamageSource src) {
        return src.getDirectEntity() == p
                && src.getEntity() == p
                && !src.is(DamageTypeTags.IS_PROJECTILE)
                && !src.is(DamageTypeTags.IS_EXPLOSION)
                && !src.is(DamageTypeTags.BYPASSES_SHIELD)
                && p.distanceToSqr(m) < 20.25
                && p.hasLineOfSight(m)
                && room(m, p);
    }

    int queenHit(Mob m, ServerPlayer p, DamageSource src) {
        double dot = BossRealm.facing(m, p);
        if (stance(m) == 3 && !exploited && dot < .5) {
            exploited = true;
            return 55;
        }
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_QUEEN] hit={} direct={} facing={} same={} elapsed={}",
                    m.tickCount,
                    melee(m, p, src),
                    dot,
                    p.getUUID().equals(attacker),
                    m.tickCount - lastHit);
        if (!melee(m, p, src) || guarding || countering || m.tickCount < cooldown) return 0;
        if (dot >= FRONT) {
            armed = p.getUUID().equals(attacker) && m.tickCount - lastHit <= 40;
            attacker = p.getUUID();
            lastHit = m.tickCount;
        } else {
            attacker = null;
            armed = false;
        }
        return 0;
    }

    boolean airborne(Mob m) {
        return lunge > m.tickCount && !BossRealm.grounded(m);
    }

    boolean thrust(Mob m) {
        return countering
                || moves.thrusting(m)
                || m.tickCount < thrustUntil
                || m.tickCount < lunge + 4 && lunge > 0;
    }

    boolean waitingToGuard() {
        return armed || guarding;
    }

    boolean holding(Mob m) {
        return guarding && !countering;
    }

    boolean countering() {
        return countering;
    }

    int stance(Mob m) {
        if (!guarding) return 0;
        if (block != 0) return 0;
        int age = m.tickCount - start;
        return age < 10 ? 1 : BossFootwork.guardActive(age) ? 2 : age < 32 ? 3 : 0;
    }

    void stopGuard() {
        guarding = armed = false;
        attacker = null;
        block = 0;
        counterOrigin = null;
        counterStep = 0;
        lastHit = -1000;
    }

    boolean intercept(Mob m, DamageSource src) {
        if (stance(m) != 2
                || BossBattle.striking(m)
                || BossBattle.open(m)
                || !(src.getDirectEntity() instanceof ServerPlayer p)
                || !melee(m, p, src)
                || BossRealm.facing(m, p) < FRONT) return false;
        block = m.tickCount;
        counterOrigin = m.position();
        Vec3 delta = p.position().subtract(counterOrigin).multiply(1, 0, 1);
        locked = delta.normalize();
        counterStep = BossFootwork.allowed(.52, delta.length(), 0);
        if (!BossRealm.grounded(m) || !AetherMoves.clear(m, locked, counterStep)) counterStep = 0;
        BossAction.play(
                m,
                AetherMoves.RIPOSTE,
                15,
                BossFootwork.RIPOSTE_HIT,
                (int) Math.round(counterStep * 100));
        attacker = p.getUUID();
        m.playSound(SoundEvents.SHIELD_BLOCK, 1.1f, 1.3f);
        return true;
    }

    void queen(Mob m) {
        if (!bool(m, "isBossFight")
                || !bool(m, "isReady")
                || BossBattle.current(m) <= 0
                || BossBattle.open(m)) {
            stopGuard();
            return;
        }
        if (!armed && !guarding) return;
        if (!(m.level() instanceof ServerLevel level)
                || attacker == null
                || !(level.getPlayerByUUID(attacker) instanceof ServerPlayer p)
                || !room(m, p)) {
            if (Boolean.getBoolean("aif.audit"))
                Fighters.LOG.info(
                        "[AIF_QUEEN] cancel={} attacker={} left room", m.tickCount, attacker);
            stopGuard();
            return;
        }
        if (!guarding) {
            // The queen can hover between attacks. Only her actual lunge and teleport,
            // not a lack of ground contact, prevent selecting a new action.
            if (m.tickCount < cooldown
                    || moves.occupied(m)
                    || moves.stormSoon(m, 34)
                    || m.hurtTime > 0
                    || m.swinging
                    || lunge > m.tickCount
                    || m.position().distanceToSqr(m.xo, m.yo, m.zo) > 9
                    || m.isPassenger()
                    || m.isVehicle()
                    || m.isUsingItem()
                    || m.isNoAi()
                    || m.distanceToSqr(p) > 25
                    || !m.hasLineOfSight(p)) {
                if (Boolean.getBoolean("aif.audit") && (m.tickCount - lastHit) % 10 == 0)
                    Fighters.LOG.info(
                            "[AIF_QUEEN] queued={} hurt={} swinging={} lunging={} noAI={} using={}"
                                    + " dist2={} visible={} grounded={}",
                            m.tickCount,
                            m.hurtTime,
                            m.swinging,
                            lunge > m.tickCount,
                            m.isNoAi(),
                            m.isUsingItem(),
                            m.distanceToSqr(p),
                            m.hasLineOfSight(p),
                            BossRealm.grounded(m));
                return;
            }
            guarding = true;
            BossAction.play(m, AetherMoves.GUARD, 17, 10, 0);
            if (Boolean.getBoolean("aif.audit"))
                Fighters.LOG.info("[AIF_QUEEN] windup={}", m.tickCount);
            armed = exploited = false;
            start = m.tickCount;
            block = 0;
            m.playSound(SoundEvents.ANVIL_PLACE, .35f, 1.8f);
        }
        m.getNavigation().stop();
        Vec3 motion = m.getDeltaMovement();
        m.setDeltaMovement(0, motion.y, 0);
        if (block == 0 && m.tickCount - start == 16)
            BossAction.play(m, AetherMoves.RECOVERY, 16, 4, 0);
        if (block == 0 && m.tickCount - start < 10) {
            m.getLookControl().setLookAt(p, 30, 30);
            locked = p.position().subtract(m.position()).multiply(1, 0, 1).normalize();
        }
        if (locked.lengthSqr() > .01) {
            float yaw = (float) Math.toDegrees(Math.atan2(-locked.x, locked.z));
            m.setYRot(yaw);
            m.setYHeadRot(yaw);
            m.yBodyRot = yaw;
        }
        if (block > 0) {
            int age = m.tickCount - block;
            if (BossAction.key(m) != AetherMoves.RIPOSTE
                    || counterOrigin.distanceToSqr(m.position()) > 2.25
                    || age > BossFootwork.RIPOSTE_HIT) {
                stopGuard();
                return;
            }
            Vec3 offset = p.position().subtract(m.position());
            double along = offset.dot(locked), side = offset.cross(locked).y;
            double step = BossFootwork.step(counterStep, age, true);
            if (step > 0) {
                double legal = BossFootwork.allowed(step, along, side);
                if (legal > 0 && BossRealm.grounded(m) && AetherMoves.clear(m, locked, legal))
                    m.move(MoverType.SELF, locked.scale(legal));
                else legal = 0;
                if (legal < step) counterStep = 0;
            }
            if (age == 4) {
                double actual = m.position().subtract(counterOrigin).dot(locked);
                BossAction.reviseVariant(
                        m, AetherMoves.RIPOSTE, (int) Math.round(Math.max(0, actual) * 100));
            }
            if (age < BossFootwork.RIPOSTE_HIT) return;
            countering = true;
            thrustUntil = m.tickCount + 3;
            m.swing(InteractionHand.MAIN_HAND);
            try {
                if (BossFootwork.counterContact(along, side, p.getBbWidth())
                        && Math.abs(offset.y) <= 1.2
                        && m.hasLineOfSight(p)
                        && m.canAttack(p)
                        && BossRealm.facing(m, p) > .8) m.doHurtTarget(p);
            } finally {
                countering = false;
                cooldown = m.tickCount + 120;
                stopGuard();
            }
        } else if (block == 0 && m.tickCount - start >= 32) {
            cooldown = m.tickCount + 120;
            stopGuard();
        }
    }
}
