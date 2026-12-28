package com.advera.aif;

import static com.advera.aif.BossAccess.*;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;

/** Presentation only. No attack timers, targets or hit tests are changed by this observer. */
public final class ForestMoves {
    private ForestMoves() {}

    public static final int COIL = 100,
            RUSH = 101,
            BOLT = 102,
            BOMB = 103,
            DRAIN = 104,
            SABER = 105,
            CALL = 106,
            QUAKE = 107,
            HORNS = 108,
            CLEAVE = 109,
            BITE = 110,
            FIRE = 111,
            MORTAR = 112,
            MUSTER = 113,
            LUNGE = 114,
            AXE = 115,
            PICKS = 116,
            VOLLEY = 117,
            RAIN = 118,
            ICE = 119,
            TOSS = 120,
            FRENZY = 121,
            SUMMON = 122,
            DROP = 123,
            BEAM = 124,
            LAND = 125,
            CRUSH = 126,
            VANISH = 127,
            BASH = 128,
            SKATE = 129;
    private static final Map<Mob, Tracker> TRACKERS = new WeakHashMap<>();

    private static final class Tracker {
        int sampled = -1, release = -1, claimed = -1;
        int timer = -1, previousSummons = -1, previousSwing = -1;
        boolean carrying, breathing, descending, hovered, angry;
        String phase = "";
        int heads;
    }

    private static Tracker state(Mob m) {
        return TRACKERS.computeIfAbsent(m, ignored -> new Tracker());
    }

    private static void play(Mob m, int key, int ticks, int impact, int variant) {
        BossAction.play(m, key, Math.max(1, ticks), Math.max(0, impact), variant);
    }

    private static void stop(Mob m, int... actions) {
        int current = BossAction.key(m);
        for (int action : actions)
            if (current == action) {
                BossAction.stop(m);
                return;
            }
    }

    /** Called only at a real native release, even if the wind-up was skipped or interrupted. */
    public static void commit(Mob m, int key, int duration, int variant) {
        if (!(m.level() instanceof ServerLevel) || !BossBattle.canAnimate(m)) return;
        Tracker t = state(m);
        if (t.release == m.tickCount && t.claimed == key) return;
        t.release = m.tickCount;
        t.claimed = key;
        play(m, key, duration, 0, variant);
    }

    /**
     * The physical projectile has been admitted to the level. This also distinguishes bomb and
     * bolt.
     */
    public static void projectile(Mob m, Entity projectile) {
        if (!(m.level() instanceof ServerLevel level)
                || level.getEntity(projectile.getId()) != projectile
                || bool(m, "isShadowClone")) return;
        commit(m, projectile.getClass().getSimpleName().equals("LichBomb") ? BOMB : BOLT, 12, 0);
    }

    /** The called formation goal throws eight picks in a single batch. Start just one motion. */
    public static void throwWeapon(Object goal, boolean axe) {
        if (!(get(goal, "boss") instanceof Mob m) || m.level().isClientSide()) return;
        int key = axe ? AXE : PICKS;
        if (BossAction.key(m) == key) return;
        int pace = goal instanceof Goal g && g.requiresUpdateEveryTick() ? 1 : 2;
        int remaining =
                Math.max(1, num(m, "getMaxTicksForFormation", 50) - num(m, "getTicksProgress"));
        commit(m, key, remaining * pace, 4 * pace);
    }

    /** A native contact always wins over an estimated wind-up. */
    public static void contact(Mob m) {
        if (m.level().isClientSide()) return;
        switch (BossCatalog.id(m)) {
            case 3 -> {
                if (!bool(m, "isGroundAttackCharge"))
                    commit(m, CLEAVE, 12, bool(m, "isCharging") ? 1 : 0);
            }
            case 5 -> {
                if (bool(m, "isSwordKnight")) commit(m, LUNGE, 12, num(m, "getNumber") & 1);
                else if (BossAction.key(m) != AXE && BossAction.key(m) != PICKS)
                    commit(m, BASH, 10, 0);
            }
            case 8 -> {
                if (!bool(m, "isBreathing")
                        && !"DROP".equals(String.valueOf(get(m, "getCurrentPhase"))))
                    commit(m, SKATE, 10, 0);
            }
        }
    }

