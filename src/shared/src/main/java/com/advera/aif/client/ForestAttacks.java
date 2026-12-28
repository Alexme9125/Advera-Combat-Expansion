package com.advera.aif.client;

import static com.advera.aif.ForestMoves.*;

import com.advera.aif.BossAccess;
import com.advera.aif.client.BossMotionBones.Body;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/** Offsets sampled on top of Twilight Forest's own pose. The common renderer restores the rig. */
final class ForestAttacks {
    private ForestAttacks() {}

    private static final float DEG = (float) (Math.PI / 180);

    // A rigid chest twist carries both shoulder sockets along a circular arc. The head stays
    // focused on the target. Native offhand shields and weapon layers follow the same arm joints.
    private static void twist(Body b, float pitch, float yaw, float roll, float reach) {
        b.turn(pitch, yaw, roll, "body", "torso");
        float x = reach * (1 - Mth.cos(yaw * DEG)),
                z = reach * Mth.sin(yaw * DEG),
                y = reach * Mth.sin(roll * DEG);
        b.shift(x, -y, z, "rightArm");
        b.shift(-x, y, -z, "leftArm");
        b.turn(0, yaw, roll, "rightArm");
        b.turn(0, yaw, roll, "leftArm");
        b.face(pitch * .38f, -yaw * .22f, roll * .45f);
    }

    // The only root offsets are visual. No changes to hitboxes, collision, AI or eye positions.
    private static void lean(PoseStack stack, float stride, float height, float pitch, float bank) {
        stack.translate(0, -height, -stride);
        stack.translate(0, .72, 0);
        stack.mulPose(Axis.XP.rotationDegrees(pitch));
        stack.mulPose(Axis.ZP.rotationDegrees(bank));
        stack.translate(0, -.72, 0);
    }

    static void pose(Mob m, int id, Body b, AttackFrame f, PoseStack stack) {
        float t = f.age(), h = f.impact();
        float w = f.envelope(h == 0 ? 0 : Math.min(5, h * .65f), Math.min(7, f.duration() * .44f));
        float hit = f.pulse(h + .75f, 4.7f);
        float gather = h > 0 ? f.ramp(0, Math.max(1, h * .7f)) * (1 - f.ramp(h - 4, h)) : 0;
        float sway = Mth.sin(.26f * t) * w;
        switch (f.key()) {
            case COIL -> {
                float tight = w * (.55f + .45f * f.ramp(0, h));
                b.face(14 * tight, -15 * sway, 12 * tight);
                b.turn(-22 * tight, 0, 8 * sway, "tongue");
                lean(stack, -.14f * tight, .13f * tight, -7 * tight, 6 * sway);
            }
            case RUSH -> {
                b.face(-17 * w + 9 * hit, 5 * sway, -6 * sway);
                b.turn(16 * w, 0, 0, "tongue");
                lean(stack, .23f * hit, -.12f * w, 8 * w, -4 * sway);
            }
            case BOLT, BOMB, DRAIN, CALL, SABER, VANISH -> lich(b, f, stack, w, hit, sway);
            case QUAKE, HORNS, CLEAVE -> bull(b, f, stack, w, hit, gather);
            case BITE, FIRE, MORTAR -> {
                // Each head has its own native mouth and neck spline. Only give the trunk a
                // corresponding weight transfer, leaving simultaneous attacks on other necks
                // intact.
                float side = (f.variant() & 1) == 0 ? 1 : -1;
                b.turn(-5 * gather + 6 * hit, side * 4 * w, -side * 3 * hit, "body", "body1");
                b.turn(4 * gather - 7 * hit, -side * 8 * w, 0, "tail", "tail1");
                b.turn(9 * hit, 0, 3 * w, "leg1", "right_leg");
                b.turn(-5 * hit, 0, -3 * w, "leg2", "left_leg");
            }
            case MUSTER, LUNGE, AXE, PICKS, BASH -> knight(b, f, stack, w, hit, sway);
            case VOLLEY, RAIN -> {
                float fan = f.key() == RAIN ? .65f * w + .25f * sway : h == 0 ? hit : gather;
                b.turn(-7 * gather + 12 * hit, 5 * sway, -4 * w, "body");
                for (int i = 0; i < 9; i++) {
                    float row = i / 3 - 1, col = i % 3 - 1;
                    b.turn(
                            (19 * fan - 17 * hit) * row - 8 * hit,
                            8 * sway,
                            -(24 * fan - 13 * hit) * col,
                            "tentacle_" + i,
                            "tentacle" + i,
                            "tentacle_" + i + "_base");
                }
                lean(stack, -.24f * hit, .13f * sway, -4 * hit, 3 * sway);
            }
            case ICE, TOSS, FRENZY, LAND -> yeti(b, f, stack, w, hit, sway);
            case SUMMON, DROP, BEAM, CRUSH, SKATE -> queen(b, f, stack, w, hit, sway);
            default -> {}
        }
    }

