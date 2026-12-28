package com.advera.aif.client;

import com.advera.aif.ExecutionEffects.Weapon;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Radially sampled floor. A wall or a ledge terminates the affected sector of the wave. */
final class PoiseShockwave {
    private static final int STEPS = 5;
    private static final int LIGHT = 0xffedbc;
    private final Vec3 center;
    private final Vec3[] spokes;
    private final double[][] heights;
    private final double[] limit;
    private final double[] impulse;
    private final int tint;
    private final boolean echo;
    private final Random rng;
    final double radius;

    static PoiseShockwave at(
            ClientLevel level,
            Mob target,
            Vec3 point,
            Vec3 forward,
            Weapon weapon,
            boolean reduced,
            Random rng) {
        if (target.isInWater()) {
            for (int i = 0; i < (reduced ? 8 : 18); i++) {
                double a = i * 2.39996;
                level.addParticle(
                        ParticleTypes.BUBBLE,
                        point.x + Math.sin(a) * .3,
                        point.y + .18,
                        point.z + Math.cos(a) * .3,
                        Math.sin(a) * .38,
                        .12 + rng.nextFloat() * .3,
                        Math.cos(a) * .38);
            }
            return null;
        }
        var floor = surface(level, target, point);
        if (floor == null) return null;
        return new PoiseShockwave(level, target, floor, forward, weapon, reduced, rng);
    }

    private static Vec3 surface(ClientLevel level, Mob mob, Vec3 p) {
        var hit =
                level.clip(
                        new ClipContext(
                                p.add(0, .57, 0),
                                p.add(0, -.68, 0),
                                ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE,
                                mob));
        if (hit.getType() != HitResult.Type.BLOCK
                || hit.getDirection() != Direction.UP
                || hit.isInside()) return null;
        return hit.getLocation().add(0, .025, 0);
    }

    private PoiseShockwave(
            ClientLevel level,
            Mob target,
            Vec3 point,
            Vec3 forward,
            Weapon weapon,
            boolean reduced,
            Random rng) {
        this.rng = rng;
        center = point;
        radius = weapon.radius;
        tint = weapon.color;
        echo = radius > 2.5 && !reduced;
        int count = reduced ? 18 : echo ? 42 : 28;
        spokes = new Vec3[count];
        heights = new double[count][STEPS + 1];
        limit = new double[count];
        impulse = new double[count];
        for (int i = 0; i < count; i++) {
            double a = 2 * Math.PI * i / count;
            Vec3 spoke = new Vec3(Math.sin(a), 0, Math.cos(a));
            spokes[i] = spoke;
            // A greatsword pushes more dirt in the line of the cut; a hammer strikes radially.
            double bias =
                    weapon == Weapon.GREATSWORD ? .76 + .24 * Math.abs(forward.dot(spoke)) : 1;
            impulse[i] = bias * (.96 + .04 * rng.nextDouble());
            heights[i][0] = point.y;
            var wall =
                    level.clip(
                            new ClipContext(
                                    point.add(0, .63, 0),
                                    point.add(spoke.scale(radius)).add(0, .63, 0),
                                    ClipContext.Block.COLLIDER,
                                    ClipContext.Fluid.NONE,
                                    target));
            double clear =
                    wall.getType() == HitResult.Type.MISS
                            ? radius + .02
                            : wall.getLocation().subtract(point).dot(spoke) - .05;
            for (int j = 1; j <= STEPS; j++) {
                double distance = radius * j / STEPS;
                if (distance > clear) break;
                Vec3 p = surface(level, target, point.add(spoke.scale(distance)));
                if (p == null || Math.abs(p.y - heights[i][j - 1]) > .53) break;
                heights[i][j] = p.y;
                limit[i] = distance;
            }
        }
        tick(level, 0);
    }

    private Vec3 at(int i, double r, double lift) {
        double step = Math.min(STEPS, r * STEPS / radius);
        int j = Math.min(STEPS - 1, (int) step);
        double height = heights[i][j] + (heights[i][j + 1] - heights[i][j]) * (step - j);
        return new Vec3(center.x + r * spokes[i].x, height + lift, center.z + r * spokes[i].z);
    }

