package com.advera.aif;

import java.util.UUID;

/** Test deadlines and threshold crossings without booting a client. */
public final class PoiseStateCheck {
    private PoiseStateCheck() {}

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    /** Uses the exact game-time clock and per-weapon values in the distribution. */
    public static void main(String[] args) {
        UUID a = new UUID(0, 1), b = new UUID(0, 2);
        check(PoiseState.size(.3f, .975f) == 60, "juvenile");
        check(PoiseState.size(.6f, 1.95f) == 100, "adult zombie");
        check(PoiseState.size(1.4f, 2.9f) == 140, "heavy");
        check(PoiseState.size(1.95f, 2.2f) == 180, "ravager");
        check(PoiseState.size(2.4f, 7.2f) == 240, "giant");
        PoiseState state = new PoiseState(240, 0);
        for (int i = 1; i <= 11; i++) {
            int now = i * 13;
            state.advance(now, true, false);
            state.reduce(
                    now,
                    PoisePower.SWORD.combat("combat/sword_auto" + ((i - 1) % 3 + 1), 0, 0),
                    a,
                    true,
                    false);
            check(
                    state.phase(now) == (i == 4 || i == 8 ? 1 : i == 11 ? 2 : 0),
                    "sword strike " + i);
        }
        check(
                !state.canExecute(172, b) && state.canExecute(172, a) && state.canExecute(173, b),
                "priority handoff");
        check(state.canExecute(222, a) && !state.canExecute(223, a), "80 ticks");
        state.spent = true;
        check(!state.canExecute(222, a) && !state.canExecute(222, b), "one shared slot");
        state.advance(225, true, true);
        check(state.current == 0 && !state.reduce(225, 30, b, true, true), "late finisher");
        state.advance(246, true, false);
        check(
                state.current == 240
                        && state.phase(265) == 3
                        && !state.reduce(265, 50, b, true, false),
                "recovery");
        check(
                state.phase(266) == 0
                        && state.reduce(266, 160, b, true, false)
                        && state.left(266) == 12,
                "two nodes in one swing");
        check(
                state.reduce(267, 80, b, true, false) && state.phase(267) == 2,
                "break interrupts stagger");
        state.advance(347, true, false);
        check(state.current == 240 && state.phase(347) == 3 && !state.spent, "unclaimed reset");
        state = new PoiseState(240, 0);
        state.reduce(10, 80, a, true, false);
        state.reduce(17, 80, b, true, false);
        check(state.left(17) == 5, "no stacking");
        state.advance(23, true, false);
        state.reduce(23, 80, a, false, false);
        check(state.pending && !state.canExecute(23, b), "delay unsafe capture");
        state.advance(45, true, false);
        check(state.left(45) == 80 && state.canExecute(45, a), "full safe window");
        state = new PoiseState(100, 0);
        state.reduce(0, 14, a, true, false);
        state.advance(1000, true, false);
        check(
                state.current == 86 && !state.reduce(1001, Float.NaN, a, true, false),
                "no passive regen or NaN");
        state.reduce(1001, 86, a, true, true);
        check(!state.canExecute(1002, a) && state.spent, "break during direct execution");
    }
}
