package com.advera.aif;

/** Contact distances and foot timing in actor space. Values are blocks and game ticks. */
final class ExecutionFootwork {
    private ExecutionFootwork() {}

    static float reach(String kind, boolean shield) {
        return switch (kind) {
            case "fist" -> 1.08f;
            case "dual_dagger" -> 1.18f;
            case "dagger" -> 1.24f;
            case "tool" -> 1.32f;
            case "axe" -> 1.48f;
            case "dual_sword" -> 1.52f;
            case "spear" -> shield ? 1.28f : 1.58f;
            case "greatsword", "longsword", "hammer" -> 1.72f;
            case "energy", "katana", "quantum", "dual_quantum", "energy_red" -> 1.81f;
            default -> 1.59f;
        };
    }

    static float advance(boolean swimming) {
        return swimming ? 1.18f : .82f;
    }

    static float smooth(float fraction) {
        float t = Math.max(0, Math.min(1, fraction));
        return t * t * (3 - 2 * t);
    }

    // The forward foot lands before the body arrives. While it bears the weight the
    // rear foot catches up. The reverse order on withdrawal avoids a two-foot slide.
    static float phase(int side, float travel, float progress) {
        boolean lead = (side < 0) == (travel >= 0);
        return lead ? smooth(progress / .72f) : smooth((progress - .32f) / .68f);
    }

    static float travel(int side, float step) {
        return step + (side < 0 ? .17f : -.03f);
    }

    static float lift(float travel, float phase) {
        return Math.min(.155f, Math.abs(travel) * .28f) * (4 * phase * (1 - phase));
    }

    static float approach(float tick, float first, float hit, float duration) {
        float launch = Math.max(.5f, first - 11);
        return smooth((tick - launch) / (first - launch))
                * smooth((duration - tick) / (duration - hit - 1.5f));
    }

    static int first(String kind) {
        return kind.equals("glass")
                ? ExecutionBeats.GLASS_THRUST
                : ExecutionBeats.forWeapon(kind).contacts().get(0).tick();
    }

    // The blade keeps turning through tick 21. Eliminate the full stop before the rising slash.
    static float spin(float tick) {
        return smooth((tick - 6) / 16f);
    }

    static float glassBrace(float tick) {
        return smooth((tick - 17) / 3) * smooth((24 - tick) / 1.5f);
    }

    static int releaseAfterKill(int tick, int hit, int duration) {
        return tick < hit ? Math.min(duration, tick + 6) : duration;
    }
}
