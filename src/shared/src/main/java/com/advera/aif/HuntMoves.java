package com.advera.aif;

import static com.advera.aif.BossAccess.*;

import net.minecraft.world.entity.Mob;

/**
 * Follow the native animation clocks. Cataclysm keeps its authored poses, hitboxes and camera. A
 * short light accent follows the first committed contact of selected lesser bosses.
 */
public final class HuntMoves {
    public static final int STOMP = 160,
            KICK = 161,
            HOWL = 162,
            EAT = 163,
            GAZE = 164,
            SNATCH = 165,
            BITE = 166,
            BREATH = 167,
            LEAP = 168,
            ROAR = 169,
            HYDRA = 170,
            MANDIBLES = 171,
            STING = 172,
            QUAKE = 173,
            CLEAVE = 174,
            CAST = 175;

    private HuntMoves() {}

    private static boolean is(Mob m, Object action, String field) {
        return action != null && action == get(m, field);
    }

    private static void timed(Mob m, int clock, int key, int contact, int length, int variant) {
        if (clock < 0 || clock >= length) return;
        int old = BossAction.key(m);
        if (old != key && clock <= 1)
            BossAction.play(m, key, length - clock, Math.max(0, contact - clock), variant);
    }

    private static int mask(Object flags, int count, int gone) {
        int bits = 0;
        if (flags instanceof boolean[] list)
            for (int i = 0; i < Math.min(count, list.length); i++)
                if (i != gone && list[i]) bits |= 1 << i;
        return bits;
    }

    static void tick(Mob m, int id) {
        if (id < 20) return;
        Object a = get(m, "getAnimation");
        int clock = num(m, "getAnimationTick");
        int old = BossAction.key(m);
        if (id == 37) {
            int count = Math.min(9, num(m, "getHeadCount")), gone = num(m, "getSeveredHead", -1);
            int flags =
                    mask(get(m, "isStriking"), count, gone)
                            | (mask(get(m, "isBreathing"), count, gone) << 9);
            if (flags == 0) {
                if (old == HYDRA) BossAction.stop(m);
            } else if (old != HYDRA || BossAction.variant(m) != flags)
                BossAction.play(m, HYDRA, 68, 4, flags);
            return;
        }
        if (id == 36) {
            if (is(m, a, "ANIMATION_BITE")) timed(m, clock, BITE, 6, 15, 0);
            else if (is(m, a, "ANIMATION_ROAR")) timed(m, clock, ROAR, 6, 40, 0);
            else if (bool(m, "isJumpingOutOfWater")) {
                if (old != LEAP) BossAction.play(m, LEAP, 54, 14, 0);
            } else if (bool(m, "isBreathing")) {
                if (old != BREATH) BossAction.play(m, BREATH, 100, 6, 0);
            } else if (old != 0) BossAction.stop(m);
            return;
        }
        if (id == 34 || id == 35 || id == 38) {
            if (id == 34 && is(m, a, "ANIMATION_STOMP")) timed(m, clock, STOMP, 14, 27, 0);
            else if (id == 34 && is(m, a, "ANIMATION_KICK")) timed(m, clock, KICK, 12, 20, 0);
            else if (id == 34 && is(m, a, "ANIMATION_ROAR")) timed(m, clock, HOWL, 5, 30, 0);
            else if (id == 34 && is(m, a, "ANIMATION_EATPLAYER")) timed(m, clock, EAT, 32, 40, 0);
            else if (id == 35 && is(m, a, "ANIMATION_SCARE")) timed(m, clock, GAZE, 11, 30, 0);
            else if (id == 35 && is(m, a, "ANIMATION_HIT")) timed(m, clock, SNATCH, 4, 10, 0);
            else if (id == 38 && is(m, a, "ANIMATION_BITE")) timed(m, clock, MANDIBLES, 6, 15, 0);
            else if (id == 38 && is(m, a, "ANIMATION_STING")) timed(m, clock, STING, 6, 15, 0);
            else if (old != 0) BossAction.stop(m);
            return;
        }
        if (id > 30) return;
        // There is no shared clock between Citadel animations and the internal animation base.
        int state = num(m, "getAttackState");
        if (id == 22 || id >= 25) clock = num(m, "attackTicks", -1);
        int hit = 0, key = CLEAVE, side = 1;
        switch (id) {
            case 20 -> {
                if (is(m, a, "ANIMATION_EARTHQUAKE")) {
                    hit = 19;
                    key = QUAKE;
                } else if (is(m, a, "VOID_RUNE_ATTACK")) {
                    hit = 22;
                    key = CAST;
                } else if (is(m, a, "ANIMATION_ATTACK1")) hit = 13;
                else if (is(m, a, "ANIMATION_ATTACK2")) {
                    hit = 13;
                    side = -1;
                }
            }
            case 21 -> {
                key = CAST;
                if (is(m, a, "ASH_BREATH_ATTACK")) hit = 27;
                if (is(m, a, "BONE_STORM_ATTACK")) hit = 5;
            }
            case 22 -> {
                if (state == 1) hit = 17;
                else if (state == 5) hit = 13;
            }
            case 23 -> {
                key = QUAKE;
                if (is(m, a, "CRAB_SMASH_THREE")) {
                    // Observe each native quake separately. A late tracker or a resumed
                    // animation must not replay a previous claw strike.
                    int contact = BossFootwork.crabContact(clock);
                    if (contact > 0) {
                        int beat = 2 + (contact - 16) / 20;
                        if (old != QUAKE || BossAction.variant(m) != beat)
                            BossAction.play(m, QUAKE, contact + 7 - clock, contact - clock, beat);
                    }
                    return;
                }
                if (is(m, a, "CRAB_SMASH")) hit = 22;
            }
            case 24 -> {
                key = QUAKE;
                if (is(m, a, "CORAL_GOLEM_LEFT_SMASH")) {
                    hit = 16;
                    side = -1;
                } else if (is(m, a, "CORAL_GOLEM_RIGHT_SMASH")) hit = 16;
                else if (is(m, a, "CORAL_GOLEM_SMASH")) hit = 2;
            }
            case 25 -> {
                if (state == 2) {
                    hit = 17;
                    key = QUAKE;
                } else if (state == 3 || state == 4) {
                    hit = 12;
                    side = state == 3 ? -1 : 1;
                }
            }
            case 26 -> {
                if (state == 4) hit = 23;
                else if (state == 6) hit = 25;
            }
            case 27 -> {
                if (state == 3) hit = 20;
                else if (state == 4) {
                    hit = 18;
                    side = -1;
                }
            }
            case 28 -> {
                if (state == 3) {
                    key = CAST;
                    hit = 20;
                } else if (state == 6) hit = 14;
            }
            case 29 -> {
                if (state == 1 || state == 2) {
                    hit = 15;
                    side = state == 1 ? -1 : 1;
                }
            }
            case 30 -> {
                if (state == 1 || state == 2) {
                    key = state == 1 ? QUAKE : CLEAVE;
                    hit = 22;
                }
            }
        }
        if (hit > 0) timed(m, clock, key, hit, hit + 7, side);
        else if (old >= QUAKE && old <= CAST) BossAction.stop(m);
    }
}
