package com.advera.aif;

import com.advera.aif.ExecutionChoreography.Beat;
import com.advera.aif.ExecutionChoreography.Grip;
import com.advera.aif.ExecutionChoreography.Move;
import java.util.ArrayList;
import java.util.List;
import yesman.epicfight.api.animation.AnimationClip;

/**
 * Biped targets for native Cataclysm actions. Frames 0..20 describe the windup and 20..36 describe
 * the follow-through. These are sampling coordinates, independent of use duration. Positions are
 * centimetres from shoulder centre in the rig's right, up, forward directions.
 */
final class CatSkillClips {
    private CatSkillClips() {}

    private static Grip grip(int right, int up, int forward, int yaw, int pitch, int roll) {
        return new Grip(right, up, forward, yaw, pitch, roll);
    }

    private static Grip palm(int right, int up, int forward) {
        return grip(right, up, forward, -17, 16, -12);
    }

    private static Beat key(
            int frame,
            int turn,
            int lean,
            int bank,
            int dip,
            int side,
            int step,
            Grip main,
            Grip support) {
        return new Beat(frame, turn, lean, bank, dip, side, step, main, support);
    }

    // For two hands on one shaft, the signed distance to the other palm is solved by the rig.
    private static Beat shaft(
            int frame, int turn, int lean, int bank, int dip, int side, int step, Grip main) {
        return key(frame, turn, lean, bank, dip, side, step, main, null);
    }

    private static Beat pair(int frame, int lean, int dip, int step, Grip right) {
        return key(
                frame,
                0,
                lean,
                0,
                dip,
                0,
                step,
                right,
                grip(
                        -right.right(),
                        right.up(),
                        right.forward(),
                        -right.azimuth(),
                        right.elevation(),
                        -right.twist()));
    }

    private static AnimationClip track(int gap, int accent, Beat... keys) {
        var frames = new ArrayList<Beat>(keys.length + 2);
        frames.add(key(0, -8, 5, 0, 4, 0, 0, grip(39, -40, 28, 8, 26, 10), palm(-39, -44, 22)));
        frames.addAll(List.of(keys));
        frames.add(key(36, -8, 5, 0, 4, 0, 0, grip(39, -40, 28, 8, 26, 10), palm(-39, -44, 22)));
        return ExecutionRig.bake(new Move("skill", 36, accent, gap, frames));
    }

