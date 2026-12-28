package com.advera.aif.client;

import com.advera.aif.PoiseSnapshot;
import com.advera.aif.PoiseSnapshot.Visibility;
import com.advera.aif.PoiseSync;
import com.advera.aif.PoiseTargets;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.client.gui.EntityUI;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.config.ClientConfig;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** A separate break gauge below the health and stun shields. Width matches the native 64px bar. */
final class PoiseOverlay extends EntityUI {
    private static final int[] DIGITS = {
        0, 0b010110010010111, 0b111001111100111, 0b111001111001111, 0b101101111001001
    };
    private static final float UNIT = 1f / 64;

    @FunctionalInterface
    interface Ink {
        void quad(float x1, float y1, float x2, float y2, int argb);
    }

    record Anchor(float x, float y, float z, float scale) {}

    // Use just one bar. If a large enemy's head leaves the top edge, intersect its vertical
    // centreline with a ray 12% down the actual camera frustum (including third-person views).
    private static Anchor anchor(Mob mob, float partial, PoiseClient.View view) {
        float height = mob.getBbHeight() + .25f;
        Anchor normal = new Anchor(0, height, 0, 1);
        if (mob.getBbHeight() < 2.8f) return normal;
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        var origin = mob.getPosition(partial);
        var eye = camera.getPosition();
        var base = origin.subtract(eye);
        var forward = new Vec3(camera.getLookVector());
        var up = new Vec3(camera.getUpVector());
        var projection = RenderSystem.getProjectionMatrix();
        float focal = projection.m11();
        if (projection.m33() != 0 || focal <= 0) return normal;
        var head = base.add(0, height, 0);
        if (head.dot(up) * focal <= head.dot(forward) * .91) return normal;
        double slope = .76 / focal;
        double denom = up.y - forward.y * slope;
        if (denom <= .001) return normal;
        double y = (base.dot(forward) * slope - base.dot(up)) / denom;
        if (y < 0 || y >= height) return normal;
        var ray = base.add(0, y, 0);
        double depth = ray.dot(forward);
        if (depth <= .2) return normal;
        if (mob.level()
                        .clip(
                                new ClipContext(
                                        eye,
                                        origin.add(0, y, 0),
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        mob))
                        .getType()
                != HitResult.Type.MISS) return null;
        // Move the quad along that same unobstructed ray, in front of the bowed torso. Keep its
        // projected width stable as the camera closes in instead of filling the player's screen.
        double front = Math.max(.14, Math.min(depth * .48, 3.0));
        var offset = ray.scale(front / depth).subtract(base);
        if (view != null) view.audit(64, "edge", mob.level().getGameTime());
        return new Anchor(
                (float) offset.x,
                (float) offset.y,
                (float) offset.z,
                (float) (front * .46 / focal));
    }

    private static boolean target(Mob mob, LocalPlayerPatch player) {
        LivingEntity lock = player.getTarget();
        return mob == (lock != null ? lock : Minecraft.getInstance().crosshairPickEntity);
    }

    private static float opacity(
            Mob mob, LocalPlayerPatch player, PoiseClient.View view, float partial) {
        if (PoiseSync.visibility() != Visibility.COMBAT || target(mob, player)) return 1;
        if (view == null) return 0;
        long now = mob.level().getGameTime();
        if (view.state.phase() == PoiseSnapshot.BROKEN && view.controlled(now)) return 1;
        return view.recentOpacity(now, partial);
    }

