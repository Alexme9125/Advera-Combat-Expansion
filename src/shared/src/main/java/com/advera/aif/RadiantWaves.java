package com.advera.aif;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Short-lived, server-authoritative crescents. Each blade has its own first contact. */
final class RadiantWaves {
    private static final String SWORD = "avera:radiant_copper_sword";
    private static final int TICKS = 10;
    private static final double SPEED = 1.2;
    private static final List<Flight> FLIGHTS = new ArrayList<>();
    private static final Map<ServerPlayer, Long> READY = new WeakHashMap<>();
    private static int serial;

    private RadiantWaves() {}

    static boolean sword(ItemStack stack) {
        return !stack.isEmpty() && SWORD.equals(PoiseWeapon.id(stack));
    }

    static void clear() {
        FLIGHTS.clear();
        READY.clear();
    }

    static void leave(ServerPlayer player) {
        READY.remove(player);
        FLIGHTS.removeIf(f -> f.owner == player);
    }

    static void tick() {
        // A hit may synchronously trigger another mod's attack. Advance only the original list.
        for (int i = FLIGHTS.size() - 1; i >= 0; i--) {
            if (FLIGHTS.get(i).advance()) FLIGHTS.remove(i);
        }
    }

    private static boolean available(ServerPlayer player) {
        return player.isAlive()
                && !player.isRemoved()
                && !player.isSpectator()
                && !PoiseCombat.held(player);
    }

    /** A client can only report a missed vanilla attack, never a weapon, aim, target or damage. */
    static void swingInAir(ServerPlayer player) {
        if (player == null || !sword(player.getMainHandItem()) || !canSwing(player)) return;
        if (player.pick(PoisePlatform.reach(player), 1, false).getType() != HitResult.Type.MISS)
            return;
        vanilla(player);
    }

    static void vanilla(ServerPlayer player) {
        if (!sword(player.getMainHandItem()) || !canSwing(player)) return;
        long now = player.serverLevel().getGameTime();
        READY.put(
                player,
                now + Math.max(1, (int) Math.ceil(player.getCurrentItemAttackStrengthDelay())));
        fire(player, InteractionHand.MAIN_HAND, 34, false);
    }

    private static boolean canSwing(ServerPlayer player) {
        return available(player)
                && !PoiseWeapon.battle(player)
                && !player.isUsingItem()
                && player.serverLevel().getGameTime() >= READY.getOrDefault(player, Long.MIN_VALUE)
                && player.getAttackStrengthScale(.5f) >= .9f;
    }

    /** Invoked at the first active frame of a real attack phase, before melee target iteration. */
    static void strike(ServerPlayerPatch patch, AttackAnimation attack, InteractionHand hand) {
        var player = patch.getOriginal();
        if (!available(player)) return;
        var id = attack.getAccessor().registryName();
        if (id == null || !id.getNamespace().equals("epicfight")) return;
        if (attack == Animations.SWORD_DUAL_AUTO3.get()) {
            // Both colliders belong to a single MAIN_HAND phase, including in mixed pairs.
            if (sword(player.getMainHandItem())) fire(player, InteractionHand.MAIN_HAND, 40, true);
            if (sword(player.getOffhandItem())) fire(player, InteractionHand.OFF_HAND, -40, true);
            return;
        }
        if (!sword(player.getItemInHand(hand))) return;
        int tilt =
                switch (id.getPath()) {
                    case "biped/combat/sword_auto1", "biped/combat/sword_dual_auto1" -> 36;
                    case "biped/combat/sword_auto2", "biped/combat/sword_dual_auto2" -> -36;
                    case "biped/combat/sword_auto3",
                            "biped/combat/sword_airslash",
                            "biped/combat/sword_dual_airslash" ->
                            76;
                    case "biped/combat/sword_dash",
                            "biped/combat/sword_dual_dash",
                            "biped/skill/sweeping_edge",
                            "biped/skill/dancing_edge" ->
                            12;
                    default -> 0;
                };
        if (tilt != 0) fire(player, hand, tilt, false);
    }

