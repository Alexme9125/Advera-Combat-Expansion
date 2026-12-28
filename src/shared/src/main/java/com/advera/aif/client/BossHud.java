package com.advera.aif.client;

import com.advera.aif.*;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Draw below the actual visible stack, with a fallback health bar for unlabelled encounters. */
public final class BossHud {
    private BossHud() {}

    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");
    private static String previous;

    /** Finish the current overlay pass, including custom and auxiliary boss bars. */
    public static void draw(GuiGraphics g) {
        var layout = BossHudLayout.finish(g);
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null
                || mc.level == null
                || mc.options.hideGui
                || PoiseSync.visibility() == PoiseSnapshot.Visibility.OFF) return;
        var patch = EpicFightCapabilities.getEntityPatch(p, LocalPlayerPatch.class);
        var selected = patch == null ? null : patch.getTarget();
        Mob target = null;
        double best = -1;
        long now = mc.level.getGameTime();
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Mob m) || !m.isAlive() || m.isInvisibleTo(p)) continue;
            var s = BossClient.view(m);
            if (s == null) continue;
            boolean pointed = m == selected || mc.crosshairPickEntity == m;
            if (PoiseSync.visibility() == PoiseSnapshot.Visibility.TARGET && !pointed) continue;
            boolean down = s.phase() == 2;
            if (!pointed && !s.recent() && !down && s.boss() >= 20 && m.distanceToSqr(p) > 144)
                continue;
            double rank =
                    (s.executionPlayerId() == p.getId() ? 100000 : 0)
                            + (pointed ? 40000 : 0)
                            + (down ? 20000 : 0)
                            + (s.recent() ? 10000 : 0)
                            + 12000
                            - m.distanceToSqr(p);
            if (rank > best) {
                best = rank;
                target = m;
            }
        }
        if (target == null) {
            previous = null;
            return;
        }
        var view = PoiseClient.view(target);
        var s = view.state;
        int w = Math.min(182, g.guiWidth() - 18), x = (g.guiWidth() - w) / 2;
        int y = layout.rows == 0 ? 15 : layout.poiseY();
        // Do not clamp upward into the final health bar on very small or crowded screens.
        if (w < 1 || y + 5 > g.guiHeight()) return;
        if (layout.rows == 0) {
            g.drawCenteredString(
                    mc.font, target.getDisplayName(), g.guiWidth() / 2, y - 11, 0xfffaf3e5);
            g.fill(x - 1, y - 1, x + w + 1, y + 4, 0xda1b1115);
            g.fill(
                    x,
                    y,
                    x + (int) (w * target.getHealth() / target.getMaxHealth()),
                    y + 3,
                    0xffcd5353);
            y += 7;
        }
        int phase = s.phase(), t = (int) view.remaining(now);
        boolean frost = s.boss() == 11, down = phase == 2;
        boolean priority =
                now - view.receipt < s.priorityTicks()
                        && s.priorityPlayerId() >= 0
                        && s.priorityPlayerId() != p.getId();
        int color = frost ? 0xff80dbee : 0xfff2b453;
        if (s.layers() > 0) color = 0xffc4affe;
        if (phase == 3) color = 0xff9cabb2;
        if (down) color = s.spent() ? 0xffdc8166 : 0xffffd87a;
        int max = s.layers() > 0 ? s.layers() : s.maximum();
        int current = s.layers() > 0 ? s.shields() : s.current();
        double ratio =
                down ? (double) t / Math.max(1, s.duration()) : (double) current / Math.max(1, max);
        int fill = Mth.clamp((int) Math.ceil(w * ratio), 0, w);
        g.fill(x - 1, y - 1, x + w + 1, y + 5, 0xe0191518);
        g.fill(x, y, x + w, y + 4, 0xff423635);
        g.fill(x, y, x + fill, y + 4, color);
        g.fill(x, y, x + fill, y + 1, 0x70ffffff);
        if (!down && !frost && s.layers() == 0 && phase < 2 && current > 0) {
            int estimate = ManualKeys.preview(target, current, max, s.nodes());
            for (int n = Math.max(x, x + fill - (int) Math.ceil((double) w * estimate / max));
                    n < x + fill;
                    n += 3) {
                g.fill(n, y + 2, n + 1, y + 4, 0xfff7f5c2);
                g.fill(n + 1, y, n + 2, y + 2, 0xfff7f5c2);
            }
            if (estimate >= current) {
                g.fill(x - 6, y + 1, x - 2, y + 3, 0xfff7f5c2);
                g.fill(x - 5, y, x - 3, y + 4, 0xfff7f5c2);
            }
        }
        if (!down) {
            int cuts = s.layers() > 0 ? s.layers() : frost ? 2 : s.nodes() + 1;
            for (int i = 1; i < Math.min(cuts, 24); i++) {
                int a = x + Math.round(w * i / (float) cuts);
                g.fill(a - 1, y - 1, a + 1, y + 5, 0xff170f10);
                if (!frost && s.layers() == 0) g.fill(a - 2, y - 2, a + 2, y, 0xfff8deac);
            }
        }
        String key =
                phase == 5
                        ? "pending"
                        : phase == 3
                                ? "recover"
                                : down
                                        ? (s.executionPlayerId() >= 0
                                                ? "executing"
                                                : s.spent()
                                                        ? "pursue"
                                                        : priority
                                                                ? "reserved"
                                                                : s.hint() == 4
                                                                        ? "burn"
                                                                        : BossWeakPoint.instruction(
                                                                                target, p, s))
                                        : phase == 1
                                                ? "stagger"
                                                : s.layers() > 0
                                                        ? "ward"
                                                        : frost
                                                                ? "ice"
                                                                : switch (s.hint()) {
                                                                    case 1 -> "windup";
                                                                    case 2 -> "guard";
                                                                    case 3 -> "counter";
                                                                    case 4 -> "burn";
                                                                    case 5 -> "locked";
                                                                    default -> "poise";
                                                                };
        String reading =
                down
                        ? String.format(java.util.Locale.ROOT, "%.1f s", t / 20f)
                        : frost
                                ? (current > max / 2 ? 2 : current > 0 ? 1 : 0) + " / 2"
                                : current + " / " + max;
        var label = Component.translatable("aif.boss." + key).append("   " + reading);
        int left = (g.guiWidth() - mc.font.width(label)) / 2;
        if (y + 17 <= g.guiHeight()) {
            g.fill(left - 3, y + 6, g.guiWidth() - left + 3, y + 17, 0xaa101215);
            g.drawString(mc.font, label, left, y + 7, 0xfffff2dd);
        }
        if (AUDIT) {
            double scale = mc.getWindow().getGuiScale();
            String sample =
                    s.id()
                            + "/"
                            + phase
                            + "/"
                            + layout.rows
                            + "/"
                            + layout.custom
                            + "/"
                            + layout.extraLives
                            + "/"
                            + layout.texture
                            + "/"
                            + layout.lastY
                            + "/"
                            + layout.bottom
                            + "/"
                            + g.guiWidth()
                            + "/"
                            + g.guiHeight()
                            + "/"
                            + scale;
            if (sample.equals(previous)) return;
            previous = sample;
            LogUtils.getLogger()
                    .info(
                            "[AIF_BOSS_HUD] mob={} boss={} phase={} value={}/{} slots={} custom={} lives={} lastY={} increment={} healthBottom={} poiseX={} poiseY={} poiseWidth={} labelY={} gui={}x{} scale={} texture={}",
                            s.id(),
                            s.boss(),
                            phase,
                            current,
                            max,
                            layout.rows,
                            layout.custom,
                            layout.extraLives,
                            layout.lastY,
                            layout.increment,
                            layout.rows == 0 ? 19 : layout.bottom,
                            x,
                            y,
                            w,
                            y + 7,
                            g.guiWidth(),
                            g.guiHeight(),
                            scale,
                            layout.texture);
        }
    }
}
