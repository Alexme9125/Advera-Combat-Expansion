package com.advera.aif;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/**
 * A short, collision-limited glide. Only this motion is admitted while normal AI travel is held.
 */
final class BreakFall {
    private final Vec3 velocity;
    private int age;
    private long lastTick = Long.MIN_VALUE;
    private int blocked;

    BreakFall(Mob mob) {
        Vec3 v = mob.getDeltaMovement();
        double scale = Math.min(1, .38 / Math.max(.01, v.horizontalDistance()));
        velocity = new Vec3(v.x * scale, v.y, v.z * scale);
    }

    private static double clearance(Mob mob) {
        var bounds = mob.getBoundingBox().deflate(.01, 0, .01);
        double dy = -3.25;
        for (var shape : mob.level().getBlockCollisions(mob, bounds.expandTowards(0, dy, 0))) {
            dy = shape.collide(Direction.Axis.Y, bounds, dy);
            if (dy == 0) break;
        }
        return -dy;
    }

    /**
     * An aerial stagger loses speed and height briefly without being turned into a forced landing.
     */
    void coast(Mob m, int duration) {
        if (age >= duration || lastTick == m.level().getGameTime()) return;
        lastTick = m.level().getGameTime();
        double t = (age + .5) / duration;
        double dy = Math.min(.08, velocity.y) * (1 - t) * .36 - .095 * Math.sin(Math.PI * t);
        move(m, Math.max(-clearance(m), dy), ImpactTravel.drift(age++, duration));
    }

    boolean land(Mob m, int boss) {
        if (lastTick == m.level().getGameTime()) return false;
        lastTick = m.level().getGameTime();
        double room = clearance(m);
        if (room <= .025) return true;
        double y = m.getY();
        double dy = ImpactTravel.drop(age, -velocity.y, room, boss);
        double carry = ImpactTravel.drift(age++, boss == 0 ? 6 : 9) * Math.min(1, room * .65);
        move(m, -dy, carry);
        blocked = y - m.getY() < .01 ? blocked + 1 : 0;
        return m.onGround() || room <= dy + .025 && clearance(m) <= .025;
    }

    boolean stalled() {
        return blocked > 8 || age >= 400;
    }

    private void move(Mob m, double dy, double carry) {
        m.fallDistance = 0;
        m.setDeltaMovement(Vec3.ZERO);
        // Let vanilla clip the complete swept body. Avoid an upward step over a wall.
        double dx = velocity.x * carry, dz = velocity.z * carry;
        if (carry > 0 && !m.level().noCollision(m, m.getBoundingBox().expandTowards(dx, 0, dz))) {
            dx = dz = 0;
        }
        m.move(MoverType.PLAYER, new Vec3(dx, dy, dz));
        m.fallDistance = 0;
    }
}
