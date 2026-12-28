package com.advera.aif;

/**
 * Tick-based motion shared by the server's single-target strike and the native-model renderer.
 * Native monsters supply their own hits. Their follow-up marks only animate the additional poses.
 */
public final class MobMotion {
    private MobMotion() {}

    /** Local hit shape, reach, release time and amount of weight to put on the leading foot. */
    public enum Style {
        THRUST(18, 1, 1.7f, .038f),
        SWEEP(73, .89, 2.7f, .053f),
        CRUSH(29, .97, 2.5f, .087f),
        HOOK(56, .88, 1.8f, .036f),
        SNAP(36, .94, 1.6f, .024f),
        POUNCE(27, 1, 2.1f, .058f),
        RAKE(52, .93, 2.2f, .044f),
        BASH(41, .95, 1.9f, .047f),
        CAST(0, 1, 2.6f, .014f),
        FLURRY(0, 1, 1.7f, .027f),
        FLAP(0, 1, 2.2f, .022f),
        COIL(0, 1, 2.3f, .03f),
        BEAM(0, 1, 2.7f, .012f);
        final double halfAngle, reach;
        final float release, drop;

        Style(double halfAngle, double reach, float release, float drop) {
            this.halfAngle = halfAngle;
            this.reach = reach;
            this.release = release;
            this.drop = drop;
        }

        /** The attack centerline is fixed at takeoff. Width softens the arc near its edges. */
        boolean covers(double range, double halfWidth, double forward, double side) {
            double distance = Math.hypot(forward, side);
            if (distance > range * reach + halfWidth || halfAngle == 0) return false;
            // A tiny mob can overlap the player's feet. Never hit a target fully behind us.
            if (distance < .1 || distance <= halfWidth && forward >= 0) return true;
            if (forward <= 0) return false;
            if (this == THRUST) {
                // A point travels down a narrow corridor even if the target is very close.
                return Math.abs(side) <= halfWidth + range * .12;
            }
            return Math.abs(side) <= forward * Math.tan(Math.toRadians(halfAngle)) + halfWidth;
        }

        /** Prefer extending into open space and sweeping a nearby or circling opponent. */
        double preference(double distance, double lateralSpeed, boolean previous) {
            double far = smooth((float) (distance - .51) / .37f);
            boolean linear = this == THRUST || this == POUNCE || this == CRUSH;
            boolean wide = this == SWEEP || this == RAKE || this == HOOK;
            double strafe = Math.min(1, Math.abs(lateralSpeed) / .16);
            double utility = linear ? far - .54 * strafe : wide ? 1 - far + .48 * strafe : .52;
            return utility - (previous ? .48 : 0);
        }
    }

    /** Evaluate both attacks in the attacker's local frame, without widening a missed arc. */
    static int select(
            Style first,
            Style other,
            double range,
            double halfWidth,
            double forward,
            double side,
            double velocity,
            int last,
            int repetitions) {
        boolean a = first.covers(range, halfWidth, forward, side);
        boolean b = other.covers(range, halfWidth, forward, side);
        if (!a) return b ? 1 : -1;
        if (!b) return 0;
        if (repetitions >= 2) return 1 - last;
        double distance = Math.hypot(forward, side) / range;
        double left = first.preference(distance, velocity, last == 0 && repetitions > 0);
        double right = other.preference(distance, velocity, last == 1 && repetitions > 0);
        return left >= right ? 0 : 1;
    }

    /** Feet set first, then the hips, the weapon at contact, and finally loose secondary parts. */
    public enum Part {
        FOOT,
        CORE,
        EDGE,
        TRAIL
    }

    /** Weights for the two authored extrema, relative to the original mob's live pose. */
    public record Weights(float draw, float hit) {
        /** Rotation of the root, with the follow-through going past neutral. */
        public float turn() {
            return draw - .72f * hit;
        }
    }

    /** A complete sample for a native model and its attachments. */
    public record Frame(
            Weights foot, Weights core, Weights edge, Weights trail, float dip, float drive) {
        /** Resolve a preclassified joint with no per-frame string processing. */
        public Weights at(Part part) {
            return switch (part) {
                case FOOT -> foot;
                case CORE -> core;
                case EDGE -> edge;
                case TRAIL -> trail;
            };
        }
    }

    private static final Weights REST = new Weights(0, 0);
    private static final Frame IDLE = new Frame(REST, REST, REST, REST, 0, 0);

