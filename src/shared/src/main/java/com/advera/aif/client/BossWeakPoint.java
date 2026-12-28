package com.advera.aif.client;

import com.advera.aif.ExecutionReach;
import com.advera.aif.PoiseSnapshot;
import com.advera.aif.PoiseSync;
import com.advera.aif.PoiseTargets;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/**
 * A depth-tested marker for the unspent reservation, independent of decorative particle budgets.
 */
final class BossWeakPoint {
    private BossWeakPoint() {}

    private static final Vec3 UP = new Vec3(0, 1, 0);

    static String instruction(Mob mob, Player actor, PoiseSnapshot s) {
        Vec3 point = s.point();
        Vec3 delta = point.subtract(actor.getEyePosition());
        if (!PoiseTargets.eligible(mob, actor) || !PoiseTargets.safe(mob)) return "locked";
        if (!actor.onGround() && !(actor.isInWater() && PoiseTargets.aquatic(mob, s.boss())))
            return "land";
        if (delta.lengthSqr() > 2.85 * 2.85) return "closer";
        if (actor.level()
                        .clip(
                                new ClipContext(
                                        actor.getEyePosition(),
                                        point,
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        actor))
                        .getType()
                != HitResult.Type.MISS) return "closer";
        var patch = EpicFightCapabilities.getEntityPatch(actor, LocalPlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode()) return "battle";
        if (actor.isUsingItem() || actor.isSprinting() || actor.isPassenger()) return "steady";
        if (!ExecutionReach.boss(actor, point, null)) return "reach";
        if (delta.lengthSqr() > .25 && actor.getLookAngle().dot(delta.normalize()) < .62)
            return "aim";
        return "execute";
    }

    static void draw(
            Mob mob,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            double x,
            double y,
            double z) {
        var view = PoiseClient.view(mob);
        if (view == null) return;
        var s = view.state;
        long now = mob.level().getGameTime();
        if (s.boss() == 0
                || s.phase() != PoiseSnapshot.BROKEN
                || s.spent()
                || s.hint() == 4
                || view.executing(now)
                || view.remaining(now) <= 0
                || !mob.isAlive()
                || s.point() == null
                || s.point().distanceToSqr(mob.position()) > 1024) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null
                || player.isSpectator()
                || mc.options.hideGui
                || mob.isInvisibleTo(player)
                || PoiseSync.visibility() == PoiseSnapshot.Visibility.OFF) return;
        var camera = mc.gameRenderer.getMainCamera().getPosition();
        var at = s.point();
        double distance = camera.distanceTo(at);
        if (distance < .2 || distance > 40) return;
        boolean reserved =
                s.priorityPlayerId() >= 0
                        && player.getId() != s.priorityPlayerId()
                        && now - view.receipt < s.priorityTicks();
        boolean ready = !reserved && instruction(mob, player, s).equals("execute");
        int rgb = reserved ? 0xaec3df : ready ? 0x83ffdc : 0xffc25c;
        // Project a recessed weak point to the visible front of that part, never through walls.
        Vec3 viewDir = camera.subtract(at).normalize();
        var part = s.part() >= 0 ? mob.level().getEntity(s.part()) : null;
        var box = part == null ? mob.getBoundingBox() : part.getBoundingBox();
        if (box.contains(at)) at = box.clip(camera, at).orElse(at);
        at = at.add(viewDir.scale(.075));
        Vec3 right = viewDir.cross(Math.abs(viewDir.y) > .95 ? new Vec3(0, 0, 1) : UP).normalize();
        Vec3 up = right.cross(viewDir);
        var fx = new AttackFx(mob.getPosition(partial), x, y, z, pose, buffers);
        double pulse = Math.sin((now - view.since + partial) * .32);
        double radius = Math.min(.35, .13 + distance * .012) * (ready ? .8 : 1) * (1 + .07 * pulse);
        for (int i = 0; i < 4; i++) {
            double angle = 90 * i;
            fx.arc(
                    at,
                    right.scale(radius),
                    up.scale(radius),
                    angle - 26,
                    angle + 26,
                    .026f,
                    rgb,
                    .92f);
        }
        var tip = at.add(up.scale(radius * 1.32));
        for (int sign : new int[] {-1, 1}) {
            fx.line(
                    tip,
                    tip.add(up.scale(radius * .43)).add(right.scale(sign * radius * .5)),
                    .026f,
                    rgb,
                    .93f);
        }
        if (ready) fx.glow(at, .065f, 0xeaffeb, .85f);
    }
}
