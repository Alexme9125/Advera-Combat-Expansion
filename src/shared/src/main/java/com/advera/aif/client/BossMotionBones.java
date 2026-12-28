package com.advera.aif.client;

import com.advera.aif.BossAccess;
import com.advera.aif.BossMotionStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Optional native model joints. Preserve every transform owned by the original renderer. */
public final class BossMotionBones {
    private static final float RAD = (float) Math.PI / 180;
    private static final Map<Object, Rig> RIGS = new WeakHashMap<>();

    private BossMotionBones() {}

    private interface Bone {
        Runnable turn(float x, float y, float z, float projection) throws IllegalAccessException;
    }

    private static Bone bone(Object joint) {
        if (joint instanceof ModelPart p)
            return (x, y, z, projection) -> {
                float a = p.xRot, b = p.yRot, c = p.zRot, s = p.yScale;
                p.xRot += x;
                p.yRot += y;
                p.zRot += z;
                p.yScale *= projection;
                return () -> {
                    p.xRot = a;
                    p.yRot = b;
                    p.zRot = c;
                    p.yScale = s;
                };
            };
        if (joint == null) return null;
        try {
            var cls = joint.getClass();
            Field ax = cls.getField("rotateAngleX"),
                    ay = cls.getField("rotateAngleY"),
                    az = cls.getField("rotateAngleZ");
            if (ax.getType() != float.class
                    || ay.getType() != float.class
                    || az.getType() != float.class) return null;
            return (x, y, z, projection) -> {
                float a = ax.getFloat(joint), b = ay.getFloat(joint), c = az.getFloat(joint);
                ax.setFloat(joint, a + x);
                ay.setFloat(joint, b + y);
                az.setFloat(joint, c + z);
                return () -> {
                    try {
                        ax.setFloat(joint, a);
                        ay.setFloat(joint, b);
                        az.setFloat(joint, c);
                    } catch (IllegalAccessException ignored) {
                    }
                };
            };
        } catch (ReflectiveOperationException | SecurityException ignored) {
            return null;
        }
    }