    private static float smooth(float v) {
        float x = Math.max(0, Math.min(1, v));
        return x * x * (3 - 2 * x);
    }

    // Accelerate through the last third, braking only on contact.
    private static float strike(float v) {
        float x = Math.max(0, Math.min(1, v));
        return x * x * (2 - x);
    }

    /** Total planted fraction, monotonic so follow-through never pulls the mob backwards. */
    public static float step(Style style, int windup, float tick) {
        float end = windup - .45f, start = Math.max(0, end - style.release - .65f);
        return smooth((tick - start) / (end - start));
    }

    /** Sample the single blade contact and any observed native follow-up beats in game ticks. */
    public static Frame sample(Style style, int windup, int duration, int[] repeats, float tick) {
        if (tick <= 0 || tick >= duration) return IDLE;
        Weights foot = lane(style, windup, duration, repeats, tick, -.85f);
        Weights core = lane(style, windup, duration, repeats, tick, -.38f);
        Weights edge = lane(style, windup, duration, repeats, tick, 0);
        Weights trail = lane(style, windup, duration, repeats, tick, .69f);
        float dip = style.drop * (.57f * foot.draw + foot.hit);
        if (style == Style.POUNCE || style == Style.FLAP)
            dip -= style.drop * 1.8f * Math.max(0, foot.hit - edge.hit);
        // A planted forward step remains extended for a moment after the hands recoil.
        float drive = .62f * foot.hit + .38f * core.hit - .16f * core.draw;
        return new Frame(foot, core, edge, trail, dip, drive);
    }

    private static Weights lane(
            Style style, int windup, int duration, int[] repeats, float tick, float offset) {
        float first = windup + offset;
        if (tick < first) {
            float start = Math.max(0, offset * .7f);
            float release = Math.max(first * .44f, first - style.release);
            float ready = Math.min(release, first * (style == Style.CRUSH ? .48f : .68f));
            float draw = smooth((tick - start) / Math.max(.25f, ready - start));
            float hit = strike((tick - release) / (first - release));
            return new Weights(draw * (1 - hit), hit);
        }
        int index = 0;
        float last = first;
        if (repeats != null) {
            for (int repeat : repeats) {
                float next = repeat + offset;
                if (tick < next) {
                    float phase = (tick - last) / (next - last);
                    if (style == Style.FLURRY) {
                        float cut = strike((phase - .39f) / .61f);
                        float carry = 1 - .28f * smooth(phase / .5f);
                        return (index & 1) == 0
                                ? new Weights(cut, carry * (1 - cut))
                                : new Weights(carry * (1 - cut), cut);
                    }
                    float recoil = smooth((phase - .09f) / .46f);
                    float hit = strike((phase - .57f) / .43f);
                    return new Weights(.78f * recoil * (1 - hit), 1 - recoil * (1 - hit));
                }
                last = next;
                index++;
            }
        }
        float wait =
                Math.min(
                        (duration - last) * .3f,
                        (style == Style.CRUSH ? 1.25f : style == Style.BEAM ? 2.8f : .55f)
                                + Math.max(0, -offset));
        float phase = (tick - last - wait) / (duration - last - wait);
        float weight = 1 - smooth(phase);
        // Brief counterweight at the end of a heavy swing, never another attack.
        float settle =
                (style == Style.CRUSH || style == Style.SWEEP ? .09f : .035f)
                        * smooth((phase - .43f) / .35f)
                        * (1 - smooth((phase - .78f) / .22f));
        return style == Style.FLURRY && (index & 1) != 0
                ? new Weights(weight, settle)
                : new Weights(settle, weight);
    }

    /** A cancellable warning never swings. Only the native contact/projectile activates release. */
    public static Frame warning(Style style, float tick) {
        float fade = 1 - smooth((tick - 6) / 3);
        Weights foot = new Weights(.8f * smooth(tick / 2) * fade, 0);
        Weights core = new Weights(.86f * smooth(tick / 2.8f) * fade, 0);
        Weights arm = new Weights(smooth(tick / 3.8f) * fade, 0);
        return new Frame(foot, core, arm, core, style.drop * foot.draw, -.2f * core.draw);
    }

    /** A sharp kick, a lower sustained brace, then a soft release when the stun ends. */
    public static float recoil(float age, float after) {
        return smooth(age / .85f)
                * (1 - .68f * smooth((age - .9f) / 3.4f))
                * (1 - smooth(after / 2.7f));
    }
}
