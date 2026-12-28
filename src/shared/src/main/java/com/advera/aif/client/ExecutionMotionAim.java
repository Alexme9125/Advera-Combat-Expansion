package com.advera.aif.client;

import com.advera.aif.ExecutionEffects;
import com.advera.aif.ExecutionReach;
import com.advera.aif.ExecutionRig;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Fit the visual strike to the target confirmed by the server, without moving either entity. */
public final class ExecutionMotionAim {
    private record Aim(float facing, float height, float step, float gap, boolean swimming) {}

    // Preserve the strike direction during recovery even if the victim dies on contact.
    private static final Map<Player, Aim> MARKS = new WeakHashMap<>();
    private static final Map<Player, ExecutionEffects.Contact> FINISHED = new WeakHashMap<>();

    private ExecutionMotionAim() {}

    /** Drop any mark from the preceding move. The matching combat snapshot can arrive later. */
    public static void begin(LivingEntityPatch<?> actor) {
        if (actor.getOriginal() instanceof Player p) {
            MARKS.remove(p);
            FINISHED.remove(p);
        }
    }

    static void contact(Player player, ExecutionEffects.Contact cue) {
        if (cue.earlyKillTick() >= 0) FINISHED.put(player, cue);
    }

    /** The last actual strike may have killed before the intended finishing blow. */
    public static int earlyKill(LivingEntityPatch<?> actor, String kind) {
        if (!(actor.getOriginal() instanceof Player player)) return -1;
        var cue = FINISHED.get(player);
        return cue != null && cue.weapon().name().equalsIgnoreCase(kind) ? cue.earlyKillTick() : -1;
    }

    private static Aim measure(Player player, String kind) {
        if (!(PoiseClient.executionTarget(player) instanceof Mob target)) return null;
        double x = target.getX() - player.getX(), z = target.getZ() - player.getZ();
        double distance = Math.hypot(x, z);
        if (distance < .1) return null;
        var point = ExecutionReach.point(player, target);
        boolean wet = player.isInWater() && target.isInWater();
        float step = ExecutionReach.step(player, kind, point, wet);
        double height = point.y - player.getY();
        double gap = point.subtract(player.position()).horizontalDistance();
        return new Aim(
                (float) Math.toDegrees(Math.atan2(-x, z)), (float) height, step, (float) gap, wet);
    }

    /** Rotate only the sampled pose. Keep player facing, camera and attack collision unchanged. */
    public static void apply(
            LivingEntityPatch<?> actor,
            Pose pose,
            String kind,
            float tick,
            int contact,
            int end,
            float partial,
            boolean variant,
            boolean leftLead) {
        if (!(actor.getOriginal() instanceof Player p)) return;
        Aim mark = MARKS.computeIfAbsent(p, player -> measure(player, kind));
        if (mark == null) return;
        float release = smooth((end - tick) / (end - contact - 2));
        float align = smooth(tick / Math.min(6, ExecutionRig.firstContact(kind))) * release;
        float lunge = ExecutionRig.approach(kind, tick, contact, end);
        float bearing =
                Mth.wrapDegrees(
                        Mth.rotLerp(partial, actor.getYRotO(), actor.getYRot()) - mark.facing());
        float yaw = (float) Math.toRadians(bearing * align) * (actor.isMirrorMode() ? -1 : 1);
        var root = pose.get("Root");
        var pos = root.translation();
        pos.z -= mark.step() * lunge;
        if (mark.swimming()) {
            ExecutionRig.swim(
                    pose,
                    tick,
                    align,
                    smooth(1 - Math.abs(tick - contact) / 2.4f),
                    smooth(1 - Math.abs(tick - contact + 4) / 4));
        }
        float pitch =
                (float) Math.atan2(mark.height() - 1, Math.max(1, mark.gap() - mark.step()))
                        * lunge;
        ExecutionRig.aim(
                actor, pose, kind, tick, mark.height(), mark.gap(), pitch, variant, leftLead);
        if (!mark.swimming()) ExecutionRig.plant(pose, kind, tick, mark.step(), lunge);
        float x = pos.x, z = pos.z;
        pos.x = Mth.cos(yaw) * x + Mth.sin(yaw) * z;
        pos.z = Mth.cos(yaw) * z - Mth.sin(yaw) * x;
        root.rotation().rotateY(-yaw);
    }

    private static float smooth(float t) {
        float f = Mth.clamp(t, 0, 1);
        return f * f * (3 - 2 * f);
    }
}
