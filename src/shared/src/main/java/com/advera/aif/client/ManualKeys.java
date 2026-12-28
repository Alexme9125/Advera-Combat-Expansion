package com.advera.aif.client;

import com.advera.aif.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/**
 * Keep normal jump, use and wakeup controls available when the corresponding art is unavailable.
 */
public final class ManualKeys {
    static final KeyMapping ART =
            new KeyMapping(
                    "key.aif.combat_art", org.lwjgl.glfw.GLFW.GLFW_KEY_V, "key.epicfight.combat");
    private static int flags;

    /** Server-confirmed optional challenge flags for this player's book screen. */
    public static void progress(int bits) {
        flags = bits;
    }

    /** Whether the locally displayed skill has its personal mark. */
    public static boolean marked(yesman.epicfight.skill.Skill skill) {
        if (skill != null)
            for (Manual m : Manual.values())
                if ((flags & (1 << m.ordinal())) != 0 && skill == m.skill()) return true;
        return false;
    }

    private static boolean guard;
    private static boolean shown;
    private static LocalPlayer last;
    private static long sound;
    private static int sign;

    private ManualKeys() {}

    private static int axis(KeyMapping a, KeyMapping b) {
        return (a.isDown() ? 1 : 0) - (b.isDown() ? 1 : 0);
    }

    private static ManualInput read(int key) {
        var o = Minecraft.getInstance().options;
        return new ManualInput(key, axis(o.keyUp, o.keyDown), axis(o.keyLeft, o.keyRight));
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p != last) {
            guard = false;
            sound = 0;
            last = p;
            shown = false;
            if (p == null) flags = 0;
        }
        if (p != null
                && !shown
                && (Manual.ANCHOR.worn(p) || Manual.CRAB.worn(p) || Manual.TAIL.worn(p))) {
            p.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            "message.aif.key", ART.getTranslatedKeyMessage()),
                    true);
            shown = true;
        }
        while (ART.consumeClick()) {
            if (p != null
                    && mc.screen == null
                    && (Manual.ANCHOR.worn(p) || Manual.CRAB.worn(p) || Manual.TAIL.worn(p)))
                PoiseSync.input(read(ManualInput.ART));
        }
        if (p == null) return;
        PlayerPatch<?> patch = EpicFightCapabilities.getEntityPatch(p, PlayerPatch.class);
        boolean up =
                patch != null
                        && Manual.SILVER.worn(p)
                        && patch.isHoldingSkill(Manual.SILVER.skill());
        if (guard && !up && mc.screen == null && mc.options.keyUp.isDown())
            PoiseSync.input(read(ManualInput.COUNTER));
        guard = up;
    }

    /** Only take over the ground dodge slot, not a wake-up action. */
    public static boolean dodge() {
        var p = Minecraft.getInstance().player;
        if (p == null || !Manual.COIL.worn(p)) return false;
        var patch = EpicFightCapabilities.getEntityPatch(p, PlayerPatch.class);
        if (patch.getEntityState().knockDown()) return false;
        PoiseSync.input(read(ManualInput.STEP));
        return true;
    }

    /** The server verifies range, line of sight, cause of knockback and priority. */
    public static boolean move() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null) return false;
        var in = read(ManualInput.MOVE);
        if (Manual.WIND.worn(p) && !p.onGround() && (in.forward() != 0 || in.left() != 0)) {
            PoiseSync.input(in);
            return true;
        }
        if (!Manual.CLOSE.worn(p) || in.forward() != 1) return false;
        for (var m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(10))) {
            var view = PoiseClient.view(m);
            if (view == null) continue;
            var s = view.state;
            if (s.phase() != PoiseSnapshot.BROKEN
                    || s.spent()
                    || view.remaining(p.level().getGameTime()) <= 0) continue;
            if (s.priorityPlayerId() >= 0
                    && s.priorityPlayerId() != p.getId()
                    && p.level().getGameTime() - view.receipt < s.priorityTicks()) continue;
            Vec3 dest = s.boss() > 0 ? s.point() : ExecutionReach.point(p, m);
            if (dest != null
                    && p.getLookAngle().dot(dest.subtract(p.getEyePosition()).normalize()) > .65
                    && !ExecutionReach.boss(p, dest, null)) {
                PoiseSync.input(in);
                return true;
            }
        }
        return false;
    }

    static int preview(Mob m, int current, int max, int nodes) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || !Manual.LISTEN.worn(p)) return 0;
        var patch = EpicFightCapabilities.getEntityPatch(p, PlayerPatch.class);
        if (mc.crosshairPickEntity != m
                && patch.getTarget() != m
                && p.getLookAngle()
                                .dot(
                                        m.getBoundingBox()
                                                .getCenter()
                                                .subtract(p.getEyePosition())
                                                .normalize())
                        < .97) return 0;
        int amount = Manual.forecast(p);
        int stamp = m.getId() * 31 + current;
        if (amount > 0 && current > amount && stamp != sign && p.tickCount > sound) {
            for (int i = 1; i <= nodes; i++) {
                double cut = max * (nodes == 1 ? .5 : (max == 240 ? i / 3d : (i == 1 ? .33 : .67)));
                if (current > cut && current - amount <= cut) {
                    p.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, .25f, 1.6f);
                    sound = p.tickCount + 10;
                    sign = stamp;
                    break;
                }
            }
        }
        return amount;
    }
}
