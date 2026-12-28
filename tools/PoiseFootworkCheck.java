package com.advera.aif;

/** Verify attack timing against the actual integrated path, including a moving opponent. */
public final class PoiseFootworkCheck {
    private PoiseFootworkCheck() {}

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        for (int cm = 280; cm <= 550; cm++) {
            double range = cm / 100d, total = 0;
            double budget = BossFootwork.travel(range);
            for (int age = 0; age <= 24; age++) {
                double step = BossFootwork.step(budget, age, false);
                check(step >= 0 && step < .87, "instantaneous thrust");
                check(age >= 5 && age <= 10 || step == 0, "travel outside plant");
                total += step;
            }
            check(Math.abs(total - budget) < 1.e-7, "incomplete thrust");
            check(BossFootwork.thrustContact(range - total, 0, .6), "missed stationary target");
            check(!BossFootwork.thrustContact(range - total, 1, .6), "tracked a dodge");
        }
        double counter = 0;
        for (int age = 0; age <= 15; age++) {
            double step = BossFootwork.step(.52, age, true);
            check((age >= 2 && age <= 4) || step == 0, "late counter");
            counter += step;
        }
        check(Math.abs(counter - .52) < 1.e-7, "counter travel");
        check(
                !BossFootwork.counterContact(3.5, 0, .6)
                        && BossFootwork.counterContact(3.5 - counter, 0, .6),
                "hurt before counter step");
        check(!BossFootwork.counterContact(2, 1, .6), "counter tracks lateral dodge");
        check(BossFootwork.allowed(.42, 1.37, 0) == 0, "pushed opponent");
        check(Math.abs(BossFootwork.allowed(.83, 1.85, 0) - .48) < 1.e-7, "shorten stride");
        check(BossFootwork.stride(13, 3.45f) > BossFootwork.stride(13, .48f) + 15, "shared plant");
        int previous = 0, contacts = 0;
        for (int t = 0; t < 90; t++) {
            int hit = BossFootwork.crabContact(t);
            if (hit == 0 || hit == previous) continue;
            check(hit == 16 + contacts * 20 && hit - t == 6, "missing claw windup");
            previous = hit;
            contacts++;
        }
        check(contacts == 3, "duplicate or missing crab quake");
        for (int age = 0; age < 32; age++) {
            check(BossFootwork.guardActive(age) == (age >= 10 && age < 16), "wrong parry window");
            check((BossFootwork.guardRaise(age) == 1) == (age >= 10), "early guard pose");
        }
    }
}
