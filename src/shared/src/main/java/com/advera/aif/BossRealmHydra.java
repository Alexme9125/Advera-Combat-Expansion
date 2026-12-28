package com.advera.aif;

import static com.advera.aif.BossAccess.bool;
import static com.advera.aif.BossAccess.get;
import static com.advera.aif.BossAccess.num;

import java.util.ArrayDeque;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;

/**
 * A part callback wraps Hydra.attackEntityFromPart. Its actual damage accumulator is updated after
 * super.hurt.
 */
final class BossRealmHydra {
    private record Contact(DamageSource source, Object head, int before, boolean mouth) {}

    private final ArrayDeque<Contact> pending = new ArrayDeque<>();
    private Object last, selected;
    private boolean held;
    private Object lowering;
    private long started;
    private double headY;
    private boolean settled;

    boolean ready() {
        return settled;
    }

    private static Object[] heads(Mob m) {
        return get(m, "hc") instanceof Object[] h ? h : new Object[0];
    }

    private static Entity entity(Object h) {
        return get(h, "headEntity") instanceof Entity e ? e : null;
    }

    static boolean alive(Object h) {
        return h instanceof BossRealm.Head
                && bool(h, "isActive")
                && !bool(h, "isDead")
                && num(h, "getDamageTaken") <= 120
                && entity(h) != null
                && !entity(h).isRemoved();
    }

    void track(Mob m, Entity part, DamageSource src, boolean before, boolean applied) {
        if (before) {
            Object head = null;
            for (var h : heads(m))
                if (entity(h) == part) {
                    head = h;
                    break;
                }
            pending.push(
                    new Contact(
                            src,
                            head,
                            num(head, "getDamageTaken"),
                            head instanceof BossRealm.Head h && h.aif$openness() > .5));
            return;
        }
        if (pending.isEmpty()) return;
        Contact c = pending.pop();
        if (c.head == null || !m.isAlive() || BossBattle.striking(m)) return;
        int after = num(c.head, "getDamageTaken");
        boolean severed = c.before <= 120 && after > 120;
        if (!applied && !severed) return;
        last = c.head;
        if (src.getEntity() instanceof ServerPlayer p) {
            if (severed) BossBattle.bonus(m, p, .35f, 0);
            else if (src.getDirectEntity() instanceof Projectile projectile
                    && projectile.getOwner() == p
                    && projectile
                            .getClass()
                            .getName()
                            .equals("twilightforest.entity.boss.HydraMortar"))
                BossBattle.bonus(m, p, .18f, 0);
        }
    }

    float damage(DamageSource src, float base) {
        Contact c = pending.peek();
        if (c == null || c.source != src || c.head == null) return base * .5f;
        return base * (c.mouth ? 1.5f : .25f);
    }

    void stagger(Mob m, int time) {
        if (alive(last)) ((BossRealm.Head) last).aif$stagger(time);
    }

    Entity target(Mob m, ServerPlayer p) {
        if (held && BossBattle.performer(m) != null)
            return alive(selected) ? entity(selected) : null;
        if (!alive(selected)) {
            selected = alive(last) ? last : null;
            if (selected == null) {
                double distance = Double.MAX_VALUE;
                for (Object h : heads(m))
                    if (alive(h)) {
                        double d = entity(h).distanceToSqr(p != null ? p : m);
                        if (d < distance) {
                            selected = h;
                            distance = d;
                        }
                    }
            }
        }
        if (selected == null) return null;
        if (BossBattle.current(m) == 0) {
            if (BossBattle.open(m) && !held) open(m, p);
        }
        return entity(selected);
    }

    void open(Mob m, ServerPlayer p) {
        held = true;
        for (Object h : heads(m)) if (alive(h)) ((BossRealm.Head) h).aif$hold(true);
        lower(m);
    }

    void tick(Mob m) {
        if ((held || lowering != null && BossBattle.current(m) != 0)
                && !BossBattle.open(m)
                && BossBattle.performer(m) == null) release(m);
        if (!held && BossBattle.open(m)) target(m, null);
        if (held) lower(m);
    }

    void lower(Mob m) {
        if (!alive(selected)) return;
        Entity head = entity(selected);
        long now = m.level().getGameTime();
        if (lowering != selected) {
            if (lowering instanceof BossRealm.Head old) old.aif$hold(false);
            lowering = selected;
            ((BossRealm.Head) selected).aif$hold(true);
            started = now;
            headY = head.getY();
            settled = false;
        }
        double height = Math.max(0, headY - m.getY() - .06);
        int elapsed = (int) Math.min(10, now - started);
        double dy = headY - ImpactTravel.neck(elapsed, height) - head.getY();
        if (dy < -.0001) {
            var bounds = head.getBoundingBox().deflate(.15);
            for (var shape : m.level().getBlockCollisions(head, bounds.expandTowards(0, dy, 0))) {
                dy = shape.collide(net.minecraft.core.Direction.Axis.Y, bounds, dy);
            }
            if (dy < 0) {
                head.setPos(head.getX(), head.getY() + dy, head.getZ());
                // Both supported Forest versions can solve their neck chain from the moving head.
                BossAccess.get(selected, "setNeckPosition");
            }
        }
        settled = elapsed >= 10 || height < .02;
        if (held) {
            try {
                head.getClass().getMethod("setMouthOpen", float.class).invoke(head, 1f);
            } catch (ReflectiveOperationException ignored) {
            }
        }
    }

    void release(Mob m) {
        if (held)
            for (Object h : heads(m)) if (h instanceof BossRealm.Head head) head.aif$hold(false);
        if (lowering instanceof BossRealm.Head h) h.aif$hold(false);
        lowering = null;
        held = settled = false;
        selected = last = null;
    }
}
