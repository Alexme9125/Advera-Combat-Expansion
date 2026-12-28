package com.advera.aif.client;

import com.advera.aif.PoiseSnapshot;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/** Anticipate the first planted pose while the server turns, brakes or lowers a multipart head. */
final class BossApproach {
    private BossApproach() {}

    static boolean active(PoiseClient.View view) {
        return view != null
                && view.state.phase() == PoiseSnapshot.WAITING
                && view.state.hint() >= PoiseSnapshot.DESCENDING
                && view.state.hint() <= PoiseSnapshot.LOWER_HEAD;
    }

    static void pose(Mob m, BossMotionBones.Body b, PoiseClient.View view, float partial) {
        float t = Math.max(0, m.level().getGameTime() - view.since + partial);
        var s = view.state;
        float weight = Mth.clamp(t / 3f, 0, 1);
        weight = weight * weight * (3 - 2 * weight);
        float swing = Mth.sin(t * .57f) * weight;
        if (s.hint() == PoiseSnapshot.TURN_LEFT || s.hint() == PoiseSnapshot.TURN_RIGHT) {
            float dir = s.hint() == PoiseSnapshot.TURN_LEFT ? -1 : 1;
            float step = Mth.clamp(t / 9f, 0, 1);
            float press = Mth.sin(Mth.PI * step), lift = Mth.sin(2 * Mth.PI * step) * press;
            b.turn(
                    12 * press,
                    -26 * dir * press,
                    dir * 9 * press,
                    "upperBody",
                    "body",
                    "BodyUpper");
            b.face(-6 * press, dir * 18 * press, -4 * press);
            b.edit(
                    38 * lift,
                    13 * dir * press,
                    4 * press,
                    .19f * Math.max(0, lift),
                    "rightLeg",
                    "right_leg",
                    "leg1");
            b.edit(
                    -38 * lift,
                    13 * dir * press,
                    -4 * press,
                    .19f * Math.max(0, -lift),
                    "leftLeg",
                    "left_leg",
                    "leg2");
            b.turn(
                    11 * press,
                    -28 * dir * press,
                    9 * lift,
                    "Tail_2",
                    "guardingRing",
                    "shieldJoint");
            b.turn(-21 * lift, 4 * press, -9 * press, "rightArm", "r_arm", "rightshoulder");
            b.turn(19 * lift, -4 * press, 9 * press, "leftArm", "l_arm", "leftshoulder");
            return;
        }
        if (s.hint() == PoiseSnapshot.LOWER_HEAD) {
            float sink = Mth.sin(Mth.PI * Mth.clamp(t / 10f, 0, 1));
            b.turn(8 * sink, 0, 2 * sink, "body", "body1");
            b.turn(-9 * sink, 4 * swing * sink, 0, "tail", "tail1");
            return;
        }
        glide(m, b, s, t, weight);
    }

    static void plant(Mob m, BossMotionBones.Body b, PoiseClient.View view, float partial) {
        if (view == null || view.descentSince < 0 || view.state.phase() != PoiseSnapshot.BROKEN)
            return;
        float t = m.level().getGameTime() - view.descentSince + partial;
        float weight = Mth.clamp(t / 3f, 0, 1);
        glide(m, b, view.state, t, weight * weight * (3 - 2 * weight));
    }

    private static void glide(
            Mob m, BossMotionBones.Body b, PoiseSnapshot s, float t, float weight) {
        float swing = Mth.sin(t * .57f) * weight;
        // Fold at speed and spread to brake near the surface.
        float speed = Mth.clamp((float) (m.yo - m.getY()) * 1.2f, 0, 1);
        float load = weight * (1 - speed);
        if (s.boss() >= 31 && s.boss() <= 33) {
            float pitch = 15 * speed * weight - 9 * load;
            b.turn(pitch, 0, 4 * swing, "BodyUpper");
            b.turn(-pitch * .7f, 5 * swing, 0, "Neck1");
            b.turn(-pitch * .45f, -4 * swing, 0, "Neck2");
            float flare = 25 * load + 9 * weight;
            b.turn(-18 * load, flare, 13 * swing + 23 * load, "armR1");
            b.turn(-18 * load, -flare, 13 * swing - 23 * load, "armL1");
            b.turn(12 * load, -flare * .7f, 11 * load, "armR2");
            b.turn(12 * load, flare * .7f, -11 * load, "armL2");
            b.turn(-20 * load, 0, 0, "ClawR");
            b.turn(-20 * load, 0, 0, "ClawL");
            for (int i = 1; i <= 4; i++)
                b.turn(4 * weight, 8 * weight * Mth.sin(.34f * t - i * .85f), 0, "Tail" + i);
        } else if (s.boss() == 6) {
            for (int i = 0; i < 9; i++)
                b.turn(16 * swing, 0, 21 * (i % 3 - 1) * weight, "tentacle_" + i, "tentacle" + i);
        } else {
            b.turn(14 * weight, 0, 4 * swing, "body", "torso", "upperBody", "slider");
            b.turn(
                    -30 * weight + 9 * swing,
                    4 * weight,
                    -37 * load,
                    "rightArm",
                    "r_arm",
                    "rightshoulder");
            b.turn(
                    -25 * weight - 8 * swing,
                    -4 * weight,
                    37 * load,
                    "leftArm",
                    "l_arm",
                    "leftshoulder");
            b.turn(-31 * weight, 0, 5 * weight, "rightLeg", "right_leg");
            b.turn(19 * weight, 0, -5 * weight, "leftLeg", "left_leg");
        }
    }
}
