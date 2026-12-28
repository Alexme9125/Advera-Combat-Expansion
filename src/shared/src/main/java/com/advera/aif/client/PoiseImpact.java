package com.advera.aif.client;

import com.advera.aif.ExecutionEffects.Contact;
import com.advera.aif.ExecutionEffects.Weapon;
import com.advera.aif.ExecutionReach;
import com.advera.aif.SaberLight;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One short-lived client effect for each server-confirmed contact. Uses the terrain particle sheet
 * and the world's depth test, including when the camera moves during a finisher.
 */
public final class PoiseImpact extends Particle {
    static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Map<LivingEntity, Pulse> PULSES = new WeakHashMap<>();
    private static final int HOT = 0xfff7d7;
    private static final int ICE = 0xf3ffff;

    private final Vec3 impact, forward, right, edge;
    private final Weapon weapon;
    private final float strength, u, v;
    private final Chip[] chips;
    private final PoiseShockwave wave;
    private final boolean glass, piercing;
    private final int bright, tint;

    /** Damp the recoil over seven game ticks. A second contact replaces the previous pulse. */
    record Pulse(long start, float magnitude, float side, float down) {
        float amplitude(long now, float partial) {
            float t = now - start + partial;
            if (t < 0 || t >= 7) return 0;
            // A heavy contact buries the body first. Let it spring back later than a cut.
            float x = t - (.54f + .38f * down);
            return magnitude
                    * (float)
                            (Math.cos(x * (1.29f - .37f * down))
                                    * Math.exp(-(.58f - .18f * down) * Math.max(0, x)))
                    * Mth.clamp(7 - t, 0, 1);
        }
    }

    static Pulse pulse(LivingEntity target, long now) {
        var pulse = PULSES.get(target);
        if (pulse != null && (now < pulse.start || now - pulse.start >= 7)) {
            PULSES.remove(target);
            return null;
        }
        return pulse;
    }

