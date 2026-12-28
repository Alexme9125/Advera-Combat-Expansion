package com.advera.aif;

import static com.advera.aif.Manual.*;
import static com.advera.aif.ManualCombat.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Resolve each part of a movement on the server. No early reservation of an execution. */
final class ManualTravel {
    private final Manual skill;
    private final Vec3 end;
    private final Mob victim;
    private int left;
    private final boolean swimming;

    private ManualTravel(ServerPlayer p, Manual m, Vec3 end, int ticks, Mob mob, String pose) {
        this.skill = m;
        this.end = end;
        this.left = ticks;
        victim = mob;
        swimming = p.isInWater();
        ManualMotions.play(p, pose);
    }

    static boolean clear(ServerPlayer p, Vec3 from, Vec3 delta, boolean wet) {
        var world = p.level();
        var box = p.getBoundingBox().move(from.subtract(p.position()));
        if (!world.noCollision(p, box.expandTowards(delta))) return false;
        int count = Math.max(1, (int) Math.ceil(delta.length() * 4));
        for (int i = 1; i <= count; i++) {
            var v = delta.scale((double) i / count);
            var feet = BlockPos.containing(from.add(v));
            if (!world.hasChunkAt(feet) || !world.getWorldBorder().isWithinBounds(feet))
                return false;
            if (wet) {
                if (!world.getFluidState(feet).is(FluidTags.WATER)) return false;
            } else if (world.noCollision(p, box.move(v).move(0, -.23, 0))) return false;
            var floor = world.getBlockState(feet.below());
            if (floor.is(Blocks.MAGMA_BLOCK)
                    || floor.is(Blocks.CAMPFIRE)
                    || floor.is(Blocks.SOUL_CAMPFIRE)
                    || world.getFluidState(feet).is(FluidTags.LAVA)
                    || world.getBlockState(feet).is(Blocks.FIRE)) return false;
        }
        return true;
    }

    static void anchor(ServerPlayer p, State s, long now) {
        if (s.anchor != null) {
            if (!valid(p, s, now)) {
                unset(p, s);
                return;
            }
            var v = s.anchor.subtract(p.position());
            if (v.lengthSqr() < .01
                    || !clear(p, p.position(), v, p.isInWater())
                    || !spend(p, ANCHOR, 2)) return;
            s.travel = new ManualTravel(p, ANCHOR, s.anchor, 6, null, "pull");
            unset(p, s);
        } else if (ready(p, ANCHOR)
                && (p.onGround() || p.isInWater())
                && clear(p, p.position(), Vec3.ZERO, p.isInWater())
                && spend(p, ANCHOR, 1)) {
            s.anchor = p.position();
            s.anchorUntil = now + 60;
            // An abandoned anchor also goes on cooldown if the player disconnects.
            cool(p, ANCHOR, 300);
        }
    }

    static void unset(ServerPlayer p, State s) {
        s.anchor = null;
        cool(p, ANCHOR, 240);
    }

    private static boolean valid(ServerPlayer p, State s, long t) {
        return ANCHOR.worn(p)
                && t < s.anchorUntil
                && s.anchor.distanceToSqr(p.position()) <= 36
                && clear(p, s.anchor, Vec3.ZERO, p.isInWater());
    }

    static void tickAnchor(ServerPlayer p, State s, long t) {
        if (!valid(p, s, t)) {
            unset(p, s);
            return;
        }
        for (int i = 0; i < 12; i++) {
            if (i * 5 >= s.anchorUntil - t) break;
            double a = Math.PI * i / 6;
            p.serverLevel()
                    .sendParticles(
                            ParticleTypes.SOUL_FIRE_FLAME,
                            s.anchor.x + .55 * Math.cos(a),
                            s.anchor.y + .07,
                            s.anchor.z + .55 * Math.sin(a),
                            1,
                            0,
                            0,
                            0,
                            0);
        }
    }

    static void wind(ServerPlayer p, State s, long t, Vec3 dir) {
        if (s.usedWind
                || p.onGround()
                || p.isInWater()
                || p.isFallFlying()
                || p.getAbilities().flying
                || t - s.wind > 12
                || !spend(p, WIND, 3)) return;
        s.usedWind = true;
        s.travel =
                new ManualTravel(
                        p, WIND, p.position().add(dir.scale(3)).add(0, .6, 0), 6, null, "wind");
        cool(p, WIND, 120);
    }