    private static void lich(
            Body b, AttackFrame f, PoseStack stack, float w, float hit, float sway) {
        float t = f.age();
        if (f.key() == SABER) {
            // The unshielded sword phase cuts across the chest and follows through on the hips.
            float cross = (1 - 2 * f.ramp(.5f, 5)) * w;
            twist(b, 13 * hit, 38 * cross, -9 * w, 5);
            b.turn(-34 * w, 27 * cross, -38 * cross, "rightArm");
            b.turn(58 * w, -15 * w, 18 * w, "leftArm");
            b.turn(-17 * w, 0, 6 * w, "leftLeg");
            b.turn(12 * w, 0, -4 * w, "rightLeg");
            lean(stack, .19f * hit, 0, 7 * hit, 0);
        } else if (f.key() == DRAIN || f.key() == CALL) {
            float draw = f.key() == CALL ? hit : f.ramp(0, f.impact()) * w;
            twist(b, -12 * w + 21 * draw, 8 * sway, 3 * sway, 5);
            b.turn(17 * w - 61 * draw, 13 * w - 33 * draw, -38 * w + 30 * draw, "rightArm");
            b.turn(49 * w + 27 * draw, -31 * w + 24 * draw, 18 * w - 29 * draw, "leftArm");
            b.face(-19 * w + 17 * draw, 0, 0);
            b.turn(14 * draw, 0, 0, "cloak");
            lean(stack, -.1f * draw, .085f * w, -5 * draw, 0);
        } else if (f.key() == VANISH) {
            twist(b, 12 * w, -31 * w, 8 * w, 5);
            b.turn(-42 * w, 19 * w, -27 * w, "rightArm");
            b.turn(75 * w, -29 * w, 29 * w, "leftArm");
            b.turn(22 * w, 0, 7 * w, "cloak");
        } else {
            boolean bomb = f.key() == BOMB;
            float coil = f.impact() > 0 ? f.ramp(0, f.impact() * .6f) * w : 0;
            float thrust = f.impact() == 0 ? w : 0;
            float turn = (bomb ? 33 : 22) * coil - 26 * thrust;
            twist(b, -10 * coil + 14 * thrust, turn, 7 * coil - 8 * thrust, 5);
            b.turn(
                    (bomb ? -55 : 17) * coil - 14 * thrust,
                    19 * coil + 27 * thrust,
                    -36 * coil + 12 * thrust,
                    "rightArm");
            b.turn(
                    75 * coil + 96 * thrust,
                    -12 * coil + 23 * thrust,
                    -30 * coil - 12 * thrust,
                    "leftArm");
            b.shift(0, 0, -2.2f * thrust, "leftArm");
            b.turn(10 * coil + 24 * thrust, 0, 7 * sway, "cloak");
            b.turn(.8f * turn, 0, 0, "rightLeg");
            b.turn(-.4f * turn, 0, 0, "leftLeg");
            lean(stack, .15f * thrust - .05f * coil, .025f * sway, 4 * thrust, -3 * coil);
        }
    }