    static AnimationClip bake(String id, boolean alternate) {
        return switch (id) {
            // A long draw along the ground, a sharp lift past the shoulder and a dead stop.
            case "the_incinerator" ->
                    track(
                            -22,
                            24,
                            shaft(3, -25, 19, -8, 16, 6, -2, grip(27, -26, 22, 57, -14, 34)),
                            shaft(8, -59, 32, -22, 30, 18, -18, grip(39, -35, -6, 125, -24, 66)),
                            shaft(12, -66, 21, -18, 24, 18, -20, grip(41, -8, 2, 137, 7, 69)),
                            shaft(16, -40, -6, -7, 10, 11, -13, grip(29, 25, 16, 145, 24, 83)),
                            shaft(20, -16, -24, -3, 5, 4, -8, grip(5, 46, 13, 166, 28, 148)),
                            shaft(21, -11, -26, 0, 3, 3, -6, grip(3, 46, 17, 170, 32, 153)),
                            shaft(22, -5, -15, 0, 1, 2, 8, grip(2, 43, 26, 0, 105, 0)),
                            shaft(23, 2, 8, 1, 6, 0, 22, grip(1, 18, 46, 0, 49, 0)),
                            shaft(24, 13, 41, 3, 34, -3, 34, grip(-2, -29, 46, -2, -23, 2)),
                            shaft(27, 14, 43, 3, 36, -3, 34, grip(-3, -29, 46, -2, -24, 3)),
                            shaft(30, 13, 34, 4, 28, -3, 26, grip(-1, -25, 45, -2, -15, 8)),
                            shaft(33, -10, 15, -4, 16, 4, 12, grip(12, -16, 33, 20, 19, 10)));
            case "the_annihilator" ->
                    track(
                            0,
                            24,
                            pair(4, 25, 23, -5, grip(30, -36, 38, -44, -18, 53)),
                            pair(9, 18, 25, -11, grip(69, -31, 19, 66, -33, 57)),
                            pair(14, 1, 11, -8, grip(82, 8, 0, 114, 9, 76)),
                            pair(20, -24, 6, -10, grip(53, 44, 2, 154, 31, 111)),
                            pair(21, -25, -5, 0, grip(46, 48, 8, 162, 43, 121)),
                            pair(22, -12, -11, 8, grip(37, 47, 24, 8, 100, 24)),
                            pair(23, 14, 6, 16, grip(34, 14, 50, 3, 39, 5)),
                            pair(24, 40, 33, 24, grip(29, -29, 45, -2, -31, 9)),
                            pair(25, 46, 38, 25, grip(27, -35, 40, -4, -38, 11)),
                            pair(28, 46, 38, 25, grip(27, -35, 40, -4, -38, 11)),
                            pair(31, 30, 26, 14, grip(39, -32, 36, 18, -8, 22)),
                            pair(34, 7, 9, 4, grip(58, -24, 23, 54, 12, 41)));
            // The Immolator seals a cross above the breastbone and forcefully tears it open.
            case "the_immolator" ->
                    track(
                            0,
                            23,
                            pair(5, 17, 18, -5, grip(73, -27, 19, 61, -16, 35)),
                            pair(10, -8, 7, 0, grip(60, 34, 15, 45, 57, 44)),
                            key(
                                    16,
                                    5,
                                    -15,
                                    4,
                                    5,
                                    0,
                                    -5,
                                    grip(12, 29, 46, -37, 47, 39),
                                    grip(-12, 19, 37, 38, 47, -41)),
                            key(
                                    20,
                                    6,
                                    -7,
                                    4,
                                    18,
                                    0,
                                    -7,
                                    grip(-7, 2, 43, -63, 42, 52),
                                    grip(5, -8, 29, 65, 46, -53)),
                            key(
                                    21,
                                    7,
                                    12,
                                    4,
                                    29,
                                    0,
                                    4,
                                    grip(-8, -13, 36, -58, 35, 51),
                                    grip(8, -22, 24, 59, 39, -54)),
                            pair(22, 3, 16, 7, grip(44, 0, 49, 4, 24, 53)),
                            pair(23, -14, 3, 1, grip(88, 11, 9, 73, 27, 73)),
                            pair(25, -24, 5, -7, grip(84, 20, -18, 104, 37, 82)),
                            pair(28, -22, 7, -9, grip(82, 15, -20, 109, 29, 80)),
                            pair(32, 5, 13, 0, grip(69, -21, -1, 79, -6, 54)));
            case "soul_render" -> halberd(alternate);
            case "void_forge" ->
                    track(
                            -23,
                            24,
                            shaft(20, -42, 6, -14, 15, 11, -9, grip(23, 31, 15, 161, 30, 115)),
                            shaft(21, -31, -17, -9, 4, 9, -7, grip(14, 42, 18, -15, 125, -37)),
                            shaft(22, -23, -15, -7, 2, 9, 4, grip(16, 43, 25, 6, 102, 11)),
                            shaft(23, 4, 12, 1, 14, 0, 19, grip(4, 9, 49, 4, 34, 13)),
                            shaft(24, 21, 37, 10, 30, -7, 29, grip(-5, -29, 48, -5, -34, 10)),
                            shaft(26, 25, 44, 13, 36, -9, 29, grip(-10, -34, 42, -10, -36, 14)),
                            shaft(29, 24, 43, 12, 35, -9, 28, grip(-10, -33, 42, -10, -35, 14)),
                            shaft(33, -3, 16, -3, 18, 1, 7, grip(12, -14, 38, 29, 19, 27)));
            case "infernal_forge" ->
                    track(
                            0,
                            23,
                            key(
                                    20,
                                    -61,
                                    -9,
                                    -19,
                                    7,
                                    15,
                                    -8,
                                    grip(52, 28, -6, 147, 31, 94),
                                    palm(-12, -11, 49)),
                            key(
                                    21,
                                    -42,
                                    -17,
                                    -15,
                                    -7,
                                    11,
                                    -6,
                                    grip(39, 48, 8, 91, 65, 94),
                                    palm(-6, 4, 52)),
                            key(
                                    22,
                                    -11,
                                    6,
                                    -3,
                                    2,
                                    5,
                                    9,
                                    grip(28, 28, 39, 21, 44, 43),
                                    palm(-35, -6, 38)),
                            key(
                                    23,
                                    27,
                                    42,
                                    18,
                                    33,
                                    -6,
                                    24,
                                    grip(-6, -31, 48, -9, -34, 38),
                                    palm(-60, 8, -4)),
                            key(
                                    24,
                                    43,
                                    48,
                                    25,
                                    38,
                                    -12,
                                    19,
                                    grip(-25, -35, 33, -18, -41, 59),
                                    palm(-56, 22, -17)),
                            key(
                                    26,
                                    43,
                                    48,
                                    25,
                                    38,
                                    -12,
                                    19,
                                    grip(-25, -35, 33, -18, -41, 59),
                                    palm(-56, 22, -17)),
                            key(
                                    29,
                                    12,
                                    19,
                                    4,
                                    21,
                                    -3,
                                    15,
                                    grip(10, -21, 53, 10, -4, 16),
                                    palm(-46, -9, 13)),
                            key(
                                    32,
                                    -31,
                                    -3,
                                    -11,
                                    8,
                                    9,
                                    0,
                                    grip(61, 13, 12, 64, 43, 51),
                                    palm(-17, -22, 39)));
            case "void_core" -> core(alternate);
            case "gauntlet_of_guard",
                    "gauntlet_of_bulwark",
                    "gauntlet_of_maelstrom",
                    "tidal_claws",
                    "meat_shredder" ->
                    channel(id, alternate);
            case "bulwark_of_the_flame", "azure_sea_shield", "black_steel_targe" ->
                    shield(id, alternate);
            case "coral_spear", "coral_bardiche", "astrape", "brontes", "ceraunus" ->
                    throwing(id, alternate);
            case "cursed_bow",
                    "wrath_of_the_desert",
                    "laser_gatling",
                    "wither_assault_shoulder_weapon",
                    "void_assault_shoulder_weapon" ->
                    ranged(id, alternate);
            default -> null;
        };
    }

    private static AnimationClip halberd(boolean ring) {
        var drag = shaft(5, -36, 22, -15, 22, 12, -8, grip(32, -28, 4, 52, -6, 51));
        var brace = shaft(13, -57, 16, -12, 21, 15, -16, grip(34, -12, -14, 16, 2, 62));
        var coil = shaft(20, -67, 28, -18, 31, 16, -21, grip(37, -26, -24, -4, -2, 76));
        if (ring)
            return track(
                    31,
                    24,
                    drag,
                    brace,
                    coil,
                    shaft(21, -75, 17, -15, 25, 16, -15, grip(53, -17, -23, 57, 4, 79)),
                    shaft(23, -22, 17, -5, 22, 8, 17, grip(27, -14, 22, 18, 6, 84)),
                    shaft(24, 26, 12, 9, 14, -5, 26, grip(9, -8, 44, -29, 6, 91)),
                    shaft(26, 84, -3, 22, 9, -16, 11, grip(-7, 3, 44, -114, 16, 93)),
                    shaft(29, 96, -2, 24, 12, -17, 3, grip(-9, -4, 39, -142, 11, 94)),
                    shaft(33, 26, 8, 12, 18, -7, 3, grip(10, -19, 42, -65, 14, 54)));
        return track(
                31,
                23,
                drag,
                brace,
                coil,
                shaft(21, -64, 23, -14, 22, 14, -6, grip(33, -24, -15, -5, -5, 76)),
                shaft(23, -20, 35, 2, 27, 2, 35, grip(9, -10, 45, -4, 3, 66)),
                shaft(25, -14, 37, 7, 26, 1, 38, grip(6, -10, 53, -3, 1, 64)),
                shaft(28, -15, 32, 5, 24, 0, 32, grip(7, -12, 49, -4, 4, 61)),
                shaft(31, -48, 8, -8, 14, 12, 1, grip(31, -12, -7, -4, 19, 54)));
    }

