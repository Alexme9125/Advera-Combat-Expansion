package com.advera.aif;

import com.advera.aif.client.BossClient;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.AnimationClip;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Client sampling of a committed part strike. No movement packets, targeting or gameplay changes.
 */
final class BossMotion {
    private static final Map<Player, Mark> LOCKS = new WeakHashMap<>();
    private static final float RAD = (float) Math.PI / 180;

    private record Mark(
            AnimationClip clip,
            Vec3 point,
            float heading,
            float step,
            float flank,
            float height,
            boolean swimming,
            boolean giant,
            int first) {}

    private BossMotion() {}

    static void begin(LivingEntityPatch<?> patch) {
        if (patch.getOriginal() instanceof Player player) LOCKS.remove(player);
    }

    private static Mark lock(Player player, ExecutionChoreography.Move move, boolean variant) {
        String kind = move.name();
        var mob = BossClient.target(player);
        if (mob == null) return null;
        var state = BossClient.view(mob);
        if (state == null) return null;
        var style = BossMotionStyle.of(state.boss());
        if (style == null) return null;
        var point = state.point();
        if (point == null || point.distanceToSqr(player.position()) > 64) return null;
        double x = point.x - player.getX(), z = point.z - player.getZ();
        double distance = Math.hypot(x, z);
        float facing =
                distance > .02 ? (float) Math.toDegrees(Math.atan2(-x, z)) : player.getYRot();
        boolean wet = player.isInWater();
        boolean giant = mob.getBbHeight() >= 3 || mob.getBbWidth() >= 3;
        float step = ExecutionReach.step(player, kind, point, wet);
        float flank =
                switch (style.stroke) {
                    case BIND, HOOK, REVERSE -> .25f;
                    case LIFT, JAW, SLICE -> -.19f;
                    default -> .07f;
                };
        if (style.bank < 0) flank = -flank;
        // Give up only the lateral flourish in narrow spaces. Never shorten the admitted step.
        double scale = 1 / Math.max(.01, distance);
        for (int trial = 0; trial < 4; trial++) {
            var delta = new Vec3((x * step + z * flank) * scale, 0, (z * step - x * flank) * scale);
            if (ExecutionReach.clear(player, delta, wet)) break;
            flank = trial == 3 ? 0 : flank * .5f;
        }
        int first = ExecutionFootwork.first(kind);
        var stroke = style.stroke;
        if (style == BossMotionStyle.CYCLOPS && BossAccess.bool(mob, "isBlinded"))
            stroke = BossMotionStyle.Stroke.JAW;
        if (style == BossMotionStyle.IGNIS && !BossAccess.bool(mob, "getIsShieldBreak"))
            stroke = BossMotionStyle.Stroke.BIND;
        if (style == BossMotionStyle.GUARDIAN && BossAccess.bool(mob, "getIsHelmetless"))
            stroke = BossMotionStyle.Stroke.SLICE;
        var clip = BossMotionClips.clip(move, variant, stroke, wet);
        float height = (float) (point.y - player.getY());
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_BOSS_MOTION] actor={} boss={} part={} kind={} line={} water={} target={} approach={}",
                    player.getId(),
                    state.boss(),
                    state.part(),
                    kind,
                    stroke,
                    wet,
                    point,
                    step);
        return new Mark(clip, point, facing, step, flank, height, wet, giant, first);
    }

    static Pose sample(
            LivingEntityPatch<?> patch,
            ExecutionChoreography.Move move,
            boolean variant,
            float time,
            float partial) {
        if (!(patch.getOriginal() instanceof Player player)) return null;
        var mark = LOCKS.computeIfAbsent(player, p -> lock(p, move, variant));
        if (mark == null) return null;
        Pose pose = mark.clip.getPoseInTime(time);
        float t = time * 20, hit = move.hitTick();
        float fade = smooth((move.duration() - t) / (move.duration() - hit - 1.5f));
        float weight = smooth(t / Math.min(6, mark.first)) * fade;
        float approach = ExecutionFootwork.approach(t, mark.first, hit, move.duration());
        float burst = pulse(t - hit, 2.4f);
        float preload = pulse(t - hit + 4, move.name().equals("glass") ? 2.5f : 4);
        float side = mark.flank * (1 - approach) * smooth(t / 3) * fade;
        float mirror = patch.isMirrorMode() ? -1 : 1;
        float bearing =
                Mth.wrapDegrees(
                        Mth.rotLerp(partial, patch.getYRotO(), patch.getYRot()) - mark.heading);
        float yaw = bearing * RAD * weight * mirror;
        var root = pose.get("Root");
        var pos = root.translation();
        pos.z -= mark.step * approach + .085f * burst - .093f * preload;
        pos.x += side * mirror;
        if (mark.swimming) {
            ExecutionRig.swim(pose, t, weight, burst, preload);
        } else if (mark.giant) {
            // One knee comes up on the armour step, then the back foot takes the rebound.
            float climb = Mth.clamp((mark.height - 1.24f) * .46f, 0, .39f) * approach;
            pos.y += climb;
        }
        float distance =
                (float)
                        Math.max(
                                .25,
                                Math.hypot(
                                        mark.point.x - player.getX(),
                                        mark.point.z - player.getZ()));
        float pitch =
                (float)
                                Math.atan2(
                                        mark.height - 1.05f - Math.max(0, pos.y),
                                        Math.max(1, distance - mark.step))
                        * weight;
        ExecutionRig.aim(
                patch,
                pose,
                move.name(),
                t,
                mark.height,
                distance,
                pitch,
                variant,
                move.leftLead());
        if (!mark.swimming) ExecutionRig.plant(pose, move.name(), t, mark.step, approach);
        float x = pos.x, z = pos.z;
        pos.x = Mth.cos(yaw) * x + Mth.sin(yaw) * z;
        pos.z = Mth.cos(yaw) * z - Mth.sin(yaw) * x;
        root.rotation().rotateY(-yaw);
        return pose;
    }

    private static float pulse(float d, float span) {
        return smooth(1 - Math.abs(d) / span);
    }

    private static float smooth(float v) {
        v = Mth.clamp(v, 0, 1);
        return v * v * (3 - 2 * v);
    }
}
