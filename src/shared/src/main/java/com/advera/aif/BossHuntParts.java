package com.advera.aif;

import static com.advera.aif.BossAccess.*;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Native parts are authoritative. Single-box bosses use the actual contact ray and body facing. */
final class BossHuntParts {
    private BossHuntParts() {}

    enum Zone {
        HEAD,
        NECK,
        ROOT,
        WING,
        TAIL,
        TIP,
        BODY,
        STUMP
    }

    record Contact(Zone zone, double front, double side, double height, boolean close) {
        boolean head() {
            return zone == Zone.HEAD || zone == Zone.NECK;
        }

        boolean flank() {
            return front < .35;
        }

        boolean arm() {
            return Math.abs(side) > .3 && height < .82;
        }

        boolean chest() {
            return front > 0 && height >= .22 && height < .86;
        }
    }

    private static boolean valid(Mob mob, Entity e) {
        return e != null
                && e != mob
                && !e.isRemoved()
                && e.level() == mob.level()
                && e.isAlive()
                && mob.distanceToSqr(e) < 4096;
    }

    private static Entity named(Mob mob, String field) {
        return get(mob, field) instanceof Entity e && valid(mob, e) ? e : null;
    }

    static Entity best(Mob mob, ServerPlayer player) {
        int id = BossCatalog.id(mob);
        if (id == 37 && get(mob, "headBoxes") instanceof Entity[] heads) {
            int count = num(mob, "getHeadCount"), severed = num(mob, "getSeveredHead", -1);
            Entity best = null;
            double score = Double.POSITIVE_INFINITY;
            for (Entity e : heads) {
                if (!valid(mob, e)) continue;
                int index = num(e, "headIndex", -1);
                if (index < 0 || index >= count || index == severed) continue;
                double value =
                        (bool(e, "neck") ? 0 : 2)
                                + (player == null
                                        ? index
                                        : player.distanceToSqr(e)
                                                + (player.hasLineOfSight(e) ? 0 : 4096));
                if (value < score) {
                    score = value;
                    best = e;
                }
            }
            return best;
        }
        if (id == 36 && get(mob, "segments") instanceof Entity[] segments) {
            for (int j = Math.min(segments.length - 1, 3); j >= 0; j--)
                if (valid(mob, segments[j])) return segments[j];
        }
        if (id == 16 || id >= 31 && id <= 33) {
            Entity head = named(mob, "headPart");
            if (head != null && (player == null || player.hasLineOfSight(head))) return head;
            Entity neck = named(mob, "neckPart");
            return neck != null ? neck : head;
        }
        return null;
    }

    static Zone region(Mob mob, Entity part) {
        if (part == null || part == mob) return Zone.BODY;
        if (part == get(mob, "headPart")) return Zone.HEAD;
        if (part == get(mob, "neckPart")) return Zone.NECK;
        if (part == get(mob, "tail4Part")) return Zone.TIP;
        if (part == get(mob, "leftWingUpperPart") || part == get(mob, "rightWingUpperPart"))
            return Zone.ROOT;
        if (part == get(mob, "leftWingLowerPart") || part == get(mob, "rightWingLowerPart"))
            return Zone.WING;
        int index = num(part, "headIndex", -1);
        if (index >= 0) {
            if (index >= num(mob, "getHeadCount") || index == num(mob, "getSeveredHead", -1))
                return Zone.STUMP;
            return bool(part, "neck") ? Zone.NECK : Zone.HEAD;
        }
        if (get(mob, "segments") instanceof Entity[] parts)
            for (int i = 0; i < parts.length; i++)
                if (parts[i] == part) return i > 3 ? Zone.TAIL : i >= 2 ? Zone.HEAD : Zone.NECK;
        return Zone.TAIL;
    }

    static Vec3 ahead(Mob mob) {
        return Vec3.directionFromRotation(0, mob.yBodyRot);
    }

    static Contact read(Mob mob, ServerPlayer player, DamageSource source, Entity part) {
        boolean close = source.getDirectEntity() == player;
        Vec3 eye = close ? player.getEyePosition() : source.getSourcePosition();
        if (eye == null) eye = player.getEyePosition();
        Vec3 forward = ahead(mob);
        Vec3 delta = eye.subtract(mob.position()).multiply(1, 0, 1).normalize();
        double face = forward.dot(delta);
        double side = forward.x * delta.z - forward.z * delta.x;
        Vec3 impact = eye;
        if (close) {
            Vec3 end =
                    eye.add(
                            player.getLookAngle()
                                    .scale(eye.distanceTo(mob.position()) + mob.getBbWidth()));
            impact = mob.getBoundingBox().clip(eye, end).orElse(eye);
        }
        double height = (impact.y - mob.getY()) / Math.max(.1, mob.getBbHeight());
        return new Contact(region(mob, part), face, side, height, close);
    }

    static Vec3 point(Mob mob, ServerPlayer player) {
        int id = BossCatalog.id(mob);
        Entity part = best(mob, player);
        Vec3 center = part == null ? mob.position() : part.getBoundingBox().getCenter();
        double height = Math.min(1.25, mob.getBbHeight() * .46);
        if (part != null)
            return new Vec3(
                    center.x,
                    Math.max(mob.getY() + .25, Math.min(mob.getY() + height, center.y)),
                    center.z);
        double radius = mob.getBbWidth() * .38;
        Vec3 forward = ahead(mob);
        double sign =
                player != null
                                && forward.x * (player.getZ() - center.z)
                                                - forward.z * (player.getX() - center.x)
                                        < 0
                        ? -1
                        : 1;
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(sign * radius);
        Vec3 origin = center.add(0, height, 0);
        return switch (id) {
            case 12, 15, 16, 17, 26, 31, 32, 33, 36 -> origin.add(forward.scale(radius));
            case 34 ->
                    bool(mob, "isBlinded") ? origin.add(forward.scale(radius)) : origin.add(side);
            case 35 -> origin.subtract(forward.scale(radius));
            case 23, 25, 30, 38 -> origin.add(side);
            default -> null;
        };
    }
}