    private static AnimationClip core(boolean ring) {
        if (ring)
            return track(
                    0,
                    23,
                    key(20, 13, -15, 5, 6, -5, 0, grip(12, 29, 45, -22, 41, 47), palm(-17, 26, 39)),
                    key(21, 3, -24, 0, 2, -1, -5, grip(11, 40, 32, -12, 69, 45), palm(-11, 39, 29)),
                    key(23, 8, 39, 4, 34, -3, 8, grip(6, -31, 45, -4, -64, 15), palm(-9, -30, 46)),
                    key(
                            25,
                            11,
                            48,
                            9,
                            39,
                            -4,
                            9,
                            grip(5, -42, 36, -7, -76, 30),
                            palm(-13, -42, 39)),
                    key(28, 1, 24, 0, 20, 0, 0, grip(76, -25, 14, 75, -26, 51), palm(-74, -26, 16)),
                    key(31, -9, -8, -2, 7, 4, -3, grip(80, 2, -8, 82, 23, 65), palm(-70, 4, 13)));
        return track(
                0,
                22,
                key(20, -37, 0, -9, 11, 8, -7, grip(47, 8, 13, 19, 49, 52), palm(-12, -8, 40)),
                key(21, -47, -6, -11, 9, 11, -11, grip(58, 23, 4, 35, 43, 66), palm(-11, 1, 52)),
                key(22, 33, 25, 11, 21, -4, 27, grip(8, -12, 69, -6, -13, 22), palm(-48, -32, 2)),
                key(
                        24,
                        54,
                        31,
                        14,
                        26,
                        -11,
                        31,
                        grip(12, -22, 76, -12, -24, 41),
                        palm(-54, -21, -18)),
                key(
                        27,
                        48,
                        27,
                        12,
                        24,
                        -9,
                        27,
                        grip(11, -19, 74, -7, -17, 43),
                        palm(-52, -24, -12)),
                key(31, 21, 7, 6, 11, -4, 7, grip(28, 10, 48, 19, 50, 81), palm(-24, -21, 32)));
    }