    // The legacy model calls its front pair leg3/leg4. The two modern rigs give
    // those hooves names and use different pivot heights during the native rear.
    private static void hoof(
            Body b,
            String name,
            String legacy,
            float lift,
            float plant,
            float compression,
            float side) {
        if (!(BossAccess.get(b.model(), name) instanceof ModelPart)) name = legacy;
        if (!(BossAccess.get(b.model(), name) instanceof ModelPart leg)) return;
        float pitch = (side > 0 ? -23 : -15) * lift;
        float landing = (side > 0 ? -8 : 7) * compression;
        float correction = (landing - leg.xRot / DEG) * plant;
        b.shift(0, (12 - leg.y + 1.65f * compression) * plant, (-4 - leg.z) * plant, name);
        b.edit(
                pitch + correction,
                0,
                side * (8 * lift + 4 * compression),
                .13f * compression,
                name);
    }

    private static void bull(
            Body b, AttackFrame f, PoseStack stack, float w, float hit, float gather) {
        if (f.key() == QUAKE) {
            // Use the same signed contact time on the countdown and native release tracks.
            // The original rear eases off for six ticks. Bring the actual front knees down
            // before the dust spreads, then compress the shoulder girdle above planted feet.
            float h = f.impact();
            float loaded = h == 0 ? 1 : f.ramp(0, Math.max(1, h * .68f));
            float drop = f.ramp(h - 5, h);
            float lift = loaded * (1 - drop);
            float planted = drop * (1 - f.ramp(h + 5, h + 8));
            float press = drop * (1 - f.ramp(h + .9f, h + 5.6f));
            float rebound = f.pulse(h + 5.7f, 3.7f);
            float brace = drop * (1 - f.ramp(h + 8, h + 15));
            float compression = .76f * press + .24f * f.pulse(h + 1, 2);
            twist(
                    b,
                    -14 * lift + 27 * press + 6 * brace - 9 * rebound,
                    19 * lift - 14 * press,
                    6 * lift - 5 * press,
                    6);
            b.turn(
                    -51 * lift + 37 * press - 20 * brace - 14 * rebound,
                    -10 * lift,
                    -26 * lift + 13 * press,
                    "rightArm");
            b.turn(-74 * lift - 40 * press + 13 * rebound, -22 * lift, 36 * lift, "leftArm");
            b.face(-12 * lift + 18 * press - 10 * rebound, 0, 0);
            var torso = BossAccess.get(b.model(), "cowTorso");
            if (!(torso instanceof ModelPart)) torso = BossAccess.get(b.model(), "cowbody");
            float level = torso instanceof ModelPart part ? (90 - part.xRot / DEG) * planted : 0;
            b.turn(level - 8 * lift + 7 * press - 3 * rebound, 0, 0, "cowTorso", "cowbody");
            hoof(b, "rightFrontLeg", "leg3", lift, planted, compression, 1);
            hoof(b, "leftFrontLeg", "leg4", lift, planted, compression, -1);
            b.turn(8 * lift - 12 * press, 0, 5 * press, "rightBackLeg", "leg1");
            b.turn(-5 * lift + 8 * press, 0, -5 * press, "leftBackLeg", "leg2");
            b.shift(0, 2.6f * compression - .8f * rebound, -.8f * press, "body");
            b.shift(0, 2.6f * compression - .8f * rebound, -.8f * press, "head");
            b.shift(0, 1.9f * compression, 0, "cowTorso", "cowbody");
        } else if (f.key() == HORNS) {
            twist(b, 20 * w, 10 * gather, 0, 6);
            b.face(21 * w - 17 * hit, 0, 0);
            b.turn(29 * w, -12 * w, -24 * w, "rightArm");
            b.turn(-34 * w, 9 * w, 18 * w, "leftArm");
            b.turn(-15 * gather, 0, 0, "rightBackLeg", "leg3");
            lean(stack, .11f * hit, -.08f * w, 6 * w, 0);
        } else {
            float arc = (1 - f.ramp(0, 6) * 2) * w;
            twist(b, 12 * w, 28 * arc, 9 * arc, 6);
            b.turn(-59 * w + 24 * hit, 32 * arc, -24 * arc, "rightArm");
            b.turn(33 * w, -16 * arc, 17 * w, "leftArm");
            b.turn(-9 * w, -8 * arc, 0, "cowTorso", "cowbody");
        }
    }

