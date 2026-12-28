package com.advera.aif.client;

import com.advera.aif.BossMotionStyle;
import com.advera.aif.ExecutionEffects.Contact;
import com.advera.aif.ExecutionEffects.Weapon;
import com.advera.aif.PoiseSnapshot;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Contact-local, depth-tested shock rings, coruscating edges and debris. */
public final class BossImpact extends Particle {
    private static final Map<Mob, PoiseImpact.Pulse> HITS = new WeakHashMap<>();
    private static final Map<Mob, Stamp> SEEN = new WeakHashMap<>();

    private record Stamp(long start, int phase) {}

    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int WHITE = 0xfffbea;

    static PoiseImpact.Pulse pulse(Mob mob) {
        var p = HITS.get(mob);
        if (p != null && mob.level().getGameTime() - p.start() >= 7) {
            HITS.remove(mob);
            return null;
        }
        return p;
    }

    static void transition(Mob mob, BossMotionScene.Motion m) {
        var view = PoiseClient.view(mob);
        if (view == null || m.age() > 7) return;
        var old = SEEN.get(mob);
        if (old != null && old.phase == m.state().phase() && old.start == view.since) return;
        SEEN.put(mob, new Stamp(view.since, m.state().phase()));
        emit(mob, m.state(), m.style(), null, null, m.down() ? 1 : .55f);
    }

