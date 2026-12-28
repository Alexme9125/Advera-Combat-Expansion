package com.advera.aif.client;

import com.advera.aif.BossAction;
import com.advera.aif.BossCatalog;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

/** Client attack sampling is independent of the optional bar and its visibility settings. */
public final class BossAttackScene {
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");
    private static final Map<Level, Map<Integer, State>> WORLDS = new WeakHashMap<>();

    private static final class State {
        final BossAction cue;
        final long start;
        boolean rendered, lit;

        State(BossAction action, long clock) {
            cue = action;
            start = clock - action.age();
        }

        boolean expired(long now) {
            return now < start || now - start >= cue.duration();
        }
    }

    private BossAttackScene() {}

    /** Receive from the server on the main thread. A tracking packet may precede the spawn. */
    public static void receive(BossAction cue) {
        Level level = Minecraft.getInstance().level;
        if (level == null || !cue.valid()) return;
        var states = WORLDS.computeIfAbsent(level, k -> new HashMap<>());
        long now = level.getGameTime();
        states.values().removeIf(state -> state.expired(now));
        if (cue.key() == 0) {
            var old = states.get(cue.actor());
            if (old != null && old.cue.uuid().equals(cue.uuid())) states.remove(cue.actor());
        } else states.put(cue.actor(), new State(cue, now));
        if (AUDIT)
            LogUtils.getLogger()
                    .info(
                            "[AIF_TELEGRAPH] receive={} boss={} key={} age={}",
                            cue.actor(),
                            cue.boss(),
                            cue.key(),
                            cue.age());
    }

    private static State view(Mob m) {
        var states = WORLDS.get(m.level());
        if (states == null || states.isEmpty()) return null;
        var s = states.get(m.getId());
        if (s == null || !s.cue.uuid().equals(m.getUUID())) return null;
        long now = m.level().getGameTime();
        if (s.expired(now) || m.isRemoved() || !m.isAlive() || BossCatalog.id(m) != s.cue.boss()) {
            states.remove(m.getId());
            return null;
        }
        if (m.isInvisible()) return null;
        var v = PoiseClient.view(m);
        if (v != null && (v.controlled(now) || BossApproach.active(v))) return null;
        return s;
    }

    /** Shared by the body, equipment, independent wing passes and world-space effects. */
    public static AttackFrame frame(Mob m, float partial) {
        State s = view(m);
        if (s == null) return null;
        var c = s.cue;
        float age = m.level().getGameTime() - s.start + Math.min(1, Math.max(0, partial));
        if (age >= c.duration()) return null;
        return new AttackFrame(
                c.key(), c.duration(), c.impact(), c.variant(), age, c.yaw(), c.pitch());
    }

    static void pose(Mob m, BossMotionBones.Body b, AttackFrame f, PoseStack stack) {
        int id = BossCatalog.id(m);
        if (id <= 8) ForestAttacks.pose(m, id, b, f, stack);
        else if (id <= 11) AetherAttacks.pose(m, id, b, f, stack);
        else if (id >= 31 && id <= 33) DragonAttacks.pose(m, id, b, f, stack);
        else HuntAttacks.pose(m, id, b, f, stack);
    }

    static void audit(Mob m, Object model, AttackFrame f, int edits) {
        if (!AUDIT) return;
        var s = view(m);
        if (s == null || s.rendered || f.age() < .5f) return;
        s.rendered = true;
        LogUtils.getLogger()
                .info(
                        "[AIF_TELEGRAPH] pose={} boss={} key={} bones={} model={}",
                        m.getId(),
                        s.cue.boss(),
                        f.key(),
                        edits,
                        model.getClass().getSimpleName());
    }

    /** Emit depth-tested marks in the world pass, including nonstandard multipart renderers. */
    public static void effects(
            Mob m,
            float partial,
            PoseStack stack,
            MultiBufferSource buffers,
            double x,
            double y,
            double z) {
        BossWeakPoint.draw(m, partial, stack, buffers, x, y, z);
        var f = frame(m, partial);
        if (f == null || x * x + y * y + z * z > 96 * 96) return;
        var mc = Minecraft.getInstance();
        if (mc.level != m.level() || mc.player == null || m.isInvisibleTo(mc.player)) return;
        int id = BossCatalog.id(m);
        var fx = new AttackFx(m.getPosition(partial), x, y, z, stack, buffers);
        if (id <= 8) ForestAttacks.effects(m, id, f, fx);
        else if (id <= 11) AetherAttacks.effects(m, id, f, fx);
        else if (id >= 31 && id <= 33) DragonAttacks.effects(m, id, f, fx);
        else HuntAttacks.effects(m, id, f, fx);
        if (AUDIT && fx.drawn()) {
            var s = view(m);
            if (s != null && !s.lit) {
                s.lit = true;
                LogUtils.getLogger()
                        .info(
                                "[AIF_TELEGRAPH] light={} boss={} key={} age={}",
                                m.getId(),
                                id,
                                f.key(),
                                f.age());
            }
        }
    }
}