    /** Inspect goal instances, including Twilight Forest's anonymous subclasses on both loaders. */
    private static Goal running(Mob m, String name) {
        for (var wrapped : m.goalSelector.getAvailableGoals()) {
            if (!wrapped.isRunning()) continue;
            Goal goal = wrapped.getGoal();
            for (Class<?> c = goal.getClass(); c != null && c != Goal.class; c = c.getSuperclass())
                if (c.getSimpleName().equals(name)) return goal;
        }
        return null;
    }

    // A normal Goal ticks on alternate game ticks. MeleeAttackGoal and RangedAttackGoal may opt in.
    private static int pace(Goal g) {
        return g != null && g.requiresUpdateEveryTick() ? 1 : 2;
    }

    /** Invoked by the common boss scheduler only during a live, unrestrained encounter. */
    public static void tick(Mob m, int id) {
        Tracker t = state(m);
        if (t.sampled == m.tickCount) return;
        if (t.sampled >= 0 && m.tickCount - t.sampled > 1) {
            t.timer = -1;
            t.phase = "";
            t.heads = 0;
            t.descending = false;
            t.hovered = false;
            t.breathing = false;
            t.carrying = false;
            t.angry = false;
            t.previousSummons = -1;
        }
        t.sampled = m.tickCount;
        boolean swing =
                m.swinging && m.swingTime <= 1 && (t.previousSwing < 0 || t.previousSwing > 1);
        t.previousSwing = m.swinging ? m.swingTime : -1;
        int key = BossAction.key(m);
        switch (id) {
            case 1 -> naga(m, t, key);
            case 2 -> lich(m, t, key, swing);
            case 3 -> minoshroom(m, t, key, swing);
            case 4 -> hydra(m, t);
            case 5 -> knight(m, t, key);
            case 6 -> ghast(m, t, key);
            case 7 -> yeti(m, t, key);
            case 8 -> queen(m, t, key);
        }
    }

    private static void naga(Mob m, Tracker t, int key) {
        Goal g = running(m, "NagaMovementPattern");
        String phase = String.valueOf(get(g, "getState"));
        boolean red = bool(m, "isStunlessCharging");
        if (phase.equals("INTIMIDATE") && bool(g, "stunCalculated") && key != COIL) {
            int length = (Math.max(0, num(g, "stateCounter")) + 2) * pace(g);
            play(m, COIL, length + 4, length, red ? 1 : 0);
        } else if (phase.equals("CRUMBLE") && !phase.equals(t.phase)) {
            int length = (Math.max(0, num(g, "stateCounter")) + 1) * pace(g);
            play(m, COIL, length + 2, length, 2);
        } else if (phase.equals("CHARGE") || phase.equals("STUNLESS_CHARGE")) {
            if (bool(m, "isCharging") && key != RUSH) play(m, RUSH, 65, 3, red ? 1 : 0);
        } else if (phase.equals("DAZE") || phase.equals("CIRCLE") || g == null) stop(m, COIL, RUSH);
        t.phase = phase;
    }

    private static void lich(Mob m, Tracker t, int key, boolean swing) {
        if (bool(m, "isShadowClone")) return;
        int phase = num(m, "getPhase"), timer = num(m, "getAttackCooldown");
        int drain = num(m, "getScepterTimeLeft"), summons = num(m, "getMinionsToSummon");
        if (m.isInvisible() || num(m, "getTeleportInvisibility") > 0) {
            stop(m, BOLT, BOMB, DRAIN, CALL, SABER);
            t.phase = "hidden";
        } else if (t.release != m.tickCount) {
            if (t.phase.equals("hidden")) play(m, VANISH, 13, 3, phase);
            else if (drain > 0) {
                if (key != DRAIN) play(m, DRAIN, drain + 10, drain, phase);
            } else if (swing
                    && (phase == 3 || m.getTarget() != null && m.distanceToSqr(m.getTarget()) < 4))
                play(m, SABER, 12, 2, 0);
            else if (phase < 3
                    && timer > 0
                    && timer <= 19
                    && timer < t.timer
                    && key != BOLT
                    && key != BOMB
                    && m.getTarget() != null
                    && m.distanceToSqr(m.getTarget()) < 400
                    && m.hasLineOfSight(m.getTarget())) {
                // A real launch replaces this short anticipatory frame. A lost sightline produces
                // no flash.
                play(m, num(m, "getNextAttackType") == 0 ? BOLT : BOMB, timer + 3, timer, phase);
            } else if (phase == 2 && t.previousSummons > summons && key != BOLT && key != BOMB)
                play(m, CALL, 15, 3, phase);
            t.phase = "visible";
        }
        t.timer = timer;
        t.previousSummons = summons;
    }