    private static void knight(
            Body b, AttackFrame f, PoseStack stack, float w, float hit, float sway) {
        float style = f.variant(), t = f.age();
        if (f.key() == MUSTER) {
            float draw = f.ramp(Math.max(0, f.impact() - 22), f.impact());
            float guard = w * (.52f + .48f * draw);
            twist(b, -9 * guard, 24 * guard, -9 * guard, 5);
            b.turn(
                    (style == 0 ? -64 : style == 1 ? -126 : -84) * guard,
                    29 * guard,
                    -39 * guard,
                    "rightArm");
            b.turn(-66 * guard, -23 * guard, 13 * guard, "leftArm");
            b.turn(-14 * guard, 0, 8 * guard, "rightLeg");
            b.turn(25 * guard, 0, -12 * guard, "leftLeg");
            lean(stack, -.22f * guard, .08f * sway, -6 * guard, 4 * sway);
        } else if (f.key() == AXE || f.key() == PICKS) {
            float period = Math.max(4, style), phase = t * 2 * Mth.PI / period;
            float sweep = Mth.sin(phase) * w, throwHand = Mth.cos(phase) * w;
            boolean axe = f.key() == AXE;
            twist(b, 6 * throwHand, (axe ? -22 : 33) * sweep, 9 * throwHand, 5);
            b.turn(
                    -82 * w + (axe ? 38 : 13) * sweep,
                    21 * throwHand,
                    (axe ? -16 : -42) * w + 18 * sweep,
                    "rightArm");
            b.turn(-37 * w, -23 * w, axe ? 18 * w : 54 * w, "leftArm");
            b.turn(12 * sweep, 0, 0, "leftLeg");
            b.turn(-12 * sweep, 0, 0, "rightLeg");
            lean(stack, .08f * throwHand, .04f * sweep, 0, 5 * sweep);
        } else {
            boolean bash = f.key() == BASH;
            float stab = f.variant() == 2 ? w : hit;
            float turn = (bash ? 1 : -1) * (23 * w + 13 * stab);
            twist(b, 16 * stab, turn, -7 * stab, 5);
            b.turn(bash ? -36 * w : -87 * w, bash ? 20 * w : 31 * stab, -14 * w, "rightArm");
            b.turn(bash ? -87 * w : 15 * w, bash ? -38 * stab : -18 * w, 22 * w, "leftArm");
            b.shift(0, 0, -2.5f * stab, bash ? "leftArm" : "rightArm");
            b.turn(43 * w, -9 * w, 10 * w, "rightLeg");
            b.turn(-27 * w, 0, -8 * w, "leftLeg");
            lean(stack, .31f * stab, .05f * sway, 13 * stab, 6 * w);
        }
    }

