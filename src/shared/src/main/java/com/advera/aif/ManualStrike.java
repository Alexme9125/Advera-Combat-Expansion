package com.advera.aif;

import static com.advera.aif.Manual.*;
import static com.advera.aif.ManualCombat.*;

import java.util.Comparator;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.utils.math.ValueModifier;
import yesman.epicfight.world.damagesource.StunType;

/** One attack per actual victim and beat. Never perform a second swing for secondary effects. */
final class ManualStrike {
    private final Manual skill;
    private final ItemStack weapon;
    private final long start;
    private final String motion;
    private int beat = 1;
    private boolean queued;
    private Vec3 direction;
    private static DamageSource contact;
    private static Mob victim;
    private static float power;

    private ManualStrike(ServerPlayer p, Manual m) {
        weapon = p.getMainHandItem();
        skill = m;
        start = now(p);
        direction = flat(p);
        var type = PoiseWeapon.profile(p, weapon);
        motion =
                m == TAIL
                        ? "tail"
                        : m == SILVER
                                ? (type == PoisePower.TWO_HAND_SPEAR ? "spear" : "thrust")
                                : type == PoisePower.HAMMER
                                        ? "hammer"
                                        : type == PoisePower.GREATSWORD ? "great" : "axe";
        ManualMotions.play(p, key());
    }

    private String key() {
        return skill == CRAB ? motion + beat : motion;
    }

    static boolean supports(ServerPlayer p, Manual m) {
        var type = PoiseWeapon.profile(p, p.getMainHandItem());
        if (m == CRAB)
            return type == PoisePower.AXE
                    || type == PoisePower.GREATSWORD
                    || type == PoisePower.HAMMER;
        if (m == SILVER)
            return type == PoisePower.SWORD
                    || type == PoisePower.ENERGY
                    || type == PoisePower.LONGSWORD
                    || type == PoisePower.KATANA
                    || type == PoisePower.TWO_HAND_SPEAR;
        return type != PoisePower.OTHER && type != PoisePower.TOOL;
    }

    static ManualStrike start(ServerPlayer p, Manual m) {
        if (!ManualTravel.grounded(p)
                || !supports(p, m)
                || !spend(p, m, m == CRAB ? 3 : m == TAIL ? 4 : 2)) return null;
        cool(p, m, m == CRAB ? 200 : m == TAIL ? 140 : 80);
        return new ManualStrike(p, m);
    }

    private static Vec3 flat(ServerPlayer p) {
        return Vec3.directionFromRotation(0, p.getYRot());
    }

    void continueCombo(ServerPlayer p) {
        int age = (int) (now(p) - start);
        if (skill != CRAB
                || beat >= 3
                || queued
                || !skill.worn(p)
                || p.getMainHandItem() != weapon
                || !ManualTravel.grounded(p)) return;
        int from = 16 + (beat - 1) * 12;
        if (age >= from && age < from + 6 && spend(p, CRAB, 1)) {
            queued = true;
            double angle = Math.atan2(direction.cross(flat(p)).y, direction.dot(flat(p)));
            direction =
                    direction.yRot((float) Math.max(-Math.PI / 3, Math.min(Math.PI / 3, angle)));
            // Start a shorter second or third swing at the accepted press.
            ManualMotions.play(p, motion + (beat + 1));
        }
    }

    boolean tick(ServerPlayer p) {
        if (!ManualTravel.grounded(p)
                || !skill.worn(p)
                || weapon != p.getMainHandItem()
                || PoiseWeapon.patch(p).getEntityState().hurt()) return true;
        int age = (int) (now(p) - start);
        if (skill == SILVER) {
            if (age >= 2
                    && age <= 5
                    && ManualTravel.clear(p, p.position(), direction.scale(.4), false))
                ManualTravel.move(p, direction.scale(.4));
            if (age == 6) hit(p, 2.9, 52, 1, 1.1f, 42);
            return age >= 14;
        }
        if (skill == TAIL) {
            if (age == 7) {
                direction = direction.scale(-1);
                hit(p, 2.7, 210, 4, .65f, 24);
            }
            return age >= 16;
        }
        if (age == 16 || age == 28)
            p.serverLevel()
                    .sendParticles(
                            ParticleTypes.END_ROD,
                            p.getX(),
                            p.getEyeY(),
                            p.getZ(),
                            7,
                            .24,
                            .13,
                            .24,
                            .02);
        if (age == 10) hit(p, 2.5, 90, 3, .8f, 30);
        if (age == 22 || age == 34) {
            if (!queued) return true;
            beat++;
            queued = false;
            if (beat == 2) hit(p, 3, 120, 3, .6f, 18);
            else hit(p, 3.5, 90, 3, 1.1f, 36);
        }
        return age >= 46;
    }

