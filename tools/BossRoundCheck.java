package com.advera.aif;

import java.util.UUID;

/** Clock and scaling checks that do not need a running Minecraft client. */
public final class BossRoundCheck {
    private BossRoundCheck() {}

    private static void check(boolean test) {
        if (!test) throw new AssertionError("Boss round");
    }

    public static void main(String[] args) {
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        for (int id = 1; id <= 38; id++)
            for (int n = 1; n <= 8; n++) {
                var profile = BossProfile.of(id, 3, 110, false);
                var r = new BossRound(profile, n, 300);
                check(5 * r.maximum == profile.base() * (2 + 3 * n));
                check(r.lose(310, a, 0, .5, true));
                check(!r.pending() && 2 * r.current == r.maximum);
                check(r.lose(311, b, 0, .5, true) && r.pending() && r.queued == 0);
                check(!r.lose(311, a, 1, 0, true));
                r.open(325);
                check(!r.reserve(a, 354));
                check(r.reserve(a, 355) && !r.reserve(b, 355));
                check(!r.down(325 + profile.ticks()));
                BossRound t = new BossRound(profile, n, 0);
                check(t.lose(2, a, 0, .82, true));
                double value = t.current;
                t.transfer(3);
                check(value == t.current);
                check(t.lose(5, a, r.maximum, 0, true));
                t.transfer(6);
                check(t.current == 1 && t.requiresNewHit && !t.lose(8, b, 4, 0, false));
                check(t.lose(8, b, .5, 0, true) && t.pending());
                t.open(10);
                check(t.reserve(b, 10 + profile.ticks() - 1));
            }
        var dragon = BossProfile.of(31, 5, 500, false);
        check(dragon.base() == 520 && dragon.nodes() == 2);
        check(dragon.crossed(520, 120, 520) == 14 && dragon.crossed(120, 100, 520) == 0);
        check(BossProfile.of(36, 0, 90, true).base() == 255);
        check(BossProfile.of(36, 0, 45, false).base() == 90);
    }
}