    private static double travel(double t) {
        double remaining = Math.max(0, 1 - (t + .6) / 7.6);
        return 1 - remaining * remaining;
    }

    void tick(ClientLevel level, int age) {
        if (age != 0 && age != 2 && !(echo && age == 4)) return;
        var engine = Minecraft.getInstance().particleEngine;
        for (int i = age / 2; i < spokes.length; i += 2) {
            double r = radius * travel(age) * impulse[i];
            if (r > limit[i]) continue;
            Vec3 p = at(i, r, .045);
            var pos = net.minecraft.core.BlockPos.containing(p.add(0, -.11, 0));
            BlockState block = level.getBlockState(pos);
            if (block.isAir() || block.getRenderShape() != RenderShape.MODEL) continue;
            var dust =
                    engine.createParticle(
                            new BlockParticleOption(ParticleTypes.BLOCK, block),
                            p.x,
                            p.y,
                            p.z,
                            0,
                            0,
                            0);
            if (dust == null) continue;
            // Dust rises in the moving front and falls back, never becoming a full-screen cloud.
            double speed = (.09 + .10 * rng.nextDouble()) * radius * .45;
            double lift = (.06 + .21 * rng.nextDouble()) * (age == 0 ? 1 : .66);
            dust.setParticleSpeed(spokes[i].x * speed, lift, spokes[i].z * speed);
            dust.setLifetime(5 + rng.nextInt(6));
            dust.scale(.56f + .59f * rng.nextFloat());
        }
    }

    void render(PoiseImpact.Facets draw, Vec3 eye, double t) {
        if (t >= 9) return;
        front(draw, eye, t, 1, echo ? .183 : .128);
        if (echo && t >= 1.25) front(draw, eye, t - 1.25, .73, .102);
        // Short lifted splinters radiating out of the impact point. Only one in three sectors
        // gets a ray so the floor texture remains visible between them.
        if (t >= 4.5) return;
        double fade = 1 - t / 4.5;
        for (int i = 0; i < spokes.length; i += 3) {
            double r = radius * (.17 + .095 * t) * impulse[i];
            if (r > limit[i]) continue;
            Vec3 spoke = spokes[i];
            Vec3 side = new Vec3(-spoke.z, 0, spoke.x).scale(.038 * fade);
            Vec3 p = at(i, r, .025).subtract(eye);
            Vec3 q = at(i, r * .43, .04 + fade * .18).subtract(eye);
            draw.strip(p, q.add(side), q.subtract(side), p, tint, LIGHT, fade * .92);
        }
    }

    private void front(PoiseImpact.Facets draw, Vec3 eye, double t, double size, double width) {
        if (t >= 7.5) return;
        double alpha = (1 - t / 7.5) * size;
        double r = radius * travel(t) * size;
        double lift = .018 + Math.sin(.21 + t * .49) * .035;
        for (int i = 0; i < spokes.length; i++) {
            int j = (i + 1) % spokes.length;
            double a = r * impulse[i], b = r * impulse[j];
            if (a > limit[i] || b > limit[j] || i % 9 == 4) continue;
            Vec3 outerA = at(i, a, lift).subtract(eye);
            Vec3 outerB = at(j, b, lift).subtract(eye);
            if (Math.abs(outerA.y - outerB.y) > .34) continue;
            double w = width * alpha * (i % 4 == 1 ? .42 : 1);
            Vec3 innerA = at(i, Math.max(0, a - w), lift + .029 * alpha).subtract(eye);
            Vec3 innerB = at(j, Math.max(0, b - w), lift + .029 * alpha).subtract(eye);
            draw.strip(innerA, innerB, outerB, outerA, LIGHT, tint, alpha * .92);
            if (echo && i % 3 == 1 && t < 5) {
                // A raised front edge keeps the shockwave readable from near-horizontal cameras.
                Vec3 rise = new Vec3(0, .14 * alpha, 0);
                draw.strip(
                        innerA,
                        innerB,
                        innerB.add(rise),
                        innerA.add(rise),
                        tint,
                        LIGHT,
                        alpha * .51);
            }
        }
    }
}
