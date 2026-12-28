package com.advera.aif.client;

import com.advera.aif.WaveCue;
import com.advera.aif.client.PoiseImpact.Facets;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A full-bright, depth-tested crescent. Only the server can originate a slash or a hit. */
public final class RadiantTrail extends Particle {
    // ParticleEngine may evict a particle or discard a whole level without ticking it again.
    private static final Set<RadiantTrail> ACTIVE = Collections.newSetFromMap(new WeakHashMap<>());
    private static final int WHITE = 0xfffee4, GOLD = 0xffd563, COPPER = 0xf5772a;
    private final WaveCue cue;
    private final Vec3 forward, edge, normal;
    private final float u, v;
    private final boolean impact, detailed;
    private final int tint;
    private final Vec3[] rays;
    private double until, left, right;

    /** Match by wave, never by shooter. Crossed blades can stop on different targets. */
    public static void receive(WaveCue cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        ACTIVE.removeIf(
                old -> {
                    if (old.level == mc.level && old.cue.id() != cue.id()) return false;
                    old.remove();
                    return true;
                });
        var setting = mc.options.particles().get();
        if (setting == ParticleStatus.MINIMAL
                || cue.step().lengthSqr() < .0001
                || cue.ticks() < 0
                || cue.ticks() > 12) return;
        var slash = new RadiantTrail(mc.level, cue, setting == ParticleStatus.ALL);
        if (!slash.impact) ACTIVE.add(slash);
        mc.particleEngine.add(slash);
    }

    private RadiantTrail(ClientLevel world, WaveCue cue, boolean detailed) {
        super(world, cue.origin().x, cue.origin().y, cue.origin().z);
        this.cue = cue;
        this.detailed = detailed;
        impact = cue.ticks() == 0;
        forward = cue.step().normalize();
        Vec3 across = PoiseImpact.UP.cross(forward).normalize();
        if (across.lengthSqr() < .01) across = new Vec3(1, 0, 0);
        double roll = Math.toRadians(cue.tilt());
        edge = across.scale(Math.cos(roll)).add(forward.cross(across).scale(Math.sin(roll)));
        normal = forward.cross(edge);
        tint = cue.tilt() < 0 ? 0xff9b3e : 0xffce57;
        var sprite =
                Minecraft.getInstance()
                        .getBlockRenderer()
                        .getBlockModelShaper()
                        .getParticleIcon(Blocks.WHITE_CONCRETE.defaultBlockState());
        u = (sprite.getU0() + sprite.getU1()) * .5f;
        v = (sprite.getV0() + sprite.getV1()) * .5f;
        hasPhysics = false;
        lifetime = impact ? 5 : cue.ticks();
        until = lifetime;
        setBoundingBox(
                new AABB(cue.origin(), cue.origin().add(cue.step().scale(cue.ticks()))).inflate(2));
        rays = impact ? sparks(detailed ? 13 : 6) : null;
        if (!impact) sweep();
    }

    private Vec3 arc(double s) {
        return edge.scale(1.05 * s).subtract(forward.scale(.55 * s * s));
    }

    private double clear(Vec3 start, Vec3 delta) {
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        var hit =
                level.clip(
                        new ClipContext(
                                start,
                                start.add(delta),
                                ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE,
                                player));
        return hit.getType() == HitResult.Type.MISS
                ? 1
                : Math.max(0, (hit.getLocation().distanceTo(start) - .025) / delta.length());
    }

    // Look one tick ahead to prevent interpolation through walls while the stop packet is in
    // flight.
    private void sweep() {
        Vec3 center = cue.origin().add(cue.step().scale(age));
        double fraction = clear(center, cue.step());
        if (fraction < 1) until = Math.min(until, age + fraction);
        Vec3 end = center.add(cue.step().scale(fraction));
        left = span(center, end, -1);
        right = span(center, end, 1);
    }

    // A wing brushing a floor or a doorframe shortens that side, not the entire flight.
    private double span(Vec3 from, Vec3 to, int side) {
        Vec3 tip = arc(side);
        double limit = Math.min(clear(from, tip), clear(to, tip));
        for (int i = 1; i <= 4 && i * .25 <= limit; i++) {
            if (clear(from.add(arc(side * i * .25)), cue.step()) < 1) return (i - 1) * .25;
        }
        return limit;
    }

