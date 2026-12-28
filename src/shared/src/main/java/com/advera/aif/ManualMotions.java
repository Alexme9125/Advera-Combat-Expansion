package com.advera.aif;

import com.advera.aif.ExecutionChoreography.*;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import yesman.epicfight.api.animation.*;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.property.AnimationProperty.ActionAnimationProperty;
import yesman.epicfight.api.animation.types.*;
import yesman.epicfight.gameasset.Armatures;

/** In-place skeletal clips. Movement and contact are resolved separately on the server. */
final class ManualMotions {
    private static final Map<String, AnimationAccessor<? extends StaticAnimation>> clips =
            new LinkedHashMap<>();

    private ManualMotions() {}

    static void register(AnimationBuilder b) {
        clips.put("coil", b.<Slip>nextAccessor("manual/coil", Slip::new));
        for (String key :
                List.of(
                        "rush", "turn", "wind", "pull", "thrust", "spear", "tail", "hammer1",
                        "hammer2", "hammer3", "axe1", "axe2", "axe3", "great1", "great2",
                        "great3")) {
            clips.put(key, b.<Action>nextAccessor("manual/" + key, a -> new Action(a, key)));
        }
    }

    static void play(ServerPlayer p, String key) {
        PoiseWeapon.patch(p).playAnimationSynchronized(clips.get(key), 0);
    }

    static AnimationAccessor<? extends StaticAnimation> clip(String key) {
        return clips.get(key);
    }

    private static void inPlace(ActionAnimation a) {
        a.addProperty(
                ActionAnimationProperty.COORD,
                new TransformSheet(
                        new Keyframe[] {
                            new Keyframe(0, JointTransform.empty()),
                            new Keyframe(3, JointTransform.empty())
                        }));
        a.addProperty(ActionAnimationProperty.STOP_MOVEMENT, true);
        a.addProperty(ActionAnimationProperty.AFFECT_SPEED, false);
    }

    private static final class Slip extends DodgeAnimation {
        Slip(AnimationAccessor<Slip> a) {
            super(.01f, .2f, a, .6f, 1.65f, Armatures.BIPED);
            inPlace(this);
        }

        @Override
        public void loadAnimation() {
            animationClip = bake("coil");
        }
    }

    private static final class Action extends ActionAnimation {
        final String key;

        Action(AnimationAccessor<Action> a, String key) {
            super(.05f, a, Armatures.BIPED);
            this.key = key;
            inPlace(this);
            stateSpectrumBlueprint.removeState(EntityState.TURNING_LOCKED);
        }

        @Override
        public void loadAnimation() {
            animationClip = bake(key);
        }
    }

    private static Beat pose(
            int t,
            int turn,
            int lean,
            int dip,
            int side,
            int x,
            int y,
            int z,
            int yaw,
            int pitch,
            boolean joined) {
        return new Beat(
                t,
                turn,
                lean,
                side / 2,
                dip,
                side,
                0,
                new Grip(x, y, z, yaw, pitch, 8),
                joined ? null : new Grip(-38 - side, -29 + lean / 2, 28 + turn / 3, -20, 22, -10));
    }

    private static AnimationClip bake(String key) {
        List<Beat> keys = new ArrayList<>();
        boolean spear = key.equals("spear"),
                heavy = key.startsWith("hammer") || key.startsWith("great"),
                both = spear || heavy;
        int hit = 3, end = 6;
        keys.add(pose(0, -8, 5, 4, 0, 34, -39, 27, 10, 28, both));
        if (spear || key.equals("thrust")) {
            hit = 6;
            end = 14;
            keys.add(pose(3, -38, 4, 12, 6, 43, -12, 3, 0, 6, both));
            keys.add(pose(6, 42, 26, 18, -3, 5, -5, spear ? 39 : 65, 0, 0, both));
            keys.add(pose(9, 29, 22, 13, -2, 15, -9, 44, 5, 3, both));
        } else if (key.equals("tail")) {
            hit = 7;
            end = 16;
            keys.add(pose(3, -64, 13, 20, 12, 48, -6, 12, 83, 14, false));
            keys.add(pose(6, -108, 28, 24, 6, 57, -21, -6, 132, 5, false));
            keys.add(pose(8, 97, 30, 23, -9, -36, -13, 35, -72, 6, false));
            keys.add(pose(11, 52, 17, 12, -13, -15, -30, 24, -55, 19, false));
        } else if (heavy || key.startsWith("axe")) {
            int i = key.charAt(key.length() - 1) - '0';
            int sign = i == 2 ? -1 : 1;
            int yaw = key.startsWith("hammer") ? 0 : key.startsWith("great") ? 57 : 32;
            hit = i == 1 ? 10 : 6;
            end = hit + 12;
            keys.add(
                    pose(
                            hit - 3,
                            -sign * (26 + yaw / 2),
                            -19,
                            4,
                            9,
                            30 + sign * 11,
                            48,
                            6,
                            sign * yaw,
                            117,
                            both));
            keys.add(
                    pose(
                            hit,
                            sign * 32,
                            38,
                            i == 3 ? 30 : 21,
                            -8,
                            3,
                            -43,
                            36,
                            -sign * yaw / 3,
                            -32,
                            both));
            keys.add(
                    pose(hit + 3, sign * 40, 41, 26, -10, -7, -48, 28, -sign * yaw / 2, -42, both));
        } else {
            boolean air = key.equals("wind"), turn = key.equals("turn");
            end = key.equals("coil") || turn ? 4 : 6;
            hit = 2;
            keys.add(
                    pose(
                            2,
                            turn ? 36 : -27,
                            air ? 3 : 28,
                            air ? 2 : 25,
                            turn ? -13 : 11,
                            air ? 64 : 37,
                            air ? 1 : -26,
                            air ? 9 : 14,
                            57,
                            8,
                            false));
            keys.add(pose(end - 1, turn ? -19 : 28, 14, 10, 0, 40, -27, 32, 38, 20, false));
        }
        keys.add(pose(end, -8, 5, 4, 0, 34, -39, 27, 10, 28, both));
        return ExecutionRig.bake(new Move("skill", end, hit, both ? 23 : 0, keys));
    }
}
