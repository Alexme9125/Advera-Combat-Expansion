package com.advera.aif.client;

import com.advera.aif.BossAccess;
import com.advera.aif.BossMotionStyle;
import com.advera.aif.PoiseSnapshot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayDeque;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Body-space collapse and recoil, including bosses with custom renderers and detached parts. */
public final class BossMotionScene {
    private BossMotionScene() {}

    record Motion(
            BossMotionStyle style,
            PoiseSnapshot state,
            float age,
            float weight,
            boolean down,
            boolean deep,
            boolean swimming,
            float breath,
            float slam,
            float kick,
            float side) {}

    private record Frame(Entity owner, PoseStack stack, Motion motion) {}

    private static final ArrayDeque<Frame> ACTIVE = new ArrayDeque<>();

    static Motion sample(Mob mob, float partial) {
        if (!ACTIVE.isEmpty() && ACTIVE.peek().owner == mob) return ACTIVE.peek().motion;
        var view = PoiseClient.view(mob);
        if (view != null && view.state.boss() == 0) return null;
        var release = ExecutionRecovery.sample(mob, view, partial, 8);
        if (release == null || release.state().boss() == 0) return null;
        if (release.releasing() && BossAttackScene.frame(mob, partial) != null) {
            ExecutionRecovery.clear(mob);
            return null;
        }
        var state = release.state();
        boolean down = state.phase() == PoiseSnapshot.BROKEN;
        if (!down && state.phase() != PoiseSnapshot.STAGGER) return null;
        var style = BossMotionStyle.of(state.boss());
        if (style == null || (!down && style == BossMotionStyle.SUN)) return null;
        long now = mob.level().getGameTime();
        float age = release.age();
        float load = down ? (style.roll != 0 && mob.isInWater() ? 12 : 7) : 2.4f;
        float weight = release.weight();
        boolean deep = state.current() <= state.maximum() * .345f;
        var pulse = BossImpact.pulse(mob);
        float impact = pulse == null ? 0 : weight * pulse.amplitude(now, partial);
        float crush = pulse == null ? 0 : impact * pulse.down();
        float kick = impact - 1.32f * crush;
        float side = pulse == null ? 0 : impact * pulse.side();
        float settle =
                age < load
                        ? 0
                        : Mth.sin((age - load) * 1.15f) * (float) Math.exp(-.53f * (age - load));
        return new Motion(
                style,
                state,
                age,
                weight,
                down,
                deep,
                mob.isInWater() && style.roll != 0,
                Mth.sin(age * (down ? .28f : .93f)) * weight,
                settle * weight + crush,
                kick,
                side);
    }

    private static void push(Entity owner, PoseStack stack, Motion motion) {
        stack.pushPose();
        ACTIVE.push(new Frame(owner, stack, motion));
    }