    private void hit(
            ServerPlayer p, double radius, double degrees, int cap, float multiplier, float poise) {
        var world = p.serverLevel();
        var patch = PoiseWeapon.patch(p);
        double cutoff = Math.cos(Math.toRadians(degrees / 2));
        var targets =
                world.getEntitiesOfClass(
                        Mob.class,
                        p.getBoundingBox().inflate(radius, 2, radius),
                        m -> {
                            if (!PoiseTargets.eligible(m, p)
                                    || !p.hasLineOfSight(m)
                                    || m.isInvisibleTo(p)
                                    || m.isAlliedTo(p)) return false;
                            Vec3 delta = m.position().subtract(p.position());
                            if (delta.horizontalDistance()
                                            > radius + Math.min(.65, m.getBbWidth() / 2)
                                    || direction.dot(delta.multiply(1, 0, 1).normalize()) < cutoff)
                                return false;
                            if (skill == CRAB
                                    && (!ManualTravel.grounded(m)
                                            || Math.abs(delta.y) > .8
                                            || !floor(p, delta))) return false;
                            return m.getBoundingBox().maxY > p.getY()
                                    && m.getY() < p.getEyeY() + .6;
                        });
        targets.sort(Comparator.comparingDouble(m -> p.distanceToSqr(m)));
        for (int i = 0; i < Math.min(cap, targets.size()); i++) {
            var m = targets.get(i);
            if (p.getMainHandItem() != weapon) break;
            var source =
                    patch.getDamageSource(ManualMotions.clip(key()), InteractionHand.MAIN_HAND)
                            .setInitialPosition(p.position())
                            .setBaseImpact(0)
                            .setStunType(StunType.NONE)
                            .attachDamageModifier(ValueModifier.multiplier(multiplier));
            contact = source;
            victim = m;
            power = poise;
            float before = m.getHealth() + m.getAbsorptionAmount();
            try {
                patch.attack(source, m, InteractionHand.MAIN_HAND);
            } finally {
                contact = null;
                victim = null;
            }
            if (before > m.getHealth() + m.getAbsorptionAmount()
                    && skill == TAIL
                    && !BossCatalog.enabled(m)
                    && PoiseTargets.maximum(m) <= 140) {
                var v = p.position().subtract(m.position());
                m.knockback(.55, v.x, v.z);
            }
        }
        world.playSound(
                null,
                p.blockPosition(),
                skill == CRAB ? SoundEvents.ANVIL_LAND : SoundEvents.PLAYER_ATTACK_SWEEP,
                p.getSoundSource(),
                .55f,
                skill == CRAB ? 1.45f - .18f * beat : 1f);
        for (int i = 0; i < 18; i++) {
            var point =
                    p.position()
                            .add(
                                    direction
                                            .yRot((float) Math.toRadians(degrees * (i / 17d - .5)))
                                            .scale(radius * .83));
            world.sendParticles(
                    skill == CRAB ? ParticleTypes.CRIT : ParticleTypes.SWEEP_ATTACK,
                    point.x,
                    point.y + (skill == CRAB ? .1 : 1),
                    point.z,
                    1,
                    .03,
                    .03,
                    .03,
                    .01);
        }
    }

    private boolean floor(ServerPlayer p, Vec3 delta) {
        int steps = (int) Math.ceil(delta.horizontalDistance() * 3);
        for (int i = 1; i < steps; i++) {
            Vec3 at = p.position().add(delta.scale((double) i / steps));
            if (p.level()
                    .noCollision(
                            new net.minecraft.world.phys.AABB(
                                    at.x - .1, at.y - .4, at.z - .1, at.x + .1, at.y + .1,
                                    at.z + .1))) return false;
        }
        return true;
    }

    static boolean landed(Mob m, DamageSource src) {
        if (contact == null
                || m != victim
                || src.getEntity() != contact.getEntity()
                || src.getDirectEntity() != contact.getEntity()) return false;
        if (power > 0) {
            float value = power;
            power = 0;
            PoiseCombat.reduce(m, (ServerPlayer) src.getEntity(), value);
        }
        return true;
    }
}
