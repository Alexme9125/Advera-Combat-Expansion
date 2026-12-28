package com.advera.aif;

import static com.advera.aif.Manual.*;
import static com.advera.aif.ManualCombat.*;

import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Predict the swept segment for one tick and select the first valid defense along that segment. */
final class ManualProjectiles {
    private ManualProjectiles() {}

    private static final Map<Projectile, Long> contacts = new WeakHashMap<>();
    private static final String RETURNED = "aif_mirror";

    static boolean returned(Projectile shot) {
        return shot.getPersistentData().getBoolean(RETURNED);
    }

    static void clear() {
        contacts.clear();
    }

    static boolean spent(Projectile shot) {
        return returned(shot) || contacts.getOrDefault(shot, -1L) == shot.level().getGameTime();
    }

    private static boolean hostile(ServerPlayer p, Projectile shot) {
        return shot.isAlive()
                && !spent(shot)
                && shot.getOwner() instanceof Mob m
                && (PoiseTargets.eligible(m, p)
                        || ((BossCatalog.id(m) == 2 || BossCatalog.id(m) == 11)
                                && m.isAlive()
                                && !m.isAlliedTo(p)))
                && shot.getDeltaMovement().lengthSqr() > .0025;
    }

    private static boolean clear(ServerPlayer p, Projectile shot, Vec3 end) {
        return p.level()
                        .clip(
                                new ClipContext(
                                        shot.position(),
                                        end,
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        shot))
                        .getType()
                == HitResult.Type.MISS;
    }

    private static boolean intersects(AbstractArrow arrow, AABB box) {
        Vec3 start = arrow.position();
        return box.contains(start)
                || box.clip(start, start.add(arrow.getDeltaMovement().normalize().scale(3)))
                        .isPresent();
    }

    static final class Screen {
        private final Vec3 start;
        private Vec3 end;
        private final ItemStack blade;
        private final long until;
        private final boolean red;

        Screen(ServerPlayer p, ItemStack blade) {
            start = end = p.position();
            this.blade = blade;
            until = now(p) + 20;
            red = SaberLight.of(blade) == SaberLight.RED;
        }

        boolean tick(ServerPlayer p, long t) {
            if (t >= until
                    || p.getMainHandItem() != blade
                    || !PoiseHits.powered(blade)
                    || !ARC.worn(p)
                    || start.distanceToSqr(p.position()) > 144) return true;
            if (until - t >= 12
                    && p.position().distanceToSqr(start) <= 16
                    && start.distanceToSqr(p.position()) > start.distanceToSqr(end))
                end = p.position();
            if (start.distanceToSqr(end) < .03) return false;
            for (int i = 0; i <= 8; i++) {
                var foot = start.lerp(end, i / 8d);
                p.serverLevel()
                        .sendParticles(
                                red ? ParticleTypes.FLAME : ParticleTypes.ELECTRIC_SPARK,
                                foot.x,
                                foot.y + .14 + 1.45 * ((i + t) % 5) / 4,
                                foot.z,
                                1,
                                0,
                                0,
                                0,
                                0);
            }
            return false;
        }

        Vec3 cross(Projectile q) {
            var a = end.subtract(start).multiply(1, 0, 1);
            if (a.lengthSqr() < .03) return null;
            var n = a.cross(new Vec3(0, 1, 0)).normalize();
            double den = n.dot(q.getDeltaMovement());
            if (Math.abs(den) < .0001) return null;
            double t = start.subtract(q.position()).dot(n) / den;
            if (t < 0 || t > 1) return null;
            var point = q.position().add(q.getDeltaMovement().scale(t));
            var rel = point.subtract(start);
            double along = rel.dot(a) / a.lengthSqr();
            return rel.y >= 0 && rel.y <= 1.8 && along >= 0 && along <= 1 ? point : null;
        }
    }

    static void scan(ServerPlayer p) {
        if (state(p).screen == null && !mirroring(p)) return;
        for (Projectile q :
                p.level()
                        .getEntitiesOfClass(
                                Projectile.class,
                                p.getBoundingBox().inflate(10),
                                q -> hostile(p, q))) resolve(q, p);
    }