    private static String clean(String key) {
        return key.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private static final class Rig {
        final Map<String, Bone> names = new HashMap<>();
        final Map<Bone, ModelPart> pixels = new java.util.IdentityHashMap<>();
        final List<Runnable> undo = new ArrayList<>();
        final List<ModelPart> parts = new ArrayList<>();
        Method cube;
        DragonSockets sockets;

        Rig(Object model) {
            if (model instanceof HumanoidModel<?> h) {
                add("head", h.head);
                add("hat", h.hat);
                add("body", h.body);
                add("rightarm", h.rightArm);
                add("leftarm", h.leftArm);
                add("rightleg", h.rightLeg);
                add("leftleg", h.leftLeg);
            }
            // Both Tabula implementations expose named dragon and sea-serpent joints.
            try {
                cube = model.getClass().getMethod("getCube", String.class);
            } catch (ReflectiveOperationException | SecurityException ignored) {
            }
            for (Class<?> c = model.getClass();
                    c != null && c != Object.class;
                    c = c.getSuperclass()) {
                for (var f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    try {
                        if (!f.trySetAccessible()) continue;
                        Object o = f.get(model);
                        add(f.getName(), o);
                        if (o instanceof ModelPart p) parts.add(p);
                    } catch (IllegalAccessException | SecurityException ignored) {
                    }
                }
            }
        }

        void add(String name, Object o) {
            var b = bone(o);
            if (b != null) {
                names.putIfAbsent(clean(name), b);
                if (o instanceof ModelPart p) pixels.put(b, p);
            }
        }

        Bone find(Object model, String key) {
            var normalized = clean(key);
            if (names.containsKey(normalized)) return names.get(normalized);
            Bone b = null;
            for (var p : parts)
                if (p.hasChild(key)) {
                    b = bone(p.getChild(key));
                    pixels.put(b, p.getChild(key));
                    break;
                }
            if (b == null && cube != null)
                try {
                    b = bone(cube.invoke(model, key));
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                }
            names.put(normalized, b);
            return b;
        }

        void reset() {
            for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
            undo.clear();
        }
    }

    record Body(Object model, Rig rig, float weight) {
        void shift(float x, float y, float z, String... names) {
            for (String name : names) {
                var part = rig.pixels.get(rig.find(model, name));
                if (part == null) continue;
                float a = part.x, b = part.y, c = part.z;
                part.x += weight * x;
                part.y += weight * y;
                part.z += weight * z;
                rig.undo.add(
                        () -> {
                            part.x = a;
                            part.y = b;
                            part.z = c;
                        });
                break;
            }
        }

        void edit(float pitch, float yaw, float bank, float shorten, String... alternatives) {
            for (String name : alternatives) {
                Bone b = rig.find(model, name);
                if (b == null) continue;
                try {
                    float f = RAD * weight;
                    rig.undo.add(b.turn(pitch * f, yaw * f, bank * f, 1 - weight * shorten));
                } catch (IllegalAccessException ignored) {
                }
                break;
            }
        }

        void turn(float pitch, float yaw, float bank, String... names) {
            edit(pitch, yaw, bank, 0, names);
        }

        void face(float pitch, float yaw, float bank) {
            turn(pitch, yaw, bank, "Head", "Head1", "headbase");
            if (model instanceof HumanoidModel<?>) turn(pitch, yaw, bank, "hat");
        }

        void arms(float right, float left, float spread) {
            turn(right, 4, -spread, "rightarm", "r_arm", "armr1", "rightshoulder");
            turn(left, -4, spread, "leftarm", "l_arm", "arml1", "leftshoulder");
        }

        void knee(boolean right) {
            // Vanilla single-piece legs need the projected length of a bent knee.
            edit(right ? -32 : 15, 8, 6, right ? .39f : .25f, "rightLeg", "r_leg", "leg1");
            edit(right ? 15 : -32, -8, -6, right ? .25f : .39f, "leftLeg", "l_leg", "leg2");
            turn(39, 0, 0, "rightleg2", "rightfrontleg", "rleg2");
            turn(34, 0, 0, "leftleg2", "leftfrontleg", "lleg2");
        }

        void forearms(float r, float l) {
            turn(r, 0, 0, "right_arm2", "right_front_arm", "right_fore_arm", "r_arm2");
            turn(l, 0, 0, "left_arm2", "left_front_arm", "left_fore_arm", "l_arm2");
        }
    }

    /** Restore on return, before the next entity can reuse the same model instance. */
    public static void restore(Object model) {
        Rig r = RIGS.get(model);
        if (r != null) r.reset();
    }

    /** Apply a reaction to a resolved boss, leaving all other living models alone. */
    public static void apply(LivingEntity entity, Object model, PoseStack stack, float partial) {
        if (!(entity instanceof Mob mob)) return;
        var approach = PoiseClient.view(mob);
        if (BossApproach.active(approach)) {
            var rig = RIGS.computeIfAbsent(model, Rig::new);
            rig.reset();
            BossApproach.pose(mob, new Body(model, rig, 1), approach, partial);
            return;
        }
        var m = BossMotionScene.sample(mob, partial);
        if (m == null) {
            var attack = BossAttackScene.frame(mob, partial);
            if (attack == null) return;
            var rig = RIGS.computeIfAbsent(model, Rig::new);
            rig.reset();
            BossAttackScene.pose(mob, new Body(model, rig, 1), attack, stack);
            if (attack.key() >= 50
                    && attack.key() <= 58
                    && attack.key() != 52
                    && attack.key() != 55) {
                if (rig.sockets == null) rig.sockets = new DragonSockets(model);
                rig.sockets.sample(mob, attack.key(), stack);
            }
            BossAttackScene.audit(mob, model, attack, rig.undo.size());
            return;
        }
        var r = RIGS.computeIfAbsent(model, Rig::new);
        r.reset();
        // Fold the remaining wing and landing pose into the body's weight-bearing stance.
        if (m.down() && m.age() < 7 && approach != null && approach.descentSince >= 0) {
            float f = Math.min(1, m.age() / 7);
            BossApproach.plant(mob, new Body(model, r, 1 - f * f * (3 - 2 * f)), approach, partial);
        }
        var b = new Body(model, r, m.weight());
        boolean down = m.down(), late = m.deep() || down;
        float bend = down ? 1 : .64f;
        float nod = (16 + 3 * m.breath() - 13 * m.kick()) * bend;
        float sway = m.side() * 16;
        switch (m.style()) {
            case NAGA -> {
                b.face(nod, down ? 12 : -16 * m.breath(), 8);
                b.turn(24, 0, -9, "tongue");
            }
            case LICH -> {
                b.knee(false);
                b.face(nod, 14, 7);
                b.arms(18, -24, 10);
                b.turn(0, 0, 9 * m.breath() + sway, "rightarm");
                b.turn(-12, -4, 0, "cloak");
            }
            case MINOSHROOM -> {
                b.face(nod, -18, 9);
                b.arms(-31, -16, 14);
                b.turn(12, 4, 0, "cowTorso");
                b.edit(-38, 8, 4, .41f, "rightFrontLeg", "frontLeg1");
                b.edit(17, -4, 1, .31f, "leftFrontLeg", "frontLeg2");
            }
            case FOREST_HYDRA -> {
                if (down) {
                    b.turn(7, 0, 1, "body");
                    b.turn(-10, 18, 0, "tail");
                }
            }
            case PHANTOM -> {
                b.knee(false);
                b.face(nod, -9, 15);
                b.turn(nod, -9, 15, "helmet");
                b.arms(14, -42, 12);
            }
            case GHAST -> {
                for (int i = 0; i < 9; i++) {
                    b.turn(
                            -15 + 14 * (i / 3),
                            0,
                            18 * (i % 3 - 1),
                            "tentacle_" + i,
                            "tentacle" + i);
                    b.turn(-17 + 17 * (i / 3), 0, 23 * (i % 3 - 1), "tentacle_" + i + "_extension");
                }
            }
            case YETI -> {
                b.face(nod + 6, 3, 0);
                b.arms(-34 + 4 * m.breath(), -44 + 4 * m.breath(), 22);
                b.knee(true);
            }
            case SNOW_QUEEN -> {
                b.face(nod, 17, -8);
                b.arms(28, -41, 31);
                b.knee(false);
            }
            case SLIDER -> b.turn(m.slam() * 5, 0, 2 * m.breath(), "slider");
            case VALKYRIE -> {
                b.face(nod + 7, 11, 1);
                b.knee(true);
                b.arms(-31, 4, 10);
                b.turn(34, 6, -13, "swordHandle");
                b.turn(12, 0, 0, "upperBody");
                if (late) b.turn(18, -24, 23, "leftWing", "leftShoulder");
            }
            case SUN -> {
                b.face(nod, -7, 0);
                b.arms(8, 15, 21);
                b.turn(5, 7, 3, "torso");
            }
            case MONSTROSITY -> {
                b.face(nod, 6, 0);
                b.arms(-28, late ? -31 : 5, late ? 22 : 9);
                b.forearms(-15, late ? -14 : 0);
                b.turn(late ? 13 : 6, 2, 0, "upperbody");
                b.turn(17, 0, 0, "jaw");
                b.knee(true);
            }
            case GUARDIAN -> {
                b.face(nod, 12, 8);
                b.arms(-33, down ? -11 : 7, 18);
                b.forearms(-22, -9);
                b.turn(17, 13, -4, "upperbody");
                b.knee(true);
            }
            case IGNIS -> {
                boolean lost = BossAccess.bool(mob, "getIsShieldBreak");
                b.face(nod, -19, 13);
                b.knee(false);
                b.arms(late || lost ? -43 : -12, down ? -26 : -12, late ? 13 : 37);
                b.turn(late ? 41 : 17, 12, 6, "sword");
                if (!lost) b.turn(17, -24, -27, "shield_root", "shield");
                b.turn(9, -16, 4, "upperbody");
            }
            case HARBINGER -> {
                b.face(nod, 0, -5);
                b.turn(21, 14, -25, "rightHead");
                b.turn(27, -14, 28, "leftHead");
                b.turn(18, 0, -17, "jetpack");
                b.turn(32, 0, 0, "jaw");
            }
            case LEVIATHAN -> {
                b.turn(42, -12, -9, "UpperR_Tentacle");
                b.turn(29, 7, 13, "LowerR_Tentacle");
                if (late) {
                    b.face(11 - 8 * m.kick(), -12, 12);
                    b.turn(34, 0, 0, "Maw");
                    b.turn(-19, 18, -9, "Tail");
                    b.turn(25, -13, 21, "UpperL_Tentacle");
                    b.turn(26, 3, 12, "LowerL_Tentacle");
                }
            }
            case REMNANT -> {
                b.turn(11, -7, 7, "spine1");
                b.turn(late ? 17 : 6, -12, 4, "neck1");
                b.turn(8, -8, 11, "neck2");
                b.face(late ? 10 : 3, 6, 9);
                b.turn(17, 0, 0, "jaw");
                b.arms(-42, -36, 27);
                b.turn(-18, 17, -13, "right_front_leg");
            }
            case MALEDICTUS -> {
                b.knee(true);
                b.face(nod, -21, -9);
                b.arms(-30, -17, 14);
                b.turn(21, -26, -34, "rightWing");
                b.turn(-17, 59, 22, "leftWing");
                b.turn(24, -8, -19, "halberd");
            }
            case SCYLLA -> {
                b.face(nod, 9, -7);
                b.arms(-18, late ? -41 : -13, 12);
                b.knee(false);
                b.turn(18, 12, -23, "anchor");
                b.turn(27, -17, 20, "chain_main");
                b.turn(11, 6, -8, "belt_sea_snake");
            }

            case ENDER_GOLEM -> {
                b.face(nod, 12, 3);
                b.knee(true);
                b.arms(-46, down ? -42 : 6, 19);
                b.turn(12, -5, 7, "upperBody");
            }
            case REVENANT -> {
                b.face(nod, 9, 6);
                b.turn(19, -21, 18, "guardingRing");
                b.turn(23, -13, 17, "shieldJoint", "shield");
            }
            case BERSERKER -> {
                b.face(nod, -12, -4);
                b.arms(-45, -48, -16);
                b.turn(27, 15, 11, "right_f_blade");
                b.turn(25, -14, -12, "left_f_blade");
            }
            case CRAB -> {
                b.turn(24, 22, -15, "right_tong_leg");
                b.turn(27, -9, 3, "right_tong");
                b.turn(-32, -18, 23, "left_tong_leg");
                b.turn(-22, 0, 0, "upper_claw2");
                b.turn(-13, 11, -12, "stomach");
            }
            case CORAL_GOLEM -> {
                b.arms(down ? -19 : 14, down ? -24 : -9, down ? 52 : 19);
                b.face(nod, -18, 8);
                b.turn(13, -9, 4, "upperBody");
                b.knee(false);
            }
            case CORALSSUS -> {
                b.face(nod, 13, -11);
                b.arms(-34, 9, 28);
                b.forearms(-12, -28);
                b.turn(14, -17, 8, "chest");
                b.knee(true);
            }
            case PROWLER -> {
                b.turn(15, -8, -6, "upperBody");
                b.turn(19, 11, 8, "right_arm_joint");
                b.turn(21, 0, 8, "chainsaw");
                b.turn(-14, -12, 29, "rocket_luncher");
            }
            case KOBOLEDIATOR -> {
                b.face(nod, -13, 4);
                b.knee(true);
                b.arms(-34, -8, 11);
                b.turn(34, 11, 12, "golden_greatsword");
                b.turn(-9, 18, 3, "tail1");
            }
            case WADJET -> {
                b.face(nod, 17, 4);
                b.turn(15, 6, 8, "neck1");
                b.arms(-34, 12, 26);
                b.turn(35, -13, -7, "wand");
                b.turn(-10, -22, 11, "tail1");
                b.turn(18, 11, -13, "tail2");
            }
            case APTRGANGR -> {
                b.face(nod, 8, 14);
                b.knee(false);
                b.arms(-18, -41, 27);
                b.turn(23, 8, 47, "axe");
                b.turn(9, -11, 17, "chest");
            }
            case CLAWDIAN -> {
                b.face(nod, -11, 3);
                b.arms(-11, -38, 16);
                b.forearms(-37, -14);
                b.turn(29, 24, -12, "left_claw");
                b.turn(-13, -18, 14, "right_hammer");
            }
            case FIRE_DRAGON, ICE_DRAGON, LIGHTNING_DRAGON -> {
                float sign = m.style() == BossMotionStyle.FIRE_DRAGON ? -1 : 1;
                b.turn(down ? 16 : 6, sign * 9, 4, "Neck1");
                b.turn(down ? 11 : 4, sign * 11, 2, "Neck2");
                b.turn(down ? 5 : 2, sign * 12, 8, "Neck3");
                b.face(-8 - 8 * m.kick(), -sign * 6, sign * 17);
                b.turn(16, 0, 1, "Jaw");
                b.turn(17, 19, -21, "armR1");
                b.turn(late ? 17 : 4, -19, 18, "armL1");
                b.turn(-17, -24, 19, "armR2");
                b.turn(-17, 22, -18, "armL2");
                b.turn(-12, sign * 21, -6, "Tail1");
            }
            case CYCLOPS -> {
                b.knee(true);
                b.face(nod, -9, 12);
                b.arms(-41, down ? -108 : -18, 17);
                b.forearms(-7, down ? -61 : -18);
                b.turn(13, -11, 5, "UpperBody");
            }
            case GORGON -> {
                b.face(nod + 19, -13, 3);
                b.arms(-33, -24, 27);
                for (int j = 1; j <= 7; j++) {
                    b.turn(31, 12, 13, "SnakeBaseR" + j);
                    b.turn(28, -12, -16, "SnakeBaseL" + j);
                }
                b.turn(12, -21, -6, "Tail_2");
            }
            case SERPENT -> {
                b.turn(-7, 19 + 9 * m.breath(), 8, "Tail1");
                b.turn(18, 9, -14, "Tail2");
                if (down) {
                    b.face(9, 14, -19);
                    b.turn(19, 0, 0, "Jaw");
                }
            }
            case HYDRA -> {
                if (down) {
                    b.turn(14, -7, -2, "BodyUpper");
                    b.turn(-8, 12, 0, "Tail1");
                }
            }
            case QUEEN -> {
                b.turn(19, -15, 12, "Body1");
                b.turn(23, 11, -13, "Body3");
                b.turn(19, -13, -8, "Neck1");
                b.turn(-18, 17, 7, "Tail1");
                b.turn(-21, 9, -7, "legTopR3");
                b.turn(23, -11, 11, "legTopR3_1");
            }
        }
    }

    /** The Ice and Fire renderer sets up each living head independently in its render layer. */
    public static void head(Entity entity, Object model, float partial) {
        var parent = entity instanceof Mob mob ? mob : BossAccess.get(entity, "getParent");
        if (!(parent instanceof Mob boss)) return;
        var m = BossMotionScene.sample(boss, partial);
        if (m == null) {
            var action = BossAttackScene.frame(boss, partial);
            if (action != null && action.key() == com.advera.aif.HuntMoves.HYDRA) {
                var rig = RIGS.computeIfAbsent(model, Rig::new);
                rig.reset();
                HuntAttacks.head(model, new Body(model, rig, 1), action);
            }
            return;
        }
        var point = m.state().point();
        int part = m.state().part();
        boolean forest = m.style() == BossMotionStyle.FOREST_HYDRA;
        if (forest) {
            if (part >= 0
                    ? entity.getId() != part
                    : point == null || entity.distanceToSqr(point) > 7) {
                if (!m.down() || !entity.isAlive()) return;
                // Native head tasks stay paused. Stagger the secondary heads' recoil and
                // breathing without moving their hit boxes or the chosen execution anchor.
                var rig = RIGS.computeIfAbsent(model, Rig::new);
                var other = new Body(model, rig, m.weight());
                float beat = m.age() * .26f + (entity.getId() % 7) * 2.4f;
                float wave = (float) Math.sin(beat);
                float shock = (float) Math.sin(beat * .5f) * m.kick();
                other.turn(
                        7 + 4 * wave - 8 * shock + 4 * m.slam(),
                        6 * (float) Math.cos(beat),
                        4 * wave,
                        "head");
                other.turn(4 + 3 * wave, 0, 0, "jaw");
                return;
            }
        } else if (m.style() == BossMotionStyle.HYDRA) {
            int head = BossAccess.num(model, "headIndex", -1);
            if (head < 0 || head == BossAccess.num(boss, "getSeveredHead", -1)) return;
            int selected =
                    part < 0 ? -1 : BossAccess.num(boss.level().getEntity(part), "headIndex", -1);
            if (!m.down() && head != selected) return;
        } else return;
        var r = RIGS.computeIfAbsent(model, Rig::new);
        var b = new Body(model, r, m.weight());
        if (!forest) {
            b.turn(m.down() ? 32 : -24, 7, 8, "Neck1");
            b.turn(m.down() ? 18 : -15, 9, -3, "Neck2");
            b.turn(m.down() ? -18 : 26, 11, 0, "Neck3");
        }
        b.turn(m.down() ? 29 : 8, 0, 0, "jaw", "mouth", "LowerJaw1");
        b.turn(m.down() ? -17 : 7, 0, 4, "Head1", "head");
    }
}