    static void step(ServerPlayer p, State s, long t, Vec3 dir) {
        long age = t - s.step;
        boolean second = age >= 7 && age <= 12;
        if (age < 7 || second && dir.dot(s.heading) > .5001 || !spend(p, COIL, second ? 1 : 3))
            return;
        s.travel =
                new ManualTravel(
                        p,
                        COIL,
                        p.position().add(dir.scale(second ? 1.6 : 1.8)),
                        second ? 4 : 6,
                        null,
                        second ? "turn" : "coil");
        s.heading = dir;
        s.step = second ? -100 : t;
        if (second) cool(p, COIL, 10);
    }

    static void close(ServerPlayer p, State s) {
        String kind = PoiseWeapon.kind(p);
        if (kind == null || !p.onGround() && !p.isInWater()) return;
        Mob target = null;
        Vec3 end = null;
        double best = .65;
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(10))) {
            if (!allowed(p, m, kind)) continue;
            boolean boss = BossCatalog.enabled(m);
            var point = boss ? BossBattle.anchor(m) : ExecutionReach.point(p, m);
            if (ExecutionReach.boss(p, point, kind)) continue;
            double aim = point.subtract(p.getEyePosition()).normalize().dot(p.getLookAngle());
            if (aim <= best) continue;
            Vec3 offset = point.subtract(p.position());
            Vec3 horizontal = offset.multiply(1, 0, 1);
            double gap = horizontal.length() - Math.min(2.1, ExecutionReach.reach(p, kind) * .9);
            if (gap <= 0) continue;
            Vec3 movement = horizontal.normalize().scale(gap);
            if (p.isInWater()) movement = movement.add(0, offset.y - p.getEyeHeight() * .75, 0);
            if (movement.length() > 5) movement = movement.normalize().scale(5);
            Vec3 rest = point.subtract(p.getEyePosition().add(movement));
            if (rest.lengthSqr() > 2.85 * 2.85
                    || rest.horizontalDistance()
                            > ExecutionReach.reach(p, kind)
                                    + ExecutionFootwork.advance(p.isInWater())
                    || !clear(p, p.position(), movement, p.isInWater())) continue;
            best = aim;
            target = m;
            end = p.position().add(movement);
        }
        if (end == null || !spend(p, CLOSE, 3)) return;
        s.travel = new ManualTravel(p, CLOSE, end, 6, target, "rush");
        cool(p, CLOSE, 100);
    }

    // The client acknowledgement after each synchronized step can transiently clear onGround.
    static boolean grounded(net.minecraft.world.entity.LivingEntity e) {
        return e.onGround()
                || (!e.isInWater()
                        && Math.abs(e.getDeltaMovement().y) < .1
                        && !e.level().noCollision(e, e.getBoundingBox().move(0, -.065, 0)));
    }

    private static boolean allowed(ServerPlayer p, Mob m, String kind) {
        if (kind == null || !PoiseTargets.eligible(m, p) || m.isInvisibleTo(p)) return false;
        if (BossCatalog.enabled(m))
            return (grounded(p) || PoiseTargets.aquatic(m, BossCatalog.id(m)))
                    && BossBattle.closing(m, p, kind);
        var poise = PoiseCombat.state(m);
        return poise != null
                && poise.canExecute(now(p), p.getUUID())
                && p.hasLineOfSight(m)
                && (grounded(p) || p.isInWater() && m.isInWater());
    }

    boolean tick(ServerPlayer p, boolean hit) {
        if (!skill.worn(p)
                || hit && skill != WIND
                || victim != null && !allowed(p, victim, PoiseWeapon.kind(p))) return true;
        var delta = end.subtract(p.position()).scale(1d / left);
        if (delta.lengthSqr() > 1.3) return true;
        if (skill != WIND && !clear(p, p.position(), delta, swimming)) return true;
        if (skill == WIND
                && (!p.level().noCollision(p, p.getBoundingBox().expandTowards(delta))
                        || !p.level()
                                .getWorldBorder()
                                .isWithinBounds(BlockPos.containing(p.position().add(delta)))))
            return true;
        move(p, delta);
        p.serverLevel()
                .sendParticles(
                        skill == WIND
                                ? ParticleTypes.CLOUD
                                : skill == ANCHOR ? ParticleTypes.SPLASH : ParticleTypes.CRIT,
                        p.getX(),
                        p.getY() + .2,
                        p.getZ(),
                        3,
                        .18,
                        .1,
                        .18,
                        .03);
        return --left <= 0;
    }

    static void move(ServerPlayer p, Vec3 delta) {
        float fall = p.fallDistance;
        boolean grounded = grounded(p);
        Vec3 v = p.position().add(delta);
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(v.x, v.y, v.z, p.getYRot(), p.getXRot());
        p.setOnGround(grounded);
        p.fallDistance = fall;
    }
}