    // The native charge flag clears on contact. Keep the hoof plant visible when the
    // last poise point was lost in the windup, before opening a full execution window.
    static boolean planting(Mob m) {
        var t = TRACKERS.get(m);
        return t != null
                && t.claimed == QUAKE
                && m.tickCount - t.release >= 0
                && m.tickCount - t.release < 4;
    }

    private static void minoshroom(Mob m, Tracker t, int key, boolean swing) {
        if (t.release == m.tickCount) return;
        Goal ground = running(m, "GroundAttackGoal");
        if (ground != null && bool(m, "isGroundAttackCharge")) {
            int left = num(ground, "attackTick", -1);
            if (left >= 0 && key != QUAKE) {
                int ticks = (left + 1) * pace(ground);
                play(m, QUAKE, ticks + 16, ticks, 0);
            }
            t.timer = left;
            t.phase = "quake";
            return;
        }
        if (t.phase.equals("quake") && key == QUAKE) {
            if (t.timer > 0) BossAction.stop(m);
            t.phase = "";
        }
        Goal charge = running(m, "ChargeAttackGoal");
        if (charge != null) {
            if (key != HORNS && key != CLEAVE) {
                int ticks = Math.max(0, num(charge, "windup")) * pace(charge);
                play(m, HORNS, ticks + 34, ticks, 0);
            }
        } else {
            stop(m, HORNS);
            if (swing && key != CLEAVE) play(m, CLEAVE, 12, 2, 0);
        }
    }

    private static void hydra(Mob m, Tracker t) {
        if (!(get(m, "hc") instanceof Object[] heads)) return;
        int mask = 0, selected = -1, action = 0, remaining = 0;
        for (int i = 0; i < Math.min(heads.length, 7); i++) {
            Object head = heads[i];
            String phase = String.valueOf(get(head, "currentState"));
            int key =
                    switch (phase) {
                        case "BITE_READY", "BITING" -> BITE;
                        case "FLAME_BEGINNING", "FLAMING" -> FIRE;
                        case "MORTAR_BEGINNING", "MORTAR_SHOOTING" -> MORTAR;
                        default -> 0;
                    };
            if (key == 0) continue;
            int bit = 1 << (i + (key - BITE) * 7);
            mask |= bit;
            if ((t.heads & bit) != 0) continue;
            boolean start = phase.endsWith("BEGINNING") || phase.equals("BITE_READY");
            int delay =
                    start ? Math.max(0, num(head, "ticksNeeded") - num(head, "ticksProgress")) : 0;
            if (selected < 0 || delay < remaining) {
                selected = i;
                action = key;
                remaining = delay;
            }
        }
        if (selected >= 0)
            play(
                    m,
                    action,
                    remaining + (action == BITE ? 17 : action == FIRE ? 108 : 33),
                    remaining,
                    selected);
        else if (mask == 0 && t.heads != 0) stop(m, BITE, FIRE, MORTAR);
        t.heads = mask;
    }

    private static void knight(Mob m, Tracker t, int key) {
        String phase = String.valueOf(get(m, "getCurrentFormation"));
        if (phase.equals("ATTACK_PLAYER_START")) {
            if (!phase.equals(t.phase)) {
                int style = bool(m, "isSwordKnight") ? 0 : bool(m, "isAxeKnight") ? 1 : 2;
                int left =
                        Math.max(
                                1,
                                num(m, "getMaxTicksForFormation", 50) - num(m, "getTicksProgress"));
                int ticks = left * pace(running(m, "PhantomUpdateFormationAndMoveGoal"));
                play(m, MUSTER, ticks + 3, ticks, style);
            }
        } else if (phase.equals("ATTACK_PLAYER_ATTACK")) {
            if (!phase.equals(t.phase) && t.release != m.tickCount && bool(m, "isSwordKnight"))
                play(m, LUNGE, 28, 10, 2);
        } else stop(m, MUSTER, AXE, PICKS);
        t.phase = phase;
    }

    private static void ghast(Mob m, Tracker t, int key) {
        boolean rage = bool(m, "isInTantrum");
        int timer = num(m, "getAttackTimer");
        if (rage) {
            if (!t.angry || key != RAIN) play(m, RAIN, 80, 10, 0);
        } else if (timer == -40 && t.timer >= 10) commit(m, VOLLEY, 14, 0);
        else if (timer >= 10 && timer > t.timer && key != VOLLEY) {
            int left = (20 - timer) * 2;
            play(m, VOLLEY, left + 2, left, 1);
        } else if (timer < 10 && t.timer >= 10) stop(m, VOLLEY);
        else if (t.angry) stop(m, RAIN);
        t.angry = rage;
        t.timer = timer;
    }