    /** True only when a boss snapshot takes responsibility for the server's contact. */
    public static boolean receive(Contact cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(cue.victim()) instanceof Mob mob))
            return false;
        var state = BossClient.view(mob);
        if (state == null) return false;
        var style = BossMotionStyle.of(state.boss());
        if (style == null) return false;
        if (!(mc.level.getEntity(cue.attacker()) instanceof Player actor)) return true;
        ExecutionMotionAim.contact(actor, cue);
        var weapon = cue.weapon();
        float size = cue.finisher() ? 1.14f : .61f + .065f * Math.min(2, cue.index());
        boolean lateral =
                (weapon == Weapon.HAMMER || weapon == Weapon.GREATSWORD)
                        && (actor.isInWater()
                                || style.stroke == BossMotionStyle.Stroke.HEAVE
                                || style.stroke == BossMotionStyle.Stroke.RISE);
        float slam = lateral ? .15f : cue.compression();
        float turn =
                cue.side()
                        * (cue.piercing()
                                ? .22f
                                : weapon.quantum() && cue.finisher() ? .14f : 1 - .85f * slam);
        HITS.put(
                mob,
                new PoiseImpact.Pulse(mc.level.getGameTime(), size * weapon.impulse, turn, slam));
        emit(mob, state, style, actor, cue, size);
        return true;
    }

    private static void emit(
            Mob target,
            PoiseSnapshot state,
            BossMotionStyle style,
            Player actor,
            Contact hit,
            float force) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || target.isInvisibleTo(mc.player)) return;
        var mode = mc.options.particles().get();
        if (mode == ParticleStatus.MINIMAL) return;
        Vec3 at = state.point();
        if (at == null || at.distanceToSqr(target.position()) > 1024 || at.equals(Vec3.ZERO))
            at = target.getBoundingBox().getCenter();
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) > 38 * 38) return;
        Vec3 from =
                actor == null
                        ? target.getLookAngle().reverse()
                        : at.subtract(actor.position().add(0, 1.06, 0));
        var f = from.lengthSqr() < .0001 ? new Vec3(0, 0, 1) : from.normalize();
        boolean reduced = mode == ParticleStatus.DECREASED;
        boolean wet = target.isInWater() && style.roll != 0;
        var burst = new BossImpact(mc.level, target, at, f, style, hit, force, wet, reduced);
        mc.particleEngine.add(burst);
        if (wet) {
            for (int i = 0; i < (reduced ? 5 : 14); i++) {
                Vec3 ray = burst.ray(i * 2.39996);
                var pos = at.add(ray.scale(.27));
                mc.level.addParticle(
                        ParticleTypes.BUBBLE,
                        pos.x,
                        pos.y,
                        pos.z,
                        ray.x * .18,
                        .08 + ray.y * .13,
                        ray.z * .18);
            }
        }
    }

    private record Chip(
            Vec3 velocity, double length, double width, double gravity, int color, float life) {}

    private final BossMotionStyle style;
    private final Contact hit;
    private final Vec3 center, forward, right, up;
    private final Chip[] chips;
    private final boolean wet, heavy;
    private final float u, v, power;
    private final PoiseShockwave ground;

    private BossImpact(
            ClientLevel world,
            Mob mob,
            Vec3 point,
            Vec3 direction,
            BossMotionStyle style,
            Contact hit,
            float force,
            boolean wet,
            boolean reduced) {
        super(world, point.x, point.y, point.z);
        this.style = style;
        this.hit = hit;
        this.wet = wet;
        center = point;
        forward = direction;
        right = (Math.abs(forward.y) > .97 ? new Vec3(1, 0, 0) : UP).cross(forward).normalize();
        up = forward.cross(right).normalize();
        heavy = hit != null && hit.finisher() && hit.weapon().radius > 1.8f;
        power = force * (hit == null ? .87f : hit.weapon().impulse);
        var sprite =
                Minecraft.getInstance()
                        .getBlockRenderer()
                        .getBlockModelShaper()
                        .getParticleIcon(Blocks.WHITE_CONCRETE.defaultBlockState());
        u = (sprite.getU0() + sprite.getU1()) * .5f;
        v = (sprite.getV0() + sprite.getV1()) * .5f;
        var rng = new Random(419L * mob.getId() + world.getGameTime());
        boolean brittle =
                hit != null && hit.weapon() == Weapon.GLASS
                        || style == BossMotionStyle.SUN
                        || style == BossMotionStyle.CRAB
                        || style == BossMotionStyle.ICE_DRAGON;
        int count =
                (int)
                        ((brittle ? 34 : heavy ? 29 : hit == null ? 17 : 22)
                                * force
                                * (reduced ? .46 : 1));
        chips = new Chip[Math.max(4, count)];
        for (int i = 0; i < chips.length; i++) {
            var radial = ray(i * 2.39996 + rng.nextDouble() * .18);
            var motion =
                    radial.add(forward.scale(.22 - rng.nextDouble() * .84))
                            .add(0, wet ? .44 : .23, 0)
                            .normalize()
                            .scale((.13 + rng.nextDouble() * .28) * power * (wet ? .58 : 1));
            int tint = i % 4 == 0 ? WHITE : i % 3 == 0 && hit != null ? hit.color() : style.color;
            chips[i] =
                    new Chip(
                            motion,
                            .08 + rng.nextDouble() * .21,
                            brittle ? .055 : .018,
                            wet ? -.008 : .032 + rng.nextDouble() * .009,
                            tint,
                            5 + rng.nextInt(8));
        }
        ground =
                heavy
                                && !wet
                                && style.stroke != BossMotionStyle.Stroke.HEAVE
                                && style.stroke != BossMotionStyle.Stroke.RISE
                                && Math.abs(point.y - mob.getY()) < 2.4
                        ? PoiseShockwave.at(
                                world,
                                mob,
                                new Vec3(point.x, mob.getY(), point.z),
                                new Vec3(forward.x, 0, forward.z).normalize(),
                                hit.weapon(),
                                reduced,
                                rng)
                        : null;
        hasPhysics = false;
        lifetime = wet ? 15 : 13;
        setBoundingBox(new AABB(center, center).inflate(5));
    }

    private Vec3 ray(double angle) {
        return right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.TERRAIN_SHEET;
    }

    @Override
    public void tick() {
        if (++age >= lifetime) {
            remove();
            return;
        }
        if (ground != null) ground.tick(level, age);
    }

    private void ring(PoiseImpact.Facets draw, Vec3 origin, double t, double size, int tint) {
        if (t < 0 || t >= 1) return;
        double radius = (.09 + size * (1 - (1 - t) * (1 - t))) * power;
        double width = (wet ? .069 : .041) * power * (1 - t);
        var base = origin.add(forward.scale(-.17 * t));
        Vec3 last = right;
        for (int i = 1; i <= 32; i++) {
            var curr = ray(i * Math.PI / 16);
            if (!wet || i % 4 != 0)
                draw.strip(
                        base.add(last.scale(radius)),
                        base.add(curr.scale(radius)),
                        base.add(curr.scale(radius - width)),
                        base.add(last.scale(radius - width)),
                        tint,
                        WHITE,
                        1 - t);
            last = curr;
        }
    }

    @Override
    public void render(VertexConsumer sink, Camera camera, float partial) {
        var draw = new PoiseImpact.Facets(sink, u, v);
        Vec3 origin = center.subtract(camera.getPosition());
        double t = age + partial;
        if (ground != null) ground.render(draw, camera.getPosition(), t);
        ring(draw, origin, t / (wet ? 10 : 6), heavy ? 1.18 : .92, style.color);
        if (heavy || wet || style == BossMotionStyle.SUN)
            ring(draw, origin, (t - 1.4) / (wet ? 10 : 6), .81, style.color);
        if (t < 4 && hit != null) {
            double spark = 1 - t / 4;
            double arc = hit.side();
            double tilt =
                    switch (hit.weapon()) {
                        case HAMMER, GREATSWORD ->
                                wet
                                                || style.stroke == BossMotionStyle.Stroke.HEAVE
                                                || style.stroke == BossMotionStyle.Stroke.RISE
                                        ? .06
                                        : 1.4;
                        case AXE, TOOL -> -1.1;
                        case DUAL_SWORD -> hit.finisher() ? -1.06 : -.75;
                        case QUANTUM, DUAL_QUANTUM, ENERGY_RED -> Math.toRadians(hit.cutAngle());
                        case LONGSWORD -> hit.finisher() ? .85 : 0;
                        case KATANA, SWORD ->
                                style.stroke == BossMotionStyle.Stroke.LIFT ? .72 : .09;
                        default -> .69;
                    };
            var axis = hit.piercing() ? forward : ray(arc * tilt);
            var cross = hit.piercing() ? right : ray(arc * tilt + Math.PI * .5);
            draw.lance(
                    origin,
                    axis,
                    cross,
                    (.55 + .72 * hit.weapon().reach) * power,
                    .082 * power * spark,
                    WHITE,
                    hit.color(),
                    spark);
            if (hit.piercing())
                draw.lance(
                        origin,
                        axis,
                        up,
                        .96 * power,
                        .07 * power * spark,
                        WHITE,
                        style.color,
                        spark);
        }
        for (var chip : chips) {
            if (t >= chip.life) continue;
            double fade = 1 - t / chip.life;
            var at =
                    origin.add(chip.velocity.scale((1 - Math.exp(-.22 * t)) / .22))
                            .add(0, -.5 * chip.gravity * t * t, 0);
            var axis = chip.velocity.add(0, -chip.gravity * t, 0).normalize();
            draw.lance(
                    at,
                    axis,
                    axis.cross(at).normalize(),
                    chip.length * fade,
                    chip.width * fade,
                    WHITE,
                    chip.color,
                    fade);
        }
    }
}