    @Override
    public void tick() {
        if (++age >= until || !isAlive()) {
            ACTIVE.remove(this);
            remove();
        } else if (!impact) {
            sweep();
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.TERRAIN_SHEET;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partial) {
        double t = age + partial;
        if (!isAlive() || t >= until) return;
        var draw = new Facets(buffer, u, v);
        Vec3 start = cue.origin().subtract(camera.getPosition());
        if (impact) {
            burst(draw, start, t);
            return;
        }
        Vec3 center = start.add(cue.step().scale(t));
        double light = Math.min(1, (lifetime - t) * .85);
        double travel = cue.step().length() * t;
        // Build a bevel in the direction of travel and a second one across the blade.
        // A flat ribbon would all but vanish when viewed along the path by the wielder.
        int segments = detailed ? 24 : 12;
        Vec3 tip = null, top = null, bottom = null, spine = null, wake = null;
        for (int i = 0; i <= segments; i++) {
            double offset = i * 2.0 / segments - 1;
            double s = offset * (offset < 0 ? left : right);
            double taper = 1 - offset * offset;
            Vec3 a = center.add(arc(s));
            Vec3 rise = normal.scale(.16 * taper);
            Vec3 ridge = a.add(rise).subtract(forward.scale(.087 * taper));
            Vec3 b = ridge.add(normal.scale(.043 * taper));
            Vec3 c = ridge.subtract(normal.scale(.043 * taper));
            Vec3 d = a.subtract(forward.scale(.31 * taper)).add(normal.scale(.035 * taper));
            double tail = Math.min(travel * .65, .78 + .16 * Math.cos(12 * s - 1.4 * t)) * taper;
            Vec3 e = d.subtract(forward.scale(tail)).subtract(normal.scale(tail * .14));
            if (tip != null) {
                draw.strip(tip, a, b, top, GOLD, WHITE, light);
                draw.strip(tip, a, c, bottom, tint, WHITE, light);
                draw.strip(top, b, c, bottom, WHITE, GOLD, light);
                draw.strip(bottom, c, d, spine, GOLD, COPPER, light * .90);
                draw.strip(spine, d, e, wake, COPPER, 0xb63f19, light * .32);
            }
            tip = a;
            top = b;
            bottom = c;
            spine = d;
            wake = e;
        }
        if (detailed && travel > 1.55) embers(draw, center, light, t);
    }

    private void embers(Facets draw, Vec3 center, double light, double t) {
        for (int i = 0; i < 13; i++) {
            double phase = (t * .38 + i * .618) % 1;
            double s = (i - 6) * .15;
            if (s < -left || s > right) continue;
            Vec3 p =
                    center.add(arc(s))
                            .subtract(forward.scale(.27 + phase * 1.28))
                            .add(normal.scale(.12 + Math.sin(i * 17) * (.13 + phase * .26)));
            if (p.lengthSqr() < .16) continue;
            Vec3 direction = forward.subtract(edge.scale(.11 * s)).normalize();
            draw.lance(
                    p,
                    direction,
                    direction.cross(p).normalize(),
                    .17 - phase * .11,
                    .015,
                    WHITE,
                    tint,
                    light * (1 - phase));
        }
    }

    private Vec3[] sparks(int count) {
        var rays = new Vec3[count];
        var back = forward.scale(-.065);
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996;
            Vec3 delta =
                    edge.scale(Math.cos(angle) * (i % 3 == 0 ? 1.15 : .65))
                            .add(normal.scale(Math.sin(angle) * .65))
                            .subtract(forward.scale(.18 + .12 * (i % 4)));
            rays[i] = delta.scale(clear(cue.origin().add(back), delta));
        }
        return rays;
    }

    private void burst(Facets draw, Vec3 start, double t) {
        double fade = 1 - t / lifetime;
        Vec3 point = start.subtract(forward.scale(.065));
        for (Vec3 ray : rays) {
            if (ray.lengthSqr() < .01) continue;
            Vec3 tip = point.add(ray.scale(1 - .72 * fade * fade));
            Vec3 base = point.add(ray.scale(1 - fade));
            Vec3 span = ray.cross(tip).normalize().scale(.036 * fade);
            draw.strip(base, tip.add(span), tip, tip.subtract(span), WHITE, tint, fade);
        }
    }
}