    private static void yeti(Mob m, Tracker t, int key) {
        if (bool(m, "isTired")) {
            stop(m, FRENZY, LAND, ICE, TOSS);
            return;
        }
        if (m.isVehicle()) {
            if (!t.carrying || key != TOSS) {
                Goal goal = running(m, "ThrowRiderGoal");
                int left = Math.max(1, num(goal, "throwTimer", 17)) * pace(goal);
                play(m, TOSS, left + 12, left, 0);
            }
        } else if (t.carrying) commit(m, TOSS, 11, 1);
        else if (bool(m, "isRampaging")) {
            if (key != FRENZY && key != LAND) play(m, FRENZY, 38, 15, 0);
        } else if (t.release != m.tickCount) {
            stop(m, FRENZY, LAND);
            for (var wrapped : m.goalSelector.getAvailableGoals()) {
                if (!wrapped.isRunning() || !(wrapped.getGoal() instanceof RangedAttackGoal goal))
                    continue;
                int remaining = num(goal, "attackTime", num(goal, "f_25760_", -1));
                if (remaining > 0
                        && remaining <= 15
                        && remaining != t.timer
                        && key != ICE
                        && !bool(m, "canRampage")) {
                    int left = remaining * pace(goal);
                    play(m, ICE, left + 3, left, 0);
                }
                t.timer = remaining;
            }
        }
        t.carrying = m.isVehicle();
    }

    private static int floor(Object goal, Mob mob) {
        Object y = get(goal, "dropY");
        return Math.round(
                (float) ((y instanceof Number n ? n.doubleValue() + 1 : mob.getY()) * 16));
    }

    private static void queen(Mob m, Tracker t, int key) {
        String phase = String.valueOf(get(m, "getCurrentPhase"));
        if (phase.equals("DROP")) {
            Goal goal = running(m, "HoverThenDropGoal");
            int hover = num(goal, "hoverTimer"), drop = num(goal, "dropTimer");
            if (drop > 0) {
                if (!t.descending) {
                    t.descending = true;
                    play(m, DROP, 44, 0, floor(goal, m));
                }
                if (key == DROP && (m.onGround() || m.getY() <= floor(goal, m) / 16.0 + .6))
                    commit(m, CRUSH, 14, 0);
            } else {
                if (t.descending) stop(m, DROP);
                t.descending = false;
                // hoverTimer also advances in canContinueToUse while on station. Wait for
                // actual descent before showing an impact, whatever the remaining hover time.
                if (hover > 0 && (key != DROP || !t.hovered))
                    play(m, DROP, 164, 163, floor(goal, m));
            }
            t.hovered = hover > 0;
        } else if (phase.equals("BEAM")) {
            Goal goal = running(m, "HoverBeamGoal");
            boolean firing = bool(m, "isBreathing");
            if (firing && !t.breathing) {
                int length =
                        Math.max(1, num(goal, "maxBeamTime", 100) - num(goal, "beamTimer"))
                                * pace(goal);
                play(m, BEAM, length + 6, 0, 1);
            } else if (!firing && t.breathing) stop(m, BEAM);
            else if (!firing && goal != null && bool(goal, "isInPosition") && key != BEAM) {
                int left =
                        Math.max(1, num(goal, "maxHoverTime", 80) - num(goal, "hoverTimer"))
                                * pace(goal);
                play(m, BEAM, left + 4, left, 0);
            } else if (goal == null) stop(m, BEAM);
            t.breathing = firing;
        } else if (phase.equals("SUMMON") && t.release != m.tickCount) {
            if (running(m, "HoverSummonGoal") != null
                    && key != SUMMON
                    && num(m, "getSummonsRemaining") > 0) play(m, SUMMON, 36, 34, 0);
        }
        if (!phase.equals("BEAM")) {
            t.breathing = false;
            stop(m, BEAM);
        }
        if (!phase.equals("DROP")) {
            t.hovered = false;
            t.descending = false;
            stop(m, DROP);
        }
        if (!phase.equals("SUMMON")) stop(m, SUMMON);
        t.phase = phase;
    }
}