    @Override
    public boolean shouldDraw(
            LivingEntity entity,
            LivingEntityPatch<?> patch,
            LocalPlayerPatch player,
            float partial) {
        if (!(entity instanceof Mob mob) || !mob.isAlive() || player == null) return false;
        var mc = Minecraft.getInstance();
        var viewer = player.getOriginal();
        var mode = PoiseSync.visibility();
        if (com.advera.aif.BossCatalog.enabled(mob) || BossClient.view(mob) != null) return false;
        if (mode == Visibility.OFF
                || ClientConfig.healthBarVisibility == ClientConfig.HealthBarVisibility.NONE
                || mc.options.hideGui
                || mc.getCameraEntity() == null
                || mob == viewer.getVehicle()
                || mob.isInvisibleTo(viewer)
                || mob.distanceToSqr(mc.getCameraEntity()) >= 400) return false;
        if (mode == Visibility.TARGET && !target(mob, player)) return false;
        if (mode == Visibility.HEALTH && !HEALTH_BAR.shouldDraw(mob, patch, player, partial))
            return false;
        var view = PoiseClient.view(mob);
        if (opacity(mob, player, view, partial) <= 0) return false;
        // A synced neutral may be hostile on the server while its AI target is not replicated.
        return (view != null || PoiseTargets.eligible(mob, viewer)) && viewer.hasLineOfSight(mob);
    }

    @Override
    public void draw(
            LivingEntity entity,
            LivingEntityPatch<?> patch,
            LocalPlayerPatch player,
            PoseStack stack,
            MultiBufferSource buffers,
            float partial) {
        if (!(entity instanceof Mob mob)) return;
        var view = PoiseClient.view(mob);
        int max = view == null ? PoiseTargets.maximum(mob) : view.state.maximum();
        if (max <= 0) return;
        int current = view == null ? max : view.state.current();
        long now = mob.level().getGameTime();
        boolean shield = patch != null && patch.getStunShield() > 0;
        float bottom = shield ? -10 : -8;
        stack.pushPose();
        try {
            var point = anchor(mob, partial, view);
            if (point == null) return;
            Ink ink = PoiseCanvas.align(stack, mob, buffers, partial, point);
            Bar bar = new Bar(ink, bottom, opacity(mob, player, view, partial));
            bar.box(-32, 0, 32, 4, 0x292223);
            if (view != null) view.audit(2, "bar", now);
            bar.box(-31, 1, 31, 3, 0x55443b);
            if (shield) bar.shield();
            if (view != null && view.state.phase() == PoiseSnapshot.BROKEN) {
                float left = Math.max(0, view.remaining(now) - partial);
                if (left > 0 || view.executing(now)) {
                    bar.broken(left);
                    if (left > 0 && !view.state.spent() && !view.executing(now)) {
                        if (view.state.priorityPlayerId() >= 0
                                && view.state.priorityPlayerId() != player.getOriginal().getId()
                                && view.state.priorityTicks() > now - view.receipt) {
                            bar.lock();
                            view.audit(4, "reserved", now);
                        } else if (canExecute(player, mob)) {
                            bar.sword();
                            view.audit(8, "ready", now);
                        }
                    }
                    return;
                }
                current = max;
            }
            float end = -31 + 62f * current / max;
            boolean recovering =
                    view != null
                            && view.state.phase() == PoiseSnapshot.PROTECTED
                            && view.remaining(now) > 0;
            bar.box(-31, 1, end, 3, recovering ? 0xb4ac99 : 0xf4a633);
            bar.box(-31, 2, end, 3, recovering ? 0xe2ded0 : 0xffcf63);
            if (!recovering
                    && current > 0
                    && (view == null || view.state.phase() != PoiseSnapshot.WAITING)) {
                int estimate =
                        ManualKeys.preview(mob, current, max, max == 240 ? 2 : max == 180 ? 1 : 0);
                for (float n = Math.max(-31, end - 62f * estimate / max); n < end; n += 2.4f) {
                    bar.box(n, 2, Math.min(end, n + .85f), 3, 0xfff6da);
                    if (n + .55f < end) bar.box(n + .55f, 1, Math.min(end, n + 1.4f), 2, 0xfff6da);
                }
                if (estimate >= current) {
                    bar.box(-35, 1, -31, 3, 0xffffcc);
                    bar.box(-34, 0, -32, 4, 0xffffcc);
                }
            }
            if (view != null) {
                float flash = Mth.clamp(1 - ((now - view.hitAt) + partial) / 7f, 0, 1);
                if (flash > 0 && view.from > current) {
                    bar.box(end, 1, end + 62f * (view.from - current) / max * flash, 3, 0xffedb9);
                }
            }
            if (max == 180 && current > 90) bar.notch(0);
            if (max == 240) {
                if (current > 80) bar.notch(-31f / 3);
                if (current > 160) bar.notch(31f / 3);
            }
        } finally {
            stack.popPose();
        }
    }

