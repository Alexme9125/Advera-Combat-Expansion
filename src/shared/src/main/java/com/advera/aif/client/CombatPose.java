package com.advera.aif.client;

import com.advera.aif.BattleClips;
import com.advera.aif.FightMob;
import com.advera.aif.Fighters;
import com.advera.aif.Fighters.Move;
import com.advera.aif.MobMotion;
import com.advera.aif.MobMotion.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/**
 * Apply the EF timeline to the actual renderer's parts. Restore every touched joint before another
 * entity can reuse the model. All access is on the render thread.
 */
public final class CombatPose {
    private static final Map<Object, Rig> RIGS = new WeakHashMap<>();
    private static final Map<LivingEntity, Flinch> FLINCHES = new WeakHashMap<>();
    private static final Map<Object, ArrayDeque<List<Runnable>>> SAVED = new IdentityHashMap<>();
    private static final float RAD = (float) Math.PI / 180;
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");

    private interface Bone {
        Runnable add(float x, float y, float z) throws IllegalAccessException;
    }

    private static Bone vanilla(ModelPart part) {
        return (x, y, z) -> {
            float oldX = part.xRot, oldY = part.yRot, oldZ = part.zRot, oldScale = part.yScale;
            part.xRot += x;
            part.yRot += y;
            part.zRot += z;
            return () -> {
                part.xRot = oldX;
                part.yRot = oldY;
                part.zRot = oldZ;
                part.yScale = oldScale;
            };
        };
    }

