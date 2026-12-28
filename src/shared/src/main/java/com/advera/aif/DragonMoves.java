package com.advera.aif;

import static com.advera.aif.BossAccess.bool;
import static com.advera.aif.BossAccess.get;
import static com.advera.aif.BossAccess.num;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;

/**
 * Read the two Ice and Fire animation clocks without linking their optional classes. These signals
 * only select a presentation track. The dragon owns its attack, damage and movement.
 */
public final class DragonMoves {
    public static final int BITE = 50,
            TAIL = 51,
            WINGS = 52,
            CHARGE = 53,
            BREATH = 54,
            DIVE = 55,
            SHAKE = 56,
            ROAR = 57,
            EPIC_ROAR = 58,
            LAND = 59;

    // Native melee windows start at 16 (bite) and 21 (tail). Wing damage is at 15, 25
    // and 35. The native foot dust at 17, 22 and 28 is a different clock.
    private record Strike(String animation, int key, int duration, int impact) {}

    private static final Strike[] ATTACKS = {
        new Strike("ANIMATION_BITE", BITE, 35, 16),
        new Strike("ANIMATION_TAILWHACK", TAIL, 40, 21),
        new Strike("ANIMATION_WINGBLAST", WINGS, 50, 15),
        new Strike("ANIMATION_FIRECHARGE", CHARGE, 30, 20),
        new Strike("ANIMATION_SHAKEPREY", SHAKE, 65, 56),
        new Strike("ANIMATION_ROAR", ROAR, 40, 13),
        new Strike("ANIMATION_EPIC_ROAR", EPIC_ROAR, 60, 22)
    };
    private static final Strike ICE_GROUND = new Strike(null, CHARGE, 25, 15);
    private static final Strike ICE_AIR = new Strike(null, CHARGE, 25, 20);
    // Breath and tackle end on the actual native flag change, never a guessed hit delay.
    private static final Strike STREAM = new Strike(null, BREATH, 1200, 21);
    private static final Strike PLUNGE = new Strike(null, DIVE, 1200, 0);
    private static final Strike LANDING = new Strike(null, LAND, 10, 1);
    private static final Map<Mob, Observed> TRACKED = new WeakHashMap<>();

    private static final class Observed {
        int key, clock;
    }

    private DragonMoves() {}

    /** Shared safety gate, also checked at render time if the dragon has just been tamed. */
    public static boolean wild(Mob m, int id) {
        return id >= 31
                && id <= 33
                && m.isAlive()
                && !m.isRemoved()
                && !(m instanceof TamableAnimal pet && (pet.isTame() || pet.getOwnerUUID() != null))
                && !BossCatalog.friendly(m, id)
                && num(m, "getDragonStage", 0) >= 3;
    }

    /** Called by the active encounter after resolving native transitions and interruptions. */
    public static void tick(Mob m, int id) {
        if (id < 31 || id > 33 || m.level().isClientSide()) return;
        int active = BossAction.key(m);
        var target = m.getTarget();
        boolean hostile =
                target != null
                        && target.isAlive()
                        && !target.isSpectator()
                        && !m.isAlliedTo(target);
        if (!wild(m, id) || m.isSleeping() || !hostile && !m.isVehicle()) {
            stop(m, active);
            return;
        }
        var strike = detect(m, id, active);
        if (strike == null || !hostile && strike.key != SHAKE) {
            stop(m, active);
            return;
        }
        int time =
                switch (strike.key) {
                    case BREATH -> num(m, "fireBreathTicks", num(m, "fireTicks"));
                    case DIVE, LAND -> 0;
                    default -> num(m, "getAnimationTick");
                };
        var previous = TRACKED.computeIfAbsent(m, ignored -> new Observed());
        boolean restart = previous.key == strike.key && time < previous.clock;
        previous.key = strike.key;
        previous.clock = time;
        if (active == strike.key && !restart) return;
        if (time < 0 || time >= strike.duration) return;
        // A dragon can enter tracking halfway through a swing. Keep the original clock in
        // variant so the shortening of the remaining track does not replay its windup.
        // A late first observation can also fall after the release. Retain the true peak
        // separately so the client never invents a second muzzle flash in the recovery.
        int variant = time > strike.impact ? time | (strike.impact << 12) : time;
        BossAction.play(
                m, strike.key, strike.duration - time, Math.max(0, strike.impact - time), variant);
    }

    private static void stop(Mob m, int key) {
        TRACKED.remove(m);
        if (key >= BITE && key <= LAND) BossAction.stop(m);
    }

    private static Strike detect(Mob m, int id, int active) {
        Object current = get(m, "getAnimation");
        if (current != null)
            for (Strike strike : ATTACKS) {
                if (current != get(m, strike.animation)) continue;
                if (id == 32 && strike.key == CHARGE) {
                    // The grounded ice cast has an earlier tell than the flight manager's
                    // hover blast. Never change windup half-way through the same cast.
                    boolean air =
                            bool(m, "isHovering")
                                    || bool(m, "isFlying") && !bool(m, "usingGroundAttack");
                    return air ? ICE_AIR : ICE_GROUND;
                }
                return strike;
            }
        if (bool(m, "isTackling") && (bool(m, "isFlying") || !m.onGround() || m.isInWater()))
            return PLUNGE;
        if (bool(m, "isBreathingFire")) return STREAM;
        if (active == LAND || active == DIVE && m.onGround() && !m.isInWater()) return LANDING;
        return null;
    }
}