    private static void yeti(
            Body b, AttackFrame f, PoseStack stack, float w, float hit, float sway) {
        boolean prepare = f.impact() > 0;
        switch (f.key()) {
            case ICE -> {
                float pull = prepare ? w : 0, cast = prepare ? 0 : w;
                twist(b, -11 * pull + 17 * cast, 16 * pull - 17 * cast, 4 * w, 23);
                b.turn(-56 * pull + 31 * cast, -18 * w, -31 * pull + 18 * cast, "rightArm");
                b.turn(22 * pull + 55 * cast, -9 * w, 17 * w, "leftArm");
                b.turn(-17 * pull, 0, 0, "rightLeg");
                b.turn(18 * pull, 0, 0, "leftLeg");
                lean(stack, .17f * cast - .13f * pull, 0, 7 * cast, 3 * pull);
            }
            case TOSS -> {
                // While a rider is attached, movement stays on the joints around the passenger.
                float fling = prepare ? 0 : w;
                b.face(-13 * w + 27 * fling, 0, 0);
                b.turn(-13 * w + 31 * fling, 16 * w, -19 * w, "rightArm");
                b.turn(-13 * w + 31 * fling, -16 * w, 19 * w, "leftArm");
                b.turn(-10 * w, 0, 0, "rightLeg");
                b.turn(14 * w, 0, 0, "leftLeg");
                if (!prepare) lean(stack, .16f * hit, -.05f * w, 14 * fling, 0);
            }
            case LAND -> {
                b.face(18 * w, 0, 0);
                b.turn(69 * w, -14 * w, -22 * w, "rightArm");
                b.turn(69 * w, 14 * w, 22 * w, "leftArm");
                b.edit(-18 * w, 0, 8 * w, .2f * w, "rightLeg");
                b.edit(-18 * w, 0, -8 * w, .2f * w, "leftLeg");
                lean(stack, 0, -.19f * hit, 9 * w, 0);
            }
            default -> {
                b.face(-9 * w, 8 * sway, 0);
                b.turn(-18 * w + 23 * sway, 0, -16 * w, "rightArm");
                b.turn(-18 * w - 23 * sway, 0, 16 * w, "leftArm");
                b.turn(19 * sway, 0, 0, "rightLeg");
                b.turn(-19 * sway, 0, 0, "leftLeg");
                lean(stack, 0, 0, -4 * w, 6 * sway);
            }
        }
    }

    private static void queen(
            Body b, AttackFrame f, PoseStack stack, float w, float hit, float sway) {
        boolean fired = f.impact() == 0;
        switch (f.key()) {
            case SUMMON -> {
                float open = fired ? w : 0;
                twist(b, 6 * w, 16 * sway, 0, 5);
                b.face(-21 * w + 16 * open, 0, 0);
                b.turn(-111 * w + 44 * open, 18 * w, -27 * w - 24 * open, "rightArm");
                b.turn(-91 * w + 34 * open, -23 * w, 38 * w + 21 * open, "leftArm");
                lean(stack, 0, .08f * sway - .09f * open, -5 * w, 4 * sway);
            }
            case DROP, CRUSH -> {
                float fold = fired ? w : 0, land = f.key() == CRUSH ? w : 0;
                float spread = w - fold;
                b.face(19 * spread - 12 * fold, 0, 0);
                b.turn(
                        -49 * spread + 19 * fold - 74 * land,
                        21 * spread,
                        -63 * spread - 8 * fold - 44 * land,
                        "rightArm");
                b.turn(
                        -49 * spread + 19 * fold - 74 * land,
                        -21 * spread,
                        63 * spread + 8 * fold + 44 * land,
                        "leftArm");
                b.turn(-29 * spread - 22 * land, 9 * w, 0, "rightLeg");
                b.turn(19 * spread + 11 * land, -8 * w, 0, "leftLeg");
                lean(stack, 0, .07f * sway - .12f * land, 6 * fold, -7 * spread);
            }
            case BEAM -> {
                // Her own model raises both arms before casting and aims them as the beam opens.
                float aim = fired ? w : 0, draw = w - aim;
                twist(b, -7 * draw + 6 * aim, 7 * sway, 0, 5);
                b.turn(32 * draw + 6 * aim, 10 * draw - 9 * aim, -38 * draw - 12 * aim, "rightArm");
                b.turn(32 * draw + 6 * aim, -10 * draw + 9 * aim, 38 * draw + 12 * aim, "leftArm");
                b.turn(24 * aim, 0, 7 * w, "rightLeg");
                b.turn(-17 * aim, 0, -5 * w, "leftLeg");
                lean(stack, -.12f * hit, .04f * sway, -5 * draw, 2 * sway);
            }
            default -> {
                twist(b, 9 * w, 34 * w, -12 * w, 5);
                b.turn(-48 * w, -25 * hit, -45 * w, "rightArm");
                b.turn(-16 * w, -20 * hit, 31 * w, "leftArm");
                lean(stack, .18f * w, 0, 6 * hit, 8 * w);
            }
        }
    }

    static void effects(Mob m, int id, AttackFrame f, AttackFx fx) {
        ForestSigns.draw(m, f, fx);
    }
}