    private static boolean mirroring(ServerPlayer p) {
        State s = state(p);
        // The timed contact starts at raise, including a quick tap that EF released within this
        // tick.
        return (s.guarding || s.release >= s.raised)
                && !p.isUsingItem()
                && !PoiseCombat.held(p)
                && !ManualCombat.locked(p)
                && !s.blocked
                && now(p) - s.raised < 4
                && MIRROR.worn(p)
                && ready(p, MIRROR)
                && s.blade == p.getMainHandItem();
    }

    private static void resolve(Projectile shot, ServerPlayer near) {
        var arrow = shot instanceof AbstractArrow a && ManualPlatform.plain(a) ? a : null;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).toString();
        if (arrow == null
                && !id.equals("twilightforest:lich_bolt")
                && !id.equals("aether:ice_crystal")) return;
        ServerPlayer best = null;
        Vec3 point = null;
        boolean screen = false;
        double distance = Double.MAX_VALUE;
        for (ServerPlayer p : near.serverLevel().players()) {
            if (p.distanceToSqr(shot) > 144 || !hostile(p, shot)) continue;
            State s = state(p);
            if (arrow != null && s.screen != null) {
                Vec3 hit = s.screen.cross(arrow);
                if (hit != null
                        && hit.distanceToSqr(shot.position()) < distance
                        && clear(p, shot, hit)) {
                    best = p;
                    point = hit;
                    screen = true;
                    distance = hit.distanceToSqr(shot.position());
                }
            }
            if (!mirroring(p) || p.getLookAngle().dot(shot.getDeltaMovement().normalize()) > -.22)
                continue;
            var box = p.getBoundingBox().inflate(.32);
            var at = shot.position();
            Vec3 hit =
                    box.contains(at)
                            ? at
                            : box.clip(at, at.add(shot.getDeltaMovement())).orElse(null);
            if (hit != null && hit.distanceToSqr(at) < distance && clear(p, shot, hit)) {
                point = hit;
                best = p;
                screen = false;
                distance = hit.distanceToSqr(at);
            }
        }
        if (best == null) return;
        State s = state(best);
        if (screen) {
            if (PoiseCombat.held(best)
                    || best.getMainHandItem() != s.screen.blade
                    || !ARC.worn(best)
                    || !ManualPlatform.debit(s.screen.blade)) return;
            for (ServerPlayer ally : best.serverLevel().players()) {
                if ((ally == best || ally.isAlliedTo(best))
                        && intersects(arrow, ally.getBoundingBox()))
                    ManualRewards.complete(best, ARC);
            }
            s.screen = null;
            arrow.discard();
        } else {
            if (PoiseWeapon.patch(best).getStamina() < 2 && !best.isCreative()) return;
            if (arrow != null) {
                if (!spend(best, MIRROR, 2)) return;
                arrow.setOwner(best);
                arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                arrow.setCritArrow(false);
                arrow.setBaseDamage(
                        Math.min(arrow.getBaseDamage(), 5 / arrow.getDeltaMovement().length()));
                arrow.setDeltaMovement(
                        best.getLookAngle().scale(arrow.getDeltaMovement().length()));
                arrow.hurtMarked = true;
                arrow.getPersistentData().putBoolean(RETURNED, true);
            } else {
                if (!shot.hurt(best.damageSources().playerAttack(best), 1)) return;
                spend(best, MIRROR, 2);
            }
            s.blocked = true;
            cool(best, MIRROR, 40);
        }
        contacts.put(shot, now(best));
        best.serverLevel()
                .sendParticles(
                        ParticleTypes.CRIT, point.x, point.y, point.z, 8, .12, .14, .12, .05);
        best.level()
                .playSound(
                        null,
                        best.blockPosition(),
                        SoundEvents.SHIELD_BLOCK,
                        best.getSoundSource(),
                        .8f,
                        1.5f);
    }
}