    private static boolean canExecute(LocalPlayerPatch player, Mob mob) {
        var actor = player.getOriginal();
        // Epic Fight 1.20 has separate BOW and CROSSBOW categories, 1.21 combines them.
        var category = player.getPrimaryItemCapability().getWeaponCategory();
        switch (category.toString().toUpperCase(Locale.ROOT)) {
            case "BOW", "CROSSBOW", "RANGED", "SHIELD" -> {
                return false;
            }
            default -> {}
        }
        return target(mob, player)
                && player.isEpicFightMode()
                && !actor.isPassenger()
                && !actor.isSpectator()
                && PoiseTargets.supported(actor, mob)
                && !actor.isSprinting()
                && !actor.isUsingItem()
                && PoiseTargets.safe(mob)
                && PoiseTargets.inReach(actor, mob);
    }

    private record Bar(Ink pen, float y, float alpha) {
        void box(float x1, float y1, float x2, float y2, int rgb) {
            if (x2 <= x1 || y2 <= y1) return;
            pen.quad(
                    x1 * UNIT,
                    (y + y1) * UNIT,
                    x2 * UNIT,
                    (y + y2) * UNIT,
                    Math.round(alpha * 255) << 24 | rgb);
        }

        void notch(float x) {
            box(x - .8f, 0, x + .8f, 4, 0x2b1c0e);
            box(x - 1, -1, x + 1, 0, 0xffe1a2);
        }

        void broken(float left) {
            // The main bar remains empty. A hairline below it and a digit count down the opening.
            box(-31, -1.6f, -31 + 62 * Mth.clamp(left / 80f, 0, 1), -.35f, 0xff9154);
            for (int i = 0; i < 3; i++) {
                float dx = i == 1 ? -1 : 0;
                box(dx, 2 * i - 1, dx + 1.7f, 2 * i + 1, 0xffdbb1);
            }
            if (left <= 0) return;
            int glyph = DIGITS[Mth.clamp(Mth.ceil(left / 20), 1, 4)];
            box(33, -3, 41, 7, 0x332124);
            for (int i = 0; i < 15; i++) {
                if ((glyph & (1 << (14 - i))) == 0) continue;
                float x = 34.75f + (i % 3) * 1.5f, row = 4.25f - (i / 3) * 1.5f;
                box(x, row, x + 1.5f, row + 1.5f, 0xffdfab);
            }
        }

        void lock() {
            box(43, -2, 51, 4, 0x302523);
            box(44, -1, 50, 3, 0xf1c38a);
            box(44, 4, 45.5f, 6, 0xf1c38a);
            box(48.5f, 4, 50, 6, 0xf1c38a);
            box(45.5f, 6, 48.5f, 7.5f, 0xf1c38a);
            box(46.5f, 0, 47.5f, 2, 0x442d22);
        }

        void sword() {
            for (int i = 0; i < 7; i++) {
                box(45 + i, -1 + i, 48 + i, 2 + i, 0xb44327);
                box(46 + i, -.5f + i, 47.5f + i, 1 + i, 0xfff1bb);
            }
            for (int i = 0; i < 5; i++) box(44 + i, 2 - i, 46 + i, 3.5f - i, 0xffb536);
            box(43, -3, 46, -1, 0x6c371e);
            box(42, -4, 44, -2, 0xffcd6b);
        }

        void shield() {
            box(33, 4, 38, 7, 0x7fb7ce);
            box(34, 3, 37, 4, 0x7fb7ce);
            box(35, 2, 36, 3, 0x7fb7ce);
        }
    }
}