    private static AnimationClip channel(String id, boolean alternate) {
        return switch (id) {
            case "gauntlet_of_guard" ->
                    track(
                            0,
                            20,
                            key(
                                    5,
                                    -39,
                                    14,
                                    -12,
                                    14,
                                    11,
                                    -8,
                                    grip(63, -13, 4, 43, 9, 26),
                                    palm(-11, -18, 44)),
                            key(
                                    12,
                                    32,
                                    19,
                                    9,
                                    17,
                                    -4,
                                    23,
                                    grip(10, 0, 73, -8, 2, 6),
                                    palm(-47, -31, 1)),
                            key(
                                    16,
                                    24,
                                    7,
                                    8,
                                    14,
                                    -4,
                                    12,
                                    grip(20, 4, 61, -14, 16, 37),
                                    palm(-38, -18, 25)),
                            key(
                                    20,
                                    9,
                                    -6,
                                    2,
                                    12,
                                    1,
                                    -7,
                                    grip(29, 1, 39, -22, 25, 71),
                                    palm(-21, -11, 39)),
                            key(
                                    23,
                                    -44,
                                    -11,
                                    -15,
                                    12,
                                    10,
                                    -11,
                                    grip(56, 8, 0, 41, 41, 78),
                                    palm(-10, -16, 46)),
                            key(
                                    26,
                                    -54,
                                    -6,
                                    -13,
                                    13,
                                    14,
                                    -12,
                                    grip(59, 1, -10, 58, 35, 68),
                                    palm(-8, -14, 51)),
                            key(
                                    31,
                                    -21,
                                    12,
                                    -5,
                                    11,
                                    4,
                                    0,
                                    grip(50, -24, 13, 29, 8, 21),
                                    palm(-27, -19, 30)));
            case "gauntlet_of_maelstrom" ->
                    track(
                            0,
                            24,
                            key(
                                    5,
                                    22,
                                    16,
                                    9,
                                    16,
                                    -7,
                                    8,
                                    grip(-4, -24, 49, -28, -19, 64),
                                    palm(-35, -18, 27)),
                            key(
                                    12,
                                    -21,
                                    4,
                                    -4,
                                    9,
                                    6,
                                    1,
                                    grip(68, 4, 20, 54, 31, 71),
                                    palm(-18, -28, 36)),
                            key(
                                    20,
                                    -45,
                                    -18,
                                    -11,
                                    4,
                                    12,
                                    -8,
                                    grip(39, 49, 14, 2, 76, 116),
                                    palm(-19, -10, 53)),
                            key(
                                    21,
                                    -44,
                                    -22,
                                    -13,
                                    2,
                                    10,
                                    -7,
                                    grip(34, 50, 11, 9, 80, 136),
                                    palm(-21, -13, 51)),
                            key(
                                    23,
                                    18,
                                    12,
                                    2,
                                    14,
                                    0,
                                    20,
                                    grip(11, 12, 61, -7, -4, 53),
                                    palm(-42, -19, 11)),
                            key(
                                    24,
                                    42,
                                    36,
                                    13,
                                    30,
                                    -10,
                                    27,
                                    grip(-3, -26, 58, -12, -44, 22),
                                    palm(-59, 7, -12)),
                            key(
                                    27,
                                    49,
                                    42,
                                    18,
                                    33,
                                    -11,
                                    25,
                                    grip(-10, -32, 56, -15, -61, 10),
                                    palm(-59, 13, -16)),
                            key(
                                    31,
                                    14,
                                    19,
                                    7,
                                    17,
                                    -4,
                                    9,
                                    grip(11, -9, 52, 3, 3, 40),
                                    palm(-41, -18, 13)));
            case "gauntlet_of_bulwark" -> bulwark(alternate);
            case "tidal_claws" ->
                    track(
                            0,
                            23,
                            key(
                                    4,
                                    -26,
                                    11,
                                    -7,
                                    16,
                                    8,
                                    -6,
                                    grip(47, -16, 17, 27, -17, 43),
                                    palm(-17, -13, 42)),
                            key(
                                    9,
                                    43,
                                    21,
                                    12,
                                    18,
                                    -7,
                                    19,
                                    grip(8, 9, 74, -5, 8, 14),
                                    palm(-44, -25, 1)),
                            key(
                                    15,
                                    34,
                                    5,
                                    6,
                                    16,
                                    -4,
                                    9,
                                    grip(4, 7, 72, -4, 8, 19),
                                    palm(-10, 0, 47)),
                            key(
                                    20,
                                    24,
                                    -11,
                                    4,
                                    18,
                                    -2,
                                    -11,
                                    grip(7, 5, 64, -8, 17, 39),
                                    palm(-12, -3, 47)),
                            key(
                                    23,
                                    -24,
                                    -17,
                                    -8,
                                    13,
                                    6,
                                    -17,
                                    grip(41, 7, 22, 42, 26, 76),
                                    palm(-27, 1, 40)),
                            key(
                                    25,
                                    -38,
                                    -17,
                                    -12,
                                    8,
                                    12,
                                    -11,
                                    grip(56, 3, 1, 63, 31, 82),
                                    palm(-41, -10, 30)),
                            key(
                                    31,
                                    -22,
                                    7,
                                    -7,
                                    11,
                                    6,
                                    2,
                                    grip(47, -19, 13, 32, 8, 22),
                                    palm(-27, -23, 32)));
            case "meat_shredder" ->
                    track(
                            22,
                            20,
                            shaft(4, -34, 17, -14, 16, 9, -4, grip(37, -20, 4, 12, 3, 55)),
                            shaft(10, -22, 19, -7, 16, 7, 9, grip(28, -19, 18, -14, 5, 68)),
                            shaft(16, -12, 23, -4, 20, 4, 18, grip(19, -14, 29, -12, 1, 71)),
                            shaft(20, 6, 28, 5, 22, -2, 26, grip(8, -16, 39, -6, -5, 83)),
                            shaft(22, 1, 24, 4, 18, -1, 18, grip(10, -14, 35, -9, -2, 80)),
                            shaft(25, -44, 2, -14, 9, 10, -10, grip(32, -5, 7, 26, 17, 61)),
                            shaft(30, -33, 8, -10, 13, 11, -5, grip(33, -17, 6, 14, 19, 57)));
            default -> throw new IllegalArgumentException(id);
        };
    }

    private static AnimationClip bulwark(boolean stop) {
        var cock =
                key(6, -47, 13, -16, 22, 11, -10, grip(48, -22, -5, 27, 6, 31), palm(-12, 0, 41));
        var brace =
                key(16, -60, 28, -23, 32, 17, -18, grip(53, -23, -19, 35, 9, 62), palm(-3, -4, 58));
        var pulse = key(20, 16, 15, 3, 12, -1, 14, grip(20, 11, 53, -6, 12, 22), palm(-45, -9, 27));
        if (stop)
            return track(
                    0,
                    20,
                    cock,
                    brace,
                    pulse,
                    key(23, -3, 21, 2, 28, 0, 5, grip(34, -3, 41, 13, -3, 37), palm(-28, -8, 35)),
                    key(
                            26,
                            -15,
                            25,
                            -7,
                            31,
                            5,
                            -4,
                            grip(48, -26, 20, 43, -12, 48),
                            palm(-23, -11, 37)),
                    key(
                            31,
                            -14,
                            21,
                            -5,
                            19,
                            6,
                            0,
                            grip(45, -24, 16, 29, -7, 33),
                            palm(-28, -21, 28)));
        return track(
                0,
                23,
                cock,
                brace,
                pulse,
                key(21, -17, 18, -5, 18, 5, 3, grip(38, 4, 26, 22, 10, 22), palm(-34, -13, 29)),
                key(23, 47, 36, 19, 28, -11, 37, grip(14, -2, 78, -7, 1, 61), palm(-47, -32, -16)),
                key(26, 52, 39, 20, 31, -15, 39, grip(12, -4, 79, -6, -1, 65), palm(-46, -33, -24)),
                key(29, 46, 36, 16, 28, -12, 35, grip(12, -6, 77, -9, -4, 66), palm(-52, -31, -19)),
                key(32, 11, 26, 1, 22, -5, 14, grip(33, -19, 42, 11, -15, 41), palm(-47, -16, 16)));
    }