    private static Bone external(Object object) {
        // Lionfish, Citadel and Uranus boxes keep Euler angles in their base class.
        try {
            Class<?> type = object.getClass();
            Field rx = type.getField("rotateAngleX"),
                    ry = type.getField("rotateAngleY"),
                    rz = type.getField("rotateAngleZ");
            if (rx.getType() != float.class
                    || ry.getType() != float.class
                    || rz.getType() != float.class) return null;
            return (x, y, z) -> {
                float a = rx.getFloat(object), b = ry.getFloat(object), c = rz.getFloat(object);
                rx.setFloat(object, a + x);
                ry.setFloat(object, b + y);
                rz.setFloat(object, c + z);
                return () -> {
                    try {
                        rx.setFloat(object, a);
                        ry.setFloat(object, b);
                        rz.setFloat(object, c);
                    } catch (IllegalAccessException e) {
                        LogUtils.getLogger().warn("[aif] Could not restore model part", e);
                    }
                };
            };
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static String normalized(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private record Binding(Bone bone, float[] angles, Part part) {}

    private static Part group(Move move, String bone) {
        String name = normalized(bone);
        if (name.startsWith("tail")
                && (move.name.equals("clubbed_tail")
                        || move.name.equals("sling_tail")
                        || move.name.equals("twin_venom"))) return Part.EDGE;
        if (name.contains("leg") || name.contains("thigh"))
            return move.name.equals("sickle_flurry")
                            || move.name.equals("talon_lift")
                            || move.name.equals("royal_rake")
                    ? Part.EDGE
                    : Part.FOOT;
        if (name.startsWith("tail")
                || name.contains("cloak")
                || name.contains("antenna")
                || name.equals("skirt")
                || name.equals("dress")
                || name.contains("feather")
                || name.startsWith("tentacle")
                || name.startsWith("segment") && name.compareTo("segment3") >= 0) return Part.TRAIL;
        if (name.contains("body")
                || name.equals("chest")
                || name.equals("pelvis")
                || name.equals("waist")
                || name.equals("core")
                || name.contains("neck")) return Part.CORE;
        return Part.EDGE;
    }

    private static final class Rig {
        final Map<String, Bone> fields = new HashMap<>();
        final Map<ModelPart, Bone> parts = new IdentityHashMap<>();
        final Map<Move, List<Binding>> bindings = new IdentityHashMap<>();

        private void part(String name, ModelPart p) {
            fields.putIfAbsent(normalized(name), parts.computeIfAbsent(p, CombatPose::vanilla));
        }

        Rig(Object model) {
            if (model instanceof HumanoidModel<?> h) {
                part("head", h.head);
                part("hat", h.hat);
                part("body", h.body);
                part("left_arm", h.leftArm);
                part("right_arm", h.rightArm);
                part("left_leg", h.leftLeg);
                part("right_leg", h.rightLeg);
            }
            if (model instanceof PlayerModel<?> p) {
                part("left_pants", p.leftPants);
                part("right_pants", p.rightPants);
                part("left_sleeve", p.leftSleeve);
                part("right_sleeve", p.rightSleeve);
                part("jacket", p.jacket);
            }
            if (model instanceof HierarchicalModel<?> hierarchy) part("root", hierarchy.root());
            for (Class<?> c = model.getClass();
                    c != null && c != Object.class;
                    c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    try {
                        if (!f.trySetAccessible()) continue;
                        Object o = f.get(model);
                        if (o instanceof ModelPart p) part(f.getName(), p);
                        else if (o instanceof ModelPart[] group) {
                            for (int n = 0; n < group.length; n++)
                                if (group[n] != null) {
                                    String name = f.getName().replaceFirst("s$", "");
                                    part(name + n, group[n]);
                                }
                        } else if (o != null) {
                            Bone b = external(o);
                            if (b != null) fields.putIfAbsent(normalized(f.getName()), b);
                        }
                    } catch (IllegalAccessException ignored) {
                    }
                }
            }
            for (ModelPart p : List.copyOf(parts.keySet()))
                p.getAllParts().forEach(child -> parts.computeIfAbsent(child, CombatPose::vanilla));
        }

        private Bone byName(String name) {
            Bone direct = fields.get(normalized(name));
            if (direct != null) return direct;
            for (ModelPart part : parts.keySet())
                if (part.hasChild(name)) return parts.get(part.getChild(name));
            return null;
        }

        // Older Twilight Forest builds offer a second built-in model set.
        private static String alternative(String move, String name) {
            move =
                    switch (move) {
                        case "cinder_rake" -> "cinder_jaw";
                        case "visor_jab" -> "visor_clamp";
                        case "mandible_scoop" -> "mandible_lock";
                        default -> move;
                    };
            return switch (move + "/" + name) {
                case "burrow_hook/jaw" -> "mouth";
                case "cinder_jaw/jaw_1a" -> "jaws";
                case "cinder_jaw/leg_5", "mandible_lock/leg_1" -> "right_leg_1";
                case "cinder_jaw/leg_6", "mandible_lock/leg_2" -> "left_leg_1";
                case "visor_clamp/right_arm" -> "right_claw";
                case "mandible_lock/right_jaw_bottom" -> "right_pincher";
                case "mandible_lock/left_jaw_bottom" -> "left_pincher";
                case "sling_tail/tail1" -> "tail_bottom";
                case "sling_tail/tail2" -> "tail_top";
                default -> null;
            };
        }

        List<Binding> resolve(Move move) {
            List<Binding> found = new ArrayList<>();
            Map<Bone, Boolean> seen = new IdentityHashMap<>();
            List<String> misses = new ArrayList<>();
            move.bones.forEach(
                    (name, angles) -> {
                        Bone b = byName(name);
                        if (b == null) {
                            String fallback = alternative(move.name, name);
                            if (fallback != null) b = byName(fallback);
                        }
                        if (b == null) misses.add(name);
                        else if (seen.put(b, true) == null)
                            found.add(new Binding(b, angles, group(move, name)));
                    });
            if (AUDIT)
                LogUtils.getLogger()
                        .info("[aif] pose {} bones={} unbound={}", move.name, found.size(), misses);
            return found;
        }
    }

    private static final class Flinch {
        int start, last, damage;
        float side;

        void begin(LivingEntity entity) {
            start = entity.tickCount;
            var source = entity.getLastDamageSource();
            var position = source == null ? null : source.getSourcePosition();
            var away =
                    position == null
                            ? entity.getDeltaMovement()
                            : entity.position().subtract(position);
            double yaw = Math.toRadians(entity.yBodyRot);
            side =
                    Mth.clamp(
                            (float)
                                    ((away.x * Math.cos(yaw) + away.z * Math.sin(yaw))
                                            / Math.max(.04, away.horizontalDistance())),
                            -1,
                            1);
        }
    }

    private static void flinch(LivingEntity entity, FightMob patch, PoseStack pose, float partial) {
        var recoil = FLINCHES.get(entity);
        if (patch.isStunned()) {
            if (recoil == null) {
                recoil = new Flinch();
                FLINCHES.put(entity, recoil);
                recoil.begin(entity);
            } else if (entity.hurtTime > recoil.damage || entity.tickCount - recoil.last > 3)
                recoil.begin(entity);
            recoil.last = entity.tickCount;
            recoil.damage = entity.hurtTime;
        }
        if (recoil == null) return;
        int age = entity.tickCount - recoil.start;
        int after = entity.tickCount - recoil.last;
        if (after > 3) {
            FLINCHES.remove(entity);
            return;
        }
        float force = MobMotion.recoil(age + partial, after == 0 ? 0 : after - 1 + partial);
        float lean =
                switch (patch.rigName()) {
                    case "golem", "ravager" -> 7;
                    case "vex" -> 16;
                    case "spider", "hoglin" -> 10;
                    default -> 13;
                };
        pose.translate(-.053f * force * recoil.side, 1.5 + .032f * force, .075f * force);
        pose.mulPose(Axis.XP.rotationDegrees(-lean * force));
        pose.mulPose(Axis.ZP.rotationDegrees(9 * force * recoil.side));
        pose.mulPose(Axis.YP.rotationDegrees(-7 * force * recoil.side));
        pose.translate(0, -1.5, 0);
    }

    public static void apply(LivingEntity entity, Object model, PoseStack pose, float partial) {
        FightMob patch =
                entity.isAlive() && Fighters.managed(entity.getType())
                        ? EpicFightCapabilities.getEntityPatch(entity, FightMob.class)
                        : null;
        var player =
                patch != null && patch.getAnimator() != null
                        ? patch.getAnimator().getPlayerFor(null)
                        : null;
        var action =
                player != null
                                && !player.isEmpty()
                                && player.getRealAnimation() != null
                                && player.getRealAnimation().get()
                                        instanceof BattleClips.Choreography clip
                        ? clip
                        : null;
        if (entity instanceof Mob mob) {
            var reaction = PoiseReaction.sample(mob, partial);
            var view = reaction != null ? PoiseClient.view(mob) : null;
            if (reaction != null
                    && (action == null
                            || view != null && view.controlled(mob.level().getGameTime()))) {
                FLINCHES.remove(entity);
                Rig rig = RIGS.computeIfAbsent(model, Rig::new);
                List<Runnable> previous = new ArrayList<>();
                SAVED.computeIfAbsent(model, k -> new ArrayDeque<>()).push(previous);
                Map<Bone, Boolean> seen = new IdentityHashMap<>();
                PoiseReaction.nativeModel(
                        mob,
                        model,
                        pose,
                        reaction,
                        (x, y, z, names) -> {
                            for (String name : names) {
                                Bone bone = rig.byName(name);
                                if (bone == null) continue;
                                if (seen.put(bone, true) == null) {
                                    try {
                                        previous.add(bone.add(x * RAD, y * RAD, z * RAD));
                                    } catch (IllegalAccessException ignored) {
                                    }
                                }
                                break;
                            }
                        });
                return;
            }
        }
        if (patch == null) return;
        if (patch.isStunned() || action == null) {
            flinch(entity, patch, pose, partial);
            return;
        }
        FLINCHES.remove(entity);
        Move m = action.move();
        float t = Mth.lerp(partial, player.getPrevElapsedTime(), player.getElapsedTime()) * 20;
        if (player.getAnimation().get().isLinkAnimation())
            t = !action.warning() && m.warning ? m.windup * (.45f + .55f * partial) : 0;
        var sample =
                action.warning()
                        ? MobMotion.warning(m.style, t)
                        : MobMotion.sample(m.style, m.windup, m.duration(), m.repeats, t);
        float body = sample.core().turn();
        // Grounded strikes step on the server. Keep only the torso's share of the reach here,
        // and never shove a rider's boots through its mount.
        boolean grounded = patch.mode().equals("melee") && entity.onGround();
        float lean = entity.isPassenger() || entity.isVehicle() ? .1f : grounded ? .23f : .8f;
        float dip = entity.isPassenger() ? 0 : sample.dip();
        // LivingEntityRenderer has already flipped the Y and X axes and moved the origin to the
        // feet.
        pose.translate(0, 1.5 + dip, -m.lunge * lean * sample.drive());
        pose.mulPose(Axis.YP.rotationDegrees(m.yaw * body));
        pose.mulPose(Axis.XP.rotationDegrees(m.pitch * body));
        pose.mulPose(Axis.ZP.rotationDegrees(m.roll * body));
        pose.translate(0, -1.5, 0);
        Rig rig = RIGS.computeIfAbsent(model, Rig::new);
        List<Runnable> previous = new ArrayList<>();
        SAVED.computeIfAbsent(model, k -> new ArrayDeque<>()).push(previous);
        for (Binding binding : rig.bindings.computeIfAbsent(m, rig::resolve)) {
            if (binding.part == Part.FOOT && entity.isPassenger()) continue;
            float[] a = binding.angles;
            var weights = sample.at(binding.part);
            float draw = weights.draw(), swing = weights.hit();
            try {
                previous.add(
                        binding.bone.add(
                                (a[0] * draw + a[3] * swing) * RAD,
                                (a[1] * draw + a[4] * swing) * RAD,
                                (a[2] * draw + a[5] * swing) * RAD));
            } catch (IllegalAccessException ignored) {
            }
        }
    }

    public static void restore(Object model) {
        var stack = SAVED.get(model);
        if (stack == null) return;
        var previous = stack.pop();
        for (int i = previous.size() - 1; i >= 0; i--) previous.get(i).run();
        if (stack.isEmpty()) SAVED.remove(model);
    }
}