    /** Entered by the clientbound channel on the game thread, never from a render callback. */
    public static void receive(Contact cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(cue.attacker()) instanceof Player actor))
            return;
        ExecutionMotionAim.contact(actor, cue);
        if (mc.player == null
                || !(mc.level.getEntity(cue.victim()) instanceof Mob victim)
                || victim.isInvisibleTo(mc.player)) return;
        Weapon weapon = cue.weapon();
        float strength = cue.finisher() ? 1f : .58f + .07f * Math.min(2, cue.index());
        int side = cue.side();
        float lateral =
                cue.piercing()
                        ? .12f
                        : switch (weapon) {
                            case HAMMER, GREATSWORD, SPEAR -> .15f;
                            case ENERGY_RED -> cue.finisher() ? .91f : .08f;
                            case QUANTUM, DUAL_QUANTUM -> cue.finisher() ? .14f : 1.05f;
                            case DUAL_DAGGER -> cue.finisher() ? .1f : 1;
                            case DUAL_SWORD -> cue.finisher() ? .42f : 1;
                            case DAGGER, KATANA -> 1;
                            default -> .62f;
                        };
        float down = cue.compression();
        PULSES.put(
                victim,
                new Pulse(mc.level.getGameTime(), strength * weapon.impulse, side * lateral, down));
        var setting = mc.options.particles().get();
        if (setting == ParticleStatus.MINIMAL) return;
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(victim.position())
                > 34 * 34) return;
        var particle =
                new PoiseImpact(
                        mc.level,
                        actor,
                        victim,
                        cue,
                        side,
                        strength,
                        setting == ParticleStatus.DECREASED);
        mc.particleEngine.add(particle);
        if (Boolean.getBoolean("aif.audit"))
            LogUtils.getLogger()
                    .info(
                            "[AIF_IMPACT] victim={} weapon={} hit={} terminal={} chips={} wave={} redBlade={} otherRed={} leftLead={}",
                            victim.getId(),
                            cue.weapon(),
                            cue.index(),
                            cue.last(),
                            particle.chips.length,
                            particle.wave == null ? 0 : particle.wave.radius,
                            cue.redBlade(),
                            cue.otherRed(),
                            cue.leftLead());
    }

    private PoiseImpact(
            ClientLevel world,
            Player actor,
            Mob victim,
            Contact cue,
            int side,
            float strength,
            boolean reduced) {
        super(world, victim.getX(), victim.getY(), victim.getZ());
        this.strength = strength;
        weapon = cue.weapon();
        glass = weapon == Weapon.GLASS && cue.last();
        piercing = cue.piercing();
        tint = cue.color();
        bright =
                cue.redBlade()
                        ? SaberLight.RED.edge
                        : glass
                                        || weapon == Weapon.ENERGY
                                        || weapon.quantum()
                                        || weapon == Weapon.KATANA
                                ? ICE
                                : HOT;
        impact = ExecutionReach.point(actor, victim);
        Vec3 direction = victim.position().subtract(actor.position()).multiply(1, 0, 1);
        forward =
                direction.lengthSqr() > .0001
                        ? direction.normalize()
                        : new Vec3(
                                -Mth.sin(actor.getYRot() * Mth.DEG_TO_RAD),
                                0,
                                Mth.cos(actor.getYRot() * Mth.DEG_TO_RAD));
        right = new Vec3(forward.z, 0, -forward.x);
        // Strike angle in the vertical plane through the receiver.
        double pitch =
                Math.toRadians(
                        switch (weapon) {
                            case DAGGER -> -66;
                            case DUAL_DAGGER -> -40;
                            case SWORD -> cue.last() ? -21 : 40;
                            case DUAL_SWORD -> cue.finisher() ? -61 : -43;
                            case KATANA -> 7;
                            case LONGSWORD -> cue.finisher() ? 49 : 0;
                            case SPEAR -> 4;
                            case AXE -> -60;
                            case GREATSWORD -> -76;
                            case HAMMER -> -88;
                            case FIST -> cue.last() ? 33 : 8;
                            case TOOL -> -73;
                            case ENERGY -> 31;
                            case QUANTUM, DUAL_QUANTUM, ENERGY_RED -> cue.cutAngle();
                            case GLASS -> 20;
                        });
        edge = right.scale(side * Math.cos(pitch)).add(UP.scale(Math.sin(pitch)));
        Random rng =
                new Random(
                        31L * victim.getId()
                                + 257L * actor.getId()
                                + cue.index() * 151L
                                + weapon.ordinal());
        Vec3 base = new Vec3(impact.x, victim.getY(), impact.z);
        wave =
                cue.finisher() && weapon.radius > 0 && cue.compression() > .6f
                        ? PoiseShockwave.at(world, victim, base, forward, weapon, reduced, rng)
                        : null;
        // A single opaque texel supplies the terrain format's UVs. Shapes, colour gradients
        // and animation are generated here; no custom texture or texture pack is required.
        var sprite =
                Minecraft.getInstance()
                        .getBlockRenderer()
                        .getBlockModelShaper()
                        .getParticleIcon(Blocks.WHITE_CONCRETE.defaultBlockState());
        u = (sprite.getU0() + sprite.getU1()) * .5f;
        v = (sprite.getV0() + sprite.getV1()) * .5f;
        int count =
                glass
                        ? 36
                        : weapon == Weapon.HAMMER
                                ? 27
                                : weapon == Weapon.GREATSWORD
                                        ? 25
                                        : weapon == Weapon.FIST ? 13 : 17;
        chips = new Chip[Math.max(4, Math.round(count * strength * (reduced ? .5f : 1)))];
        for (int i = 0; i < chips.length; i++) chips[i] = chip(rng, i);
        lifetime = glass ? 16 : wave != null ? 11 : 8;
        hasPhysics = false;
        setBoundingBox(new AABB(impact, impact).inflate(Math.max(2.2, weapon.radius + .6)));
    }

    private record Chip(
            Vec3 velocity,
            Vec3 spread,
            double length,
            double width,
            double turn,
            int life,
            int color) {}

    private Chip chip(Random rng, int i) {
        double phase = i * 2.399963 + rng.nextDouble() * .29;
        double lateral = Math.cos(phase), vertical = Math.sin(phase);
        Vec3 axis;
        if (glass) {
            axis =
                    right.scale(lateral)
                            .add(UP.scale(vertical * .76 + .47))
                            .add(forward.scale(rng.nextDouble() * 1.4 - .45));
        } else if (piercing || weapon == Weapon.FIST) {
            axis =
                    forward.scale(.75 + rng.nextDouble() * .8)
                            .add(right.scale(lateral * .72))
                            .add(UP.scale(vertical * .69));
        } else if (weapon == Weapon.HAMMER
                || weapon == Weapon.GREATSWORD
                || weapon == Weapon.TOOL) {
            axis =
                    right.scale(lateral)
                            .add(forward.scale(vertical))
                            .add(UP.scale(.12 + rng.nextDouble() * 1.48));
        } else {
            double along = rng.nextDouble() * 1.6 - .24;
            axis =
                    edge.scale(along)
                            .add(forward.scale(.16 + .65 * rng.nextDouble()))
                            .add(right.scale(lateral * .65))
                            .add(UP.scale(vertical * .83 + .09));
        }
        axis = axis.normalize();
        Vec3 spread = axis.cross(Math.abs(axis.y) > .95 ? right : UP).normalize();
        double speed = (.12 + rng.nextDouble() * .28) * (.73 + .27 * strength);
        if (glass) speed *= .98;
        double size = (.08 + .14 * rng.nextDouble()) * strength;
        int color =
                glass
                        ? switch (i % 4) {
                            case 0 -> 0x75ccef;
                            case 1 -> 0xc6fffa;
                            case 2 -> 0xb4d9ff;
                            default -> 0xe5f9ff;
                        }
                        : i % 4 == 0 ? bright : tint;
        return new Chip(
                axis.scale(speed),
                spread,
                size * (glass ? 1.24 : 1.72),
                size * (glass ? .59 : .108),
                phase,
                glass ? 10 + rng.nextInt(6) : 4 + rng.nextInt(4),
                color);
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
        if (wave != null) wave.tick(level, age);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partial) {
        double t = age + partial;
        Vec3 origin = impact.subtract(camera.getPosition());
        var draw = new Facets(buffer, u, v);
        if (wave != null) wave.render(draw, camera.getPosition(), t);
        if (t < 3.6) {
            double brightness = Math.pow(1 - t / 3.6, .92) * strength;
            if (piercing || weapon == Weapon.FIST) {
                draw.lance(
                        origin,
                        forward,
                        right,
                        weapon.reach * strength,
                        .047 * strength,
                        bright,
                        tint,
                        brightness);
                draw.lance(
                        origin,
                        forward,
                        UP,
                        weapon.reach * strength,
                        .052 * strength,
                        bright,
                        tint,
                        brightness);
            } else if (weapon != Weapon.HAMMER && !glass) {
                cut(draw, origin, edge, brightness, t, bright, tint);
            }
            for (int k = 0; k < 4; k++) {
                double angle = k * Math.PI / 4 + .17;
                Vec3 ray = right.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
                // Present the thin spark edge-on to neither side spectators nor the attacker's
                // camera.
                Vec3 normal = ray.cross(origin).normalize();
                double length =
                        (k % 2 == 0 ? .65 : .39)
                                * weapon.impulse
                                * strength
                                * (1 - t * .18)
                                * (glass ? 1.38 : 1);
                draw.lance(
                        origin, ray, normal, length, .073 * brightness, bright, tint, brightness);
            }
        }
        for (Chip chip : chips) {
            if (t >= chip.life) continue;
            double fade = Math.min(1.0, (chip.life - t) / 3.1);
            double a = t + .55;
            Vec3 center =
                    origin.add(chip.velocity.scale(a * (1 - .022 * a)))
                            .add(0, -(glass ? .016 : .011) * a * a, 0);
            if (center.lengthSqr() < .125) continue;
            Vec3 axis = chip.velocity.add(0, -.025 * a, 0).normalize();
            Vec3 normal = axis.cross(chip.spread).normalize();
            if (glass) {
                double spin = chip.turn + t * (.46 + .17 * Math.sin(chip.turn));
                Vec3 side = chip.spread.scale(Math.cos(spin)).add(normal.scale(Math.sin(spin)));
                Vec3 apex = center.add(axis.scale(chip.length));
                Vec3 root = center.subtract(axis.scale(chip.length * .58));
                Vec3 facet = root.add(side.scale(chip.width));
                Vec3 ridge = root.add(axis.cross(side).scale(chip.width * .42));
                draw.strip(apex, facet, ridge, apex, bright, chip.color, .9 * fade);
                draw.strip(
                        apex,
                        ridge,
                        root.subtract(side.scale(chip.width * .75)),
                        apex,
                        chip.color,
                        0x539ce0,
                        .83 * fade);
            } else {
                Vec3 normalToEye = axis.cross(center).normalize();
                draw.lance(
                        center,
                        axis,
                        normalToEye,
                        chip.length * fade,
                        chip.width * fade,
                        bright,
                        chip.color,
                        fade);
            }
        }
    }

    private void cut(
            Facets draw, Vec3 point, Vec3 axis, double light, double t, int hot, int color) {
        // A tapered streak follows the blade's plane, distinct from the flying sparks.
        Vec3 normal = axis.cross(forward).normalize();
        double width =
                weapon == Weapon.KATANA
                        ? .025
                        : (weapon == Weapon.ENERGY || weapon.quantum()) ? .063 : .044;
        double length = weapon.reach * strength * (.78 + .18 * t);
        Vec3 last = null, inner = null;
        for (int i = 0; i <= 12; i++) {
            double s = (i - 6) / 6.0;
            double h = 1 - s * s;
            Vec3 tip =
                    point.add(axis.scale(length * s))
                            .add(forward.scale(.26 * h - .14))
                            .add(normal.scale(.13 * h));
            Vec3 base = tip.subtract(normal.scale(width * h * strength));
            if (last != null) draw.strip(last, tip, base, inner, hot, color, light);
            inner = base;
            last = tip;
        }
    }

    /** Two-sided coloured geometry emitted into the existing terrain particle batch. */
    record Facets(VertexConsumer buffer, float u, float v) {
        void lance(
                Vec3 point,
                Vec3 axis,
                Vec3 side,
                double length,
                double width,
                int core,
                int edge,
                double alpha) {
            Vec3 tip = point.add(axis.scale(length)),
                    tail = point.subtract(axis.scale(length * .64));
            Vec3 span = side.scale(width);
            strip(tail, point.add(span), tip, point.subtract(span), edge, core, alpha);
        }

        void strip(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int inner, int outer, double alpha) {
            if (alpha < .08) return;
            int opacity = (int) (255 * Math.min(1, alpha)) << 24;
            int hot = opacity | inner, cool = opacity | outer;
            PoiseCanvas.vertex(buffer, a, u, v, hot);
            PoiseCanvas.vertex(buffer, b, u, v, hot);
            PoiseCanvas.vertex(buffer, c, u, v, cool);
            PoiseCanvas.vertex(buffer, d, u, v, cool);
            PoiseCanvas.vertex(buffer, d, u, v, cool);
            PoiseCanvas.vertex(buffer, c, u, v, cool);
            PoiseCanvas.vertex(buffer, b, u, v, hot);
            PoiseCanvas.vertex(buffer, a, u, v, hot);
        }
    }
}