    // The normal to the shield is local X. Keep the handle vertical throughout a block.
    private static AnimationClip shield(String id, boolean rush) {
        var raise = key(7, 21, 12, 7, 12, -4, 6, grip(14, -15, 43, 4, 72, -69), palm(-47, -20, 16));
        var wall = key(20, 42, 19, 8, 19, -9, 13, grip(4, -9, 55, 0, 91, -91), palm(-35, -21, 19));
        if (id.equals("black_steel_targe"))
            return track(
                    0,
                    20,
                    raise,
                    key(20, 25, 10, 4, 12, -4, 8, grip(15, -7, 52, 0, 83, -87), palm(-42, -24, 12)),
                    key(
                            24,
                            14,
                            12,
                            7,
                            13,
                            -6,
                            5,
                            grip(29, -17, 46, 7, 71, -68),
                            palm(-38, -28, 22)),
                    key(
                            30,
                            -12,
                            5,
                            -3,
                            7,
                            2,
                            0,
                            grip(46, -31, 26, 23, 42, -45),
                            palm(-34, -32, 27)));
        if (id.equals("azure_sea_shield"))
            return track(
                    0,
                    24,
                    raise,
                    key(20, 32, 12, 4, 14, -5, 9, grip(8, -6, 51, 0, 88, -82), palm(-42, -22, 15)),
                    key(
                            22,
                            2,
                            5,
                            -5,
                            21,
                            2,
                            -11,
                            grip(23, -13, 32, 9, 79, -72),
                            palm(-29, -19, 28)),
                    key(
                            24,
                            48,
                            17,
                            18,
                            15,
                            -11,
                            22,
                            grip(-3, 4, 63, -8, 104, -109),
                            palm(-45, -27, -4)),
                    key(
                            26,
                            63,
                            9,
                            23,
                            10,
                            -14,
                            19,
                            grip(-17, 12, 59, -18, 114, -119),
                            palm(-47, -24, -14)),
                    key(
                            30,
                            41,
                            13,
                            9,
                            15,
                            -8,
                            10,
                            grip(3, -4, 57, 0, 92, -87),
                            palm(-42, -21, 11)));
        if (rush)
            return track(
                    0,
                    23,
                    raise,
                    wall,
                    key(
                            22,
                            36,
                            31,
                            11,
                            25,
                            -10,
                            27,
                            grip(6, -9, 61, -3, 102, -96),
                            palm(-47, -21, -7)),
                    key(
                            24,
                            54,
                            39,
                            17,
                            33,
                            -13,
                            37,
                            grip(11, -13, 72, -2, 114, -103),
                            palm(-46, -31, -24)),
                    key(
                            29,
                            54,
                            38,
                            17,
                            32,
                            -13,
                            35,
                            grip(11, -13, 72, -2, 112, -103),
                            palm(-46, -31, -24)),
                    key(
                            32,
                            23,
                            26,
                            5,
                            25,
                            -7,
                            16,
                            grip(17, -16, 49, 3, 104, -94),
                            palm(-32, -15, 28)));
        return track(
                0,
                23,
                raise,
                wall,
                key(21, 9, 18, -2, 26, 1, -9, grip(17, -12, 32, 1, 82, -82), palm(-29, -15, 21)),
                key(23, 49, 27, 15, 23, -11, 28, grip(5, -4, 75, 0, 89, -97), palm(-58, -28, -9)),
                key(25, 53, 24, 16, 20, -12, 28, grip(6, -5, 74, -3, 91, -95), palm(-54, -26, -14)),
                key(29, 39, 19, 10, 20, -9, 13, grip(3, -7, 56, 0, 91, -94), palm(-37, -21, 16)));
    }