    /**
     * Enter before the dispatcher translates to entity space. Pivot around the boss, not camera.
     */
    public static void begin(
            Mob mob, PoseStack stack, double x, double y, double z, float partial) {
        var m = sample(mob, partial);
        if (m == null) return;
        var view = PoiseClient.view(mob);
        if (view != null && view.controlled(mob.level().getGameTime()))
            BossImpact.transition(mob, m);
        if (!m.down
                && (m.style == BossMotionStyle.FOREST_HYDRA || m.style == BossMotionStyle.HYDRA))
            return;
        push(mob, stack, m);
        var s = m.style;
        float w = m.weight;
        float h = mob.getBbHeight();
        float bank = m.swimming ? s.roll : s.bank;
        float damping = (float) (1 / Math.sqrt(Math.max(1, h * .45f)));
        float pitch = s.pitch * w + 5.5f * m.slam * damping + 1.9f * m.breath;
        float turn = s.turn * w;
        float roll = bank * w;
        float pivot = m.swimming ? .5f * h : .36f * h;
        float drop =
                m.swimming
                        ? .034f * Mth.sin(.32f * m.age) * w + .06f * m.slam
                        : h * s.sink * .01f * w + Math.min(.15f, h * .048f) * m.slam;
        float slide = 0, drag = 0;
        switch (s) {
            case NAGA -> {
                turn *= m.down ? 1.0f : 1.32f * Mth.cos(m.age * .72f);
                slide = .34f * Mth.sin(.42f * Math.min(8, m.age)) * w;
                drag = .25f * w;
            }
            case SLIDER -> {
                float jam = Mth.sin(m.age * 2.24f) * w;
                roll += jam * 1.8f;
                slide = .035f * jam;
            }
            case SUN -> {
                roll *= .35f;
                pitch *= .46f;
            }
            case GHAST -> drop += h * .012f * m.breath;
            case REVENANT, MALEDICTUS -> slide = .13f * w;
            case LEVIATHAN -> {
                if (!m.down && !m.deep) {
                    roll *= .12f;
                    pitch *= .1f;
                    turn = 0;
                }
            }
            case CYCLOPS, MINOSHROOM, QUEEN, ICE_DRAGON -> slide = .14f * w;
            case FIRE_DRAGON, LIGHTNING_DRAGON -> {
                if (!m.down && !mob.onGround()) drop = 0;
            }
            case SERPENT -> {
                if (!m.down) {
                    roll *= .32f;
                    turn += 13 * m.breath;
                }
            }
            default -> {}
        }
        // Keep the shell, the model layers and equipped items in one rigid frame. Larger
        // bodies have less travel for the same weapon impulse. No entity or camera is moved.
        pitch -= 7.5f * m.kick * damping;
        roll += 9 * m.side * damping;
        turn += 8 * m.side * damping;
        drag -= .14f * m.kick;
        float facing = Mth.rotLerp(partial, mob.yBodyRotO, mob.yBodyRot);
        stack.translate(x, y + pivot - drop, z);
        stack.mulPose(Axis.YP.rotationDegrees(-facing));
        stack.translate(slide, 0, drag);
        stack.mulPose(Axis.YP.rotationDegrees(turn));
        stack.mulPose(Axis.ZP.rotationDegrees(roll));
        stack.mulPose(Axis.XP.rotationDegrees(pitch));
        stack.mulPose(Axis.YP.rotationDegrees(facing));
        stack.translate(-x, -y - pivot, -z);
    }

    /** A retracted Hydra neck follows the chosen head with progressively less displacement. */
    public static void part(Entity part, PoseStack stack, float partial) {
        if (!(BossAccess.get(part, "getParent") instanceof Mob owner)) return;
        var m = sample(owner, partial);
        if (m == null) return;
        if (m.style == BossMotionStyle.NAGA) {
            double d = part.distanceTo(owner);
            if (d > 5.75) return;
            push(part, stack, m);
            float bend = (float) (1 - d / 6) * m.weight;
            stack.mulPose(Axis.YP.rotationDegrees(-part.getYRot()));
            stack.translate(.41f * bend, -.19f * bend, .05f * bend);
            stack.mulPose(Axis.YP.rotationDegrees(38 * bend));
            stack.mulPose(Axis.ZP.rotationDegrees(21 * bend));
            stack.mulPose(Axis.YP.rotationDegrees(part.getYRot()));
        } else if (m.style == BossMotionStyle.FOREST_HYDRA) {
            var head = BossAccess.get(part, "head") instanceof Entity e ? e : part;
            if (m.state.part() >= 0
                    && head.getId() != m.state.part()
                    && part.getId() != m.state.part()) return;
            Vec3 point = m.state.point();
            if (point == null || point.distanceToSqr(head.position()) > 100) return;
            if (m.state.part() < 0 && point.distanceToSqr(head.position()) > 7) return;
            push(part, stack, m);
            float f = m.weight * Mth.clamp(1 - head.distanceTo(part) / 7.5f, 0, 1);
            double drop =
                    m.down
                            ? Mth.clamp(head.getY() + head.getBbHeight() * .38 - point.y, 0, 3.4)
                            : .2;
            float yaw = -head.getYRot();
            stack.translate(0, -drop * f, 0);
            stack.mulPose(Axis.YP.rotationDegrees(yaw));
            stack.translate(.17 * f, 0, m.down ? .23 * f : -.86 * f);
            stack.mulPose(Axis.XP.rotationDegrees((m.down ? 19 : -23) * f - 9 * m.kick));
            stack.mulPose(Axis.ZP.rotationDegrees(18 * f + 8 * m.side));
            stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        }
    }

    /** Match only the pass that actually opened a transform, including nested part renderers. */
    public static void end(Entity owner, PoseStack stack) {
        var current = ACTIVE.peek();
        if (current != null && current.owner == owner && current.stack == stack) {
            ACTIVE.pop();
            stack.popPose();
        }
    }
}