    private static void fire(ServerPlayer owner, InteractionHand hand, int tilt, boolean paired) {
        var origin = owner.getEyePosition().subtract(0, owner.getEyeHeight() * .24, 0);
        var direction = owner.getLookAngle().normalize();
        // Separate the edges a little, keeping both centre paths on a single aimed target.
        Vec3 right = new Vec3(0, 1, 0).cross(direction).normalize();
        if (right.lengthSqr() < .01) right = new Vec3(1, 0, 0);
        if (paired)
            origin = origin.add(right.scale(hand == InteractionHand.MAIN_HAND ? .10 : -.10));
        if (owner.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) tilt = -tilt;
        var cue = new WaveCue(++serial, origin, direction.scale(SPEED), tilt, TICKS);
        var flight =
                new Flight(
                        owner,
                        cue,
                        right,
                        paired || Math.abs(tilt) == 36 || Math.abs(tilt) == 76 && owner.onGround());
        FLIGHTS.add(flight);
        flight.send(cue);
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_WAVE] launch={} hand={} tilt={} origin={} direction={}",
                    cue.id(),
                    hand,
                    tilt,
                    origin,
                    direction);
    }

    private static final class Flight {
        final ServerPlayer owner;
        final ServerLevel world;
        WaveCue launch;
        final boolean reflect;
        final Vec3 fired;
        Vec3 cursor;
        boolean bounced;
        final Vec3[] edge = new Vec3[9];
        int age;

        Flight(ServerPlayer owner, WaveCue cue, Vec3 right, boolean ground) {
            this.owner = owner;
            world = owner.serverLevel();
            launch = cue;
            fired = cursor = cue.origin();
            reflect = ground && owner.isShiftKeyDown() && Manual.PRISM.worn(owner);
            var forward = cue.step().normalize();
            double angle = Math.toRadians(cue.tilt());
            var axis =
                    right.scale(Math.cos(angle)).add(forward.cross(right).scale(Math.sin(angle)));
            for (int i = 0; i < edge.length; i++) {
                double u = (i - 4) * .25;
                edge[i] = axis.scale(1.05 * u).subtract(forward.scale(.55 * u * u));
            }
        }

        void send(WaveCue cue) {
            for (ServerPlayer viewer : world.players()) {
                if (viewer.position().distanceToSqr(launch.origin()) <= 48 * 48)
                    PoiseSync.wave(viewer, cue);
            }
        }

        boolean canHit(LivingEntity victim) {
            if (victim == owner
                    || !victim.isAlive()
                    || !victim.isPickable()
                    || victim.isSpectator()
                    || owner.isAlliedTo(victim)
                    || victim.isAlliedTo(owner)
                    || victim.isPassengerOfSameVehicle(owner)) return false;
            if (victim instanceof Player other && !owner.canHarmPlayer(other)) return false;
            if (victim instanceof OwnableEntity pet
                    && (owner.getUUID().equals(pet.getOwnerUUID())
                            || pet.getOwner() != null && owner.isAlliedTo(pet.getOwner())))
                return false;
            return true;
        }

        private HitResult block(Vec3 from, Vec3 to) {
            return world.clip(
                    new ClipContext(
                            from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        }

        // Sweep the full arc every tick. Its tips follow the centre by .55 blocks.
        boolean advance() {
            age++;
            return advance(SPEED);
        }

        private boolean advance(double distance) {
            Vec3 step = launch.step();
            Vec3 from = cursor;
            Vec3 to = from.add(step.normalize().scale(distance));
            if (owner.level() != world
                    || owner.isRemoved()
                    || !world.hasChunkAt(net.minecraft.core.BlockPos.containing(to))) return true;
            HitResult wall = block(from, to);
            double best =
                    wall.getType() == HitResult.Type.MISS
                            ? Double.POSITIVE_INFINITY
                            : wall.getLocation().distanceTo(from);
            Vec3 contact = wall.getLocation();
            LivingEntity closest = null;
            var nearby =
                    world.getEntitiesOfClass(
                            LivingEntity.class, new AABB(from, to).inflate(1.2), this::canHit);
            for (var mob : nearby) {
                AABB bounds = mob.getBoundingBox().inflate(.09);
                for (var offset : edge) {
                    Vec3 a = from.add(offset), b = to.add(offset);
                    Vec3 point = bounds.contains(a) ? a : bounds.clip(a, b).orElse(null);
                    if (point == null) continue;
                    double dist = a.distanceTo(point);
                    if (dist >= best) continue;
                    // A wing reaching around a corner still needs an unobstructed path.
                    if (block(launch.origin(), point).getType() != HitResult.Type.MISS) continue;
                    closest = mob;
                    best = dist;
                    contact = point;
                }
            }
            cursor = to;
            if (!Double.isFinite(best)) return age >= TICKS;
            if (closest == null
                    && reflect
                    && !bounced
                    && wall instanceof net.minecraft.world.phys.BlockHitResult face
                    && !face.isInside()
                    && face.getDirection().getAxis().isHorizontal()
                    && world.getBlockState(face.getBlockPos())
                            .isCollisionShapeFullBlock(world, face.getBlockPos())) {
                Vec3 normal = Vec3.atLowerCornerOf(face.getDirection().getNormal());
                double incidence = normal.dot(step.normalize());
                if (incidence < -.01 && incidence > -.9999) {
                    bounced = true;
                    send(new WaveCue(launch.id(), contact, step, launch.tilt(), 0));
                    Vec3 outgoing = step.subtract(normal.scale(2 * step.dot(normal)));
                    cursor = contact.add(outgoing.normalize().scale(.0001));
                    for (int k = 0; k < edge.length; k++)
                        edge[k] = edge[k].subtract(normal.scale(2 * edge[k].dot(normal)));
                    double left = Math.max(0, distance - best - .0001);
                    launch =
                            new WaveCue(
                                    ++serial,
                                    cursor,
                                    outgoing,
                                    -launch.tilt(),
                                    Math.max(1, TICKS - age + 1));
                    send(launch);
                    return left > .0001 ? advance(left) : age >= TICKS;
                }
            }
            if (closest != null) {
                float before = closest.getHealth() + closest.getAbsorptionAmount();
                boolean hidden =
                        bounced
                                && block(fired, closest.getBoundingBox().getCenter()).getType()
                                        != HitResult.Type.MISS;
                Mob hostile =
                        closest instanceof Mob m && PoiseTargets.eligible(m, owner) ? m : null;
                WaveDamage.hit(closest, owner);
                if (hostile != null
                        && closest.getHealth() + closest.getAbsorptionAmount() < before) {
                    if (fired.distanceToSqr(contact) >= 25)
                        ManualRewards.give(owner, Manual.PRISM, hostile);
                    if (hidden) ManualRewards.complete(owner, Manual.PRISM);
                }
                if (Boolean.getBoolean("aif.audit"))
                    Fighters.LOG.info(
                            "[AIF_WAVE] hit={} target={} lost={} distance={}",
                            launch.id(),
                            closest.getId(),
                            before - closest.getHealth() - closest.getAbsorptionAmount(),
                            launch.origin().distanceTo(contact));
            }
            send(new WaveCue(launch.id(), contact, step, launch.tilt(), 0));
            return true;
        }
    }
}