    private static AnimationClip throwing(String id, boolean alternate) {
        return switch (id) {
            // Low line cast from behind the ear. The empty hand keeps travelling after release.
            case "coral_spear" ->
                    track(
                            0,
                            22,
                            key(
                                    6,
                                    -34,
                                    9,
                                    -11,
                                    12,
                                    9,
                                    -6,
                                    grip(50, -7, 5, 13, 40, 19),
                                    palm(-19, -14, 34)),
                            key(
                                    14,
                                    -57,
                                    -5,
                                    -13,
                                    7,
                                    15,
                                    -13,
                                    grip(38, 29, -10, -4, 11, 15),
                                    palm(-6, 4, 65)),
                            key(
                                    20,
                                    -69,
                                    -11,
                                    -12,
                                    11,
                                    18,
                                    -17,
                                    grip(30, 32, -42, -11, -2, 8),
                                    palm(-5, 1, 72)),
                            key(
                                    21,
                                    -31,
                                    -3,
                                    -5,
                                    5,
                                    8,
                                    3,
                                    grip(40, 34, 3, -7, 1, 14),
                                    palm(-35, -5, 39)),
                            key(
                                    22,
                                    34,
                                    20,
                                    12,
                                    16,
                                    -5,
                                    26,
                                    grip(11, 6, 72, -6, -7, 41),
                                    palm(-50, -26, 1)),
                            key(
                                    25,
                                    58,
                                    34,
                                    17,
                                    26,
                                    -16,
                                    30,
                                    grip(-17, -23, 55, -38, -29, 68),
                                    palm(-48, -22, -27)),
                            key(
                                    30,
                                    23,
                                    18,
                                    6,
                                    14,
                                    -7,
                                    11,
                                    grip(-2, -24, 51, -24, -11, 41),
                                    palm(-36, -21, 14)));
            // A heavier, diagonal sidearm release for the bardiche.
            case "coral_bardiche" ->
                    track(
                            0,
                            23,
                            key(
                                    7,
                                    23,
                                    19,
                                    11,
                                    20,
                                    -6,
                                    6,
                                    grip(-3, -23, 43, -51, 12, 53),
                                    palm(-22, -24, 28)),
                            key(
                                    14,
                                    -23,
                                    14,
                                    -13,
                                    16,
                                    10,
                                    -7,
                                    grip(73, -13, 15, 41, 8, 71),
                                    palm(-9, 2, 48)),
                            key(
                                    20,
                                    -68,
                                    8,
                                    -27,
                                    24,
                                    19,
                                    -18,
                                    grip(63, 14, -30, 22, -8, 73),
                                    palm(-14, 19, 59)),
                            key(
                                    22,
                                    2,
                                    13,
                                    -3,
                                    14,
                                    0,
                                    14,
                                    grip(55, 2, 47, 12, -2, 56),
                                    palm(-35, -16, 21)),
                            key(
                                    23,
                                    41,
                                    17,
                                    14,
                                    15,
                                    -9,
                                    29,
                                    grip(5, 0, 72, -22, -3, 64),
                                    palm(-57, -18, -2)),
                            key(
                                    25,
                                    78,
                                    17,
                                    27,
                                    16,
                                    -18,
                                    24,
                                    grip(-32, 8, 36, -89, 12, 84),
                                    palm(-38, -31, -31)),
                            key(
                                    30,
                                    58,
                                    15,
                                    16,
                                    14,
                                    -12,
                                    12,
                                    grip(-16, -7, 38, -67, 8, 76),
                                    palm(-45, -24, -9)));
            // The lightning lance is first held upright, then levelled directly at the target.
            case "astrape" ->
                    track(
                            0,
                            22,
                            key(
                                    6,
                                    -11,
                                    11,
                                    -6,
                                    14,
                                    5,
                                    -5,
                                    grip(41, -6, 31, 28, 43, 44),
                                    palm(-32, -21, 24)),
                            key(
                                    13,
                                    -34,
                                    -18,
                                    -11,
                                    4,
                                    11,
                                    -6,
                                    grip(36, 46, 17, 16, 73, 66),
                                    palm(-8, -12, 46)),
                            key(
                                    20,
                                    -59,
                                    -23,
                                    -16,
                                    2,
                                    15,
                                    -12,
                                    grip(29, 41, -18, -7, 27, 37),
                                    palm(-6, 5, 70)),
                            key(
                                    21,
                                    -18,
                                    -7,
                                    -4,
                                    5,
                                    5,
                                    4,
                                    grip(31, 38, 16, -6, 11, 23),
                                    palm(-25, -9, 39)),
                            key(
                                    22,
                                    34,
                                    14,
                                    12,
                                    12,
                                    -7,
                                    24,
                                    grip(11, 11, 75, -3, -4, 43),
                                    palm(-51, -21, 7)),
                            key(
                                    24,
                                    44,
                                    22,
                                    14,
                                    20,
                                    -11,
                                    31,
                                    grip(10, 2, 79, -7, -9, 58),
                                    palm(-58, -19, -14)),
                            key(
                                    28,
                                    46,
                                    23,
                                    15,
                                    21,
                                    -11,
                                    30,
                                    grip(9, 1, 76, -9, -9, 55),
                                    palm(-55, -21, -14)),
                            key(
                                    32,
                                    8,
                                    6,
                                    4,
                                    9,
                                    -2,
                                    6,
                                    grip(34, 6, 39, 18, 46, 35),
                                    palm(-37, -24, 13)));
            case "brontes" ->
                    track(
                            0,
                            23,
                            key(
                                    5,
                                    21,
                                    23,
                                    12,
                                    23,
                                    -6,
                                    5,
                                    grip(8, -32, 45, -54, -19, 54),
                                    palm(-22, -19, 24)),
                            key(
                                    10,
                                    -23,
                                    29,
                                    -14,
                                    24,
                                    9,
                                    -10,
                                    grip(63, -34, 9, 99, -26, 69),
                                    palm(-12, -2, 42)),
                            key(
                                    15,
                                    -68,
                                    3,
                                    -19,
                                    16,
                                    16,
                                    -16,
                                    grip(56, 6, -32, 145, 11, 85),
                                    palm(-3, 11, 67)),
                            key(
                                    20,
                                    -63,
                                    -19,
                                    -24,
                                    7,
                                    14,
                                    -18,
                                    grip(41, 33, -31, 162, 31, 105),
                                    palm(-11, 12, 61)),
                            key(
                                    21,
                                    -38,
                                    -17,
                                    -12,
                                    0,
                                    9,
                                    -4,
                                    grip(39, 45, 12, -8, 93, -20),
                                    palm(-25, 8, 42)),
                            key(
                                    22,
                                    5,
                                    6,
                                    3,
                                    5,
                                    -1,
                                    17,
                                    grip(22, 25, 45, 18, 48, 17),
                                    palm(-43, -17, 23)),
                            key(
                                    23,
                                    38,
                                    25,
                                    19,
                                    21,
                                    -10,
                                    31,
                                    grip(5, -9, 66, -7, -9, 13),
                                    palm(-57, -14, -15)),
                            key(
                                    25,
                                    65,
                                    39,
                                    28,
                                    34,
                                    -18,
                                    24,
                                    grip(-20, -34, 38, -45, -57, 41),
                                    palm(-44, 8, -36)),
                            key(
                                    28,
                                    61,
                                    36,
                                    26,
                                    33,
                                    -17,
                                    23,
                                    grip(-18, -36, 41, -44, -56, 43),
                                    palm(-47, 4, -34)),
                            key(
                                    32,
                                    17,
                                    16,
                                    5,
                                    15,
                                    -5,
                                    5,
                                    grip(20, -34, 32, -2, -9, 17),
                                    palm(-42, -23, 19)));
            case "ceraunus" -> anchor(alternate);
            default -> throw new IllegalArgumentException(id);
        };
    }

    private static AnimationClip anchor(boolean waves) {
        var lift =
                key(7, 23, 16, 12, 20, -9, 7, grip(-1, -16, 45, -47, 34, 52), palm(-23, -16, 33));
        var twist =
                key(14, -33, 15, -12, 23, 9, -9, grip(65, -16, 11, 41, 24, 64), palm(-11, 6, 37));
        var cast =
                key(20, -72, 1, -22, 20, 18, -18, grip(52, 17, -29, 82, 13, 87), palm(-4, 13, 66));
        if (waves)
            return track(
                    0,
                    23,
                    lift,
                    twist,
                    cast,
                    key(21, -58, 9, -17, 24, 14, -9, grip(68, 9, -6, 79, 6, 85), palm(-15, 7, 54)),
                    key(23, 21, 21, 6, 26, -4, 23, grip(17, -8, 67, -3, 0, 87), palm(-52, -23, 4)),
                    key(
                            25,
                            77,
                            26,
                            24,
                            31,
                            -18,
                            16,
                            grip(-33, -7, 42, -92, -3, 98),
                            palm(-37, -33, -25)),
                    key(
                            28,
                            83,
                            24,
                            23,
                            29,
                            -20,
                            12,
                            grip(-31, -12, 39, -112, 1, 102),
                            palm(-31, -35, -31)),
                    key(
                            31,
                            39,
                            21,
                            14,
                            22,
                            -9,
                            4,
                            grip(-7, -16, 45, -64, 11, 78),
                            palm(-37, -27, 7)));
        return track(
                0,
                23,
                lift,
                twist,
                cast,
                key(21, -41, 7, -16, 12, 13, -9, grip(61, 20, 12, 35, 9, 71), palm(-21, 4, 46)),
                key(23, 32, 16, 13, 14, -8, 29, grip(8, 3, 72, -4, -4, 41), palm(-49, -16, 6)),
                key(
                        26,
                        62,
                        24,
                        11,
                        22,
                        -14,
                        24,
                        grip(-15, -19, 56, -36, -28, 42),
                        palm(-44, -17, -22)),
                key(31, 13, 8, 4, 14, -2, 6, grip(14, -15, 41, -5, 8, 15), palm(-42, -24, 22)));
    }

    // RenderTwoHandedRangedWeapon always places the item on Tool_L. The right hand
    // draws the string or closes around the trigger instead of carrying another weapon.
    private static AnimationClip ranged(String id, boolean alternate) {
        return switch (id) {
            case "cursed_bow" ->
                    track(
                            0,
                            21,
                            key(
                                    4,
                                    -18,
                                    19,
                                    -7,
                                    16,
                                    4,
                                    2,
                                    grip(16, -17, 38, 0, 0, 0),
                                    grip(-8, -21, 47, 6, 52, -22)),
                            key(
                                    9,
                                    -39,
                                    7,
                                    -4,
                                    12,
                                    8,
                                    5,
                                    grip(14, 3, 31, 0, 0, 0),
                                    grip(-6, 5, 63, 0, 64, -6)),
                            key(
                                    15,
                                    -58,
                                    1,
                                    -2,
                                    9,
                                    11,
                                    2,
                                    grip(18, 9, 12, 0, 0, 0),
                                    grip(-4, 4, 79, 0, 71, -2)),
                            key(
                                    20,
                                    -71,
                                    -3,
                                    -3,
                                    8,
                                    12,
                                    -2,
                                    grip(19, 11, 1, 0, 0, 0),
                                    grip(-6, 6, 85, 0, 72, -1)),
                            key(
                                    21,
                                    -77,
                                    -5,
                                    -5,
                                    8,
                                    14,
                                    -5,
                                    grip(23, 13, -22, 0, 0, 0),
                                    grip(-6, 9, 85, 0, 74, -2)),
                            key(
                                    23,
                                    -82,
                                    -6,
                                    -7,
                                    11,
                                    16,
                                    -8,
                                    grip(33, 14, -51, 0, 0, 0),
                                    grip(-7, 10, 84, 0, 76, -4)),
                            key(
                                    27,
                                    -74,
                                    -3,
                                    -6,
                                    9,
                                    14,
                                    -4,
                                    grip(43, 6, -38, 0, 0, 0),
                                    grip(-6, 5, 81, 0, 72, -3)),
                            key(
                                    32,
                                    -41,
                                    11,
                                    -7,
                                    16,
                                    8,
                                    2,
                                    grip(37, -17, 13, 0, 0, 0),
                                    grip(-10, -15, 56, 8, 53, -16)));
            case "wrath_of_the_desert" ->
                    track(
                            0,
                            22,
                            key(
                                    4,
                                    -28,
                                    23,
                                    -17,
                                    21,
                                    8,
                                    1,
                                    grip(18, -19, 27, 0, 0, 0),
                                    grip(-14, -23, 48, -22, 34, -53)),
                            key(
                                    11,
                                    -46,
                                    -7,
                                    -21,
                                    16,
                                    15,
                                    -7,
                                    grip(27, 18, 23, 0, 0, 0),
                                    grip(-7, 28, 65, -17, 56, -46)),
                            key(
                                    17,
                                    -64,
                                    7,
                                    -18,
                                    22,
                                    15,
                                    -3,
                                    grip(20, 11, 7, 0, 0, 0),
                                    grip(-9, 8, 78, -19, 53, -41)),
                            key(
                                    20,
                                    -71,
                                    6,
                                    -19,
                                    24,
                                    14,
                                    -2,
                                    grip(21, 9, -2, 0, 0, 0),
                                    grip(-8, 5, 84, -23, 51, -43)),
                            key(
                                    22,
                                    -79,
                                    -7,
                                    -27,
                                    18,
                                    17,
                                    -13,
                                    grip(43, 11, -36, 0, 0, 0),
                                    grip(-14, 19, 77, -31, 63, -59)),
                            key(
                                    25,
                                    -74,
                                    -2,
                                    -24,
                                    19,
                                    16,
                                    -9,
                                    grip(58, 8, -32, 0, 0, 0),
                                    grip(-11, 16, 75, -28, 61, -56)),
                            key(
                                    29,
                                    -48,
                                    18,
                                    -12,
                                    26,
                                    11,
                                    3,
                                    grip(59, -15, -4, 0, 0, 0),
                                    grip(-16, -17, 61, -9, 31, -41)),
                            key(
                                    33,
                                    -21,
                                    18,
                                    -9,
                                    18,
                                    5,
                                    3,
                                    grip(39, -23, 15, 0, 0, 0),
                                    grip(-19, -28, 48, 3, 36, -23)));
            case "laser_gatling" ->
                    track(
                            0,
                            19,
                            key(
                                    6,
                                    -24,
                                    17,
                                    -11,
                                    14,
                                    6,
                                    6,
                                    grip(32, -26, 19, 0, 0, 0),
                                    grip(-9, -29, 48, -6, -19, 2)),
                            key(
                                    13,
                                    -39,
                                    23,
                                    -8,
                                    19,
                                    9,
                                    9,
                                    grip(29, -17, 12, 0, 0, 0),
                                    grip(1, -12, 60, -9, 1, 3)),
                            key(
                                    20,
                                    -35,
                                    21,
                                    -7,
                                    18,
                                    8,
                                    8,
                                    grip(29, -16, 15, 0, 0, 0),
                                    grip(3, -11, 61, -9, 1, 3)),
                            key(
                                    22,
                                    -43,
                                    12,
                                    -12,
                                    14,
                                    11,
                                    -2,
                                    grip(32, -14, 9, 0, 0, 0),
                                    grip(6, -5, 51, -13, 11, 8)),
                            key(
                                    25,
                                    -38,
                                    18,
                                    -8,
                                    18,
                                    9,
                                    4,
                                    grip(28, -17, 15, 0, 0, 0),
                                    grip(2, -13, 58, -9, -2, 3)),
                            key(
                                    31,
                                    -23,
                                    18,
                                    -13,
                                    14,
                                    7,
                                    5,
                                    grip(34, -23, 18, 0, 0, 0),
                                    grip(-13, -27, 49, 2, -21, 6)));
            case "wither_assault_shoulder_weapon" -> cannon(false, alternate);
            case "void_assault_shoulder_weapon" -> cannon(true, false);
            default -> throw new IllegalArgumentException(id);
        };
    }

    private static AnimationClip cannon(boolean abyss, boolean grenade) {
        var lift =
                key(
                        6,
                        -18,
                        14,
                        -11,
                        17,
                        8,
                        6,
                        grip(35, -17, 19, 0, 0, 0),
                        grip(-3, -16, 49, -8, -17, 7));
        var seat =
                key(
                        13,
                        -38,
                        4,
                        -5,
                        11,
                        10,
                        1,
                        grip(29, 1, 13, 0, 0, 0),
                        grip(11, 9, 52, -14, 3, 0));
        if (abyss)
            return track(
                    0,
                    22,
                    lift,
                    seat,
                    key(
                            20,
                            -51,
                            12,
                            -14,
                            23,
                            14,
                            6,
                            grip(32, 4, 9, 0, 0, 0),
                            grip(10, 13, 54, -13, 7, 9)),
                    key(
                            21,
                            -59,
                            -8,
                            -18,
                            18,
                            16,
                            -13,
                            grip(33, 6, 0, 0, 0, 0),
                            grip(14, 18, 39, -17, 22, 12)),
                    key(
                            22,
                            -64,
                            -19,
                            -24,
                            17,
                            18,
                            -22,
                            grip(29, 4, -8, 0, 0, 0),
                            grip(17, 22, 34, -22, 34, 17)),
                    key(
                            25,
                            -61,
                            -15,
                            -23,
                            19,
                            17,
                            -19,
                            grip(30, 5, -6, 0, 0, 0),
                            grip(16, 20, 36, -19, 31, 14)),
                    key(
                            29,
                            -39,
                            17,
                            -9,
                            25,
                            9,
                            6,
                            grip(27, -6, 15, 0, 0, 0),
                            grip(6, 1, 53, -11, -3, 3)),
                    key(
                            32,
                            -27,
                            13,
                            -11,
                            17,
                            7,
                            6,
                            grip(36, -16, 18, 0, 0, 0),
                            grip(-7, -19, 49, -3, -16, 5)));
        var aim =
                key(
                        20,
                        -41,
                        7,
                        -4,
                        13,
                        10,
                        7,
                        grip(29, 3, 13, 0, 0, 0),
                        grip(13, 11, 54, -13, 1, 0));
        if (grenade)
            return track(
                    0,
                    22,
                    lift,
                    seat,
                    aim,
                    key(
                            22,
                            -48,
                            -13,
                            -8,
                            27,
                            11,
                            -9,
                            grip(32, 2, 7, 0, 0, 0),
                            grip(9, 22, 44, -10, 36, 3)),
                    key(
                            24,
                            -55,
                            -18,
                            -11,
                            29,
                            14,
                            -13,
                            grip(29, 2, 2, 0, 0, 0),
                            grip(8, 25, 40, -8, 43, 6)),
                    key(
                            28,
                            -36,
                            8,
                            -2,
                            26,
                            9,
                            4,
                            grip(33, -2, 15, 0, 0, 0),
                            grip(11, 13, 54, -12, 8, 2)),
                    key(
                            32,
                            -23,
                            19,
                            -9,
                            23,
                            6,
                            9,
                            grip(37, -14, 18, 0, 0, 0),
                            grip(-5, -11, 49, -7, -14, 6)));
        return track(
                0,
                21,
                lift,
                seat,
                aim,
                key(
                        21,
                        -53,
                        -7,
                        -9,
                        12,
                        14,
                        -13,
                        grip(31, 1, 3, 0, 0, 0),
                        grip(14, 14, 39, -16, 10, 4)),
                key(
                        23,
                        -57,
                        -9,
                        -13,
                        16,
                        16,
                        -16,
                        grip(34, -1, -4, 0, 0, 0),
                        grip(13, 15, 36, -16, 14, 5)),
                key(
                        26,
                        -40,
                        9,
                        -6,
                        16,
                        10,
                        4,
                        grip(29, 1, 14, 0, 0, 0),
                        grip(12, 11, 51, -12, 3, 1)),
                key(
                        31,
                        -29,
                        14,
                        -8,
                        14,
                        8,
                        6,
                        grip(33, -14, 16, 0, 0, 0),
                        grip(-3, -15, 51, -7, -12, 4)));
    }
}
