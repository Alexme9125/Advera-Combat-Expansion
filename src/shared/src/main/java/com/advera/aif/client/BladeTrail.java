package com.advera.aif.client;

import com.advera.aif.ExecutionMotions;
import com.advera.aif.SaberLight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.client.animation.property.ClientAnimationProperties;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/** Camera-independent samples of the weapons actually drawn, rather than a predicted swing. */
public final class BladeTrail {
    private record Frame(Matrix4f view, float partial) {}

    private static final Map<Player, Frame> FRAMES = new WeakHashMap<>();
    private static final Map<Player, Track[]> TRACKS = new WeakHashMap<>();
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");

    private BladeTrail() {}

    /**
     * Save the basis of this equipment pass. No camera yaw, world position or player is retained.
     */
    public static void begin(
            Player player, PoseStack stack, double x, double y, double z, float partial) {
        FRAMES.put(
                player,
                new Frame(
                        new Matrix4f(stack.last().pose())
                                .translate((float) x, (float) y, (float) z),
                        partial));
    }

    /** Stop sampling when the dispatcher finishes this player. */
    public static void end(Player player, PoseStack stack) {
        FRAMES.remove(player);
    }

    /** Forge passes only the GUI flag into the shared saber renderer. */
    public static boolean firstPersonPass() {
        return FRAMES.isEmpty() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    /** Called immediately after Machinera submits the hilt, inside its balanced pose stack. */
    public static void project(ItemStack item, PoseStack poses, boolean firstPerson) {
        if (SaberLight.of(item) != SaberLight.RED) return;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof AbstractContainerScreen<?>) return;
        if (firstPerson) {
            if (mc.player != null) project(mc.player, item, poses, BladeCanvas.partial());
        } else {
            for (var entry : FRAMES.entrySet()) {
                Player player = entry.getKey();
                if (player.getMainHandItem() == item || player.getOffhandItem() == item) {
                    project(player, item, poses, entry.getValue().partial);
                    return;
                }
            }
        }
    }

    private static void project(Player player, ItemStack item, PoseStack poses, float partial) {
        var hand =
                player.getOffhandItem() == item
                        ? InteractionHand.OFF_HAND
                        : InteractionHand.MAIN_HAND;
        var patch = EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class);
        float amount = ExecutionMotions.extension(patch, hand, partial);
        if (amount >= 1) return;
        // The hilt has already been emitted. Contract only the core and the glow at the emitter.
        float base = SaberLight.RED.root * 16;
        poses.translate(0, base, 0);
        poses.scale(1, Math.max(.001f, amount), 1);
        poses.translate(0, -base, 0);
        if (AUDIT)
            LogUtils.getLogger()
                    .info("[AIF_BLADE] red extension={} player={}", amount, player.getId());
    }

    private static Vec3 point(Matrix4f pose, float y) {
        var p = pose.transformPosition(0, y, 0, new Vector3f());
        return new Vec3(p.x, p.y, p.z);
    }

    private static boolean swinging(Player player, PlayerPatch<?> patch, InteractionHand hand) {
        if (PoiseClient.isExecuting(player)) return true;
        if (patch != null && patch.getAnimator() != null) {
            var playback = patch.getAnimator().getPlayerFor(null);
            if (playback != null
                    && playback.getRealAnimation() != null
                    && playback.getRealAnimation().get() instanceof AttackAnimation attack) {
                if (playback.getAnimation().get().isLinkAnimation()) return false;
                var logical =
                        hand == patch.getPrimaryHand()
                                ? InteractionHand.MAIN_HAND
                                : InteractionHand.OFF_HAND;
                // A dual finisher has a single attack phase but cuts with both weapons.
                var strokes = attack.getProperty(ClientAnimationProperties.TRAIL_EFFECT);
                if (strokes.isPresent()) {
                    float now = playback.getElapsedTime();
                    for (var stroke : strokes.get()) {
                        if ((stroke.hand() == null || stroke.hand() == logical)
                                && now >= stroke.startTime()
                                && now <= stroke.endTime() + .05f) return true;
                    }
                    return false;
                }
                var id = playback.getRealAnimation().registryName();
                var phase = attack.getPhaseByTime(playback.getElapsedTime());
                return (id != null && id.getPath().equals("biped/combat/sword_dual_airslash"))
                        || (phase != null && phase.hand == logical);
            }
        }
        return player.swinging && player.swingingArm == hand;
    }

    /**
     * The enclosing hand renderer already applied the current animation and its item correction.
     */
    public static void draw(
            Player player,
            ItemStack item,
            ItemDisplayContext display,
            boolean left,
            PoseStack stack,
            MultiBufferSource buffers) {
        var mc = Minecraft.getInstance();
        if (player.level() != mc.level || player.isSpectator() || player.isInvisible()) return;
        Frame frame = FRAMES.get(player);
        boolean first = frame == null;
        if (first && (player != mc.player || !mc.options.getCameraType().isFirstPerson())) return;
        if (mc.screen instanceof AbstractContainerScreen<?> && player == mc.player) return;
        float partial = first ? BladeCanvas.partial() : frame.partial;
        int slot = (first ? 2 : 0) + (left ? 1 : 0);
        var id = BuiltInRegistries.ITEM.getKey(item.getItem());
        var light = id.getNamespace().equals("mhera") ? SaberLight.forTrail(item) : null;
        boolean saber = light != null;
        var state =
                id.getNamespace().equals("cataclysm") ? CatPoseState.sample(player, partial) : null;
        var hand =
                player.getOffhandItem() == item
                        ? InteractionHand.OFF_HAND
                        : player.getMainHandItem() == item
                                ? InteractionHand.MAIN_HAND
                                : left
                                                == (player.getMainArm()
                                                        == net.minecraft.world.entity.HumanoidArm
                                                                .LEFT)
                                        ? InteractionHand.MAIN_HAND
                                        : InteractionHand.OFF_HAND;
        var art =
                state == null || !id.getPath().equals(state.weapon())
                        ? null
                        : CatLight.forHand(state, hand);
        boolean barrel = !first && art == CatLight.BEAM;
        if (!saber && art == null) {
            var previous = TRACKS.get(player);
            if (previous != null) previous[slot] = null;
            return;
        }
        var detail = mc.options.particles().get();
        Matrix4f view = first ? new Matrix4f() : frame.view;
        Matrix4f inverse = new Matrix4f(view).invert();
        if (!inverse.isFinite()) return;
        Vec3 eye = point(inverse, 0);
        if (saber || barrel) {
            // Endpoints are relative to the displayed model's centre.
            var model = mc.getItemRenderer().getModel(item, player.level(), player, player.getId());
            stack.pushPose();
            model.getTransforms().getTransform(display).apply(left, stack);
        }
        Matrix4f local = inverse.mul(stack.last().pose());
        if (saber || barrel) stack.popPose();
        if (!local.isFinite()) return;
        Vec3 root, tip;
        if (barrel) {
            tip = GatlingMuzzle.tip(local, item, partial);
            root =
                    tip.subtract(
                            new Vec3(local.m20(), local.m21(), local.m22()).normalize().scale(.28));
            if (!state.releasing()) GatlingMuzzle.capture(player, tip, partial);
        } else {
            root = point(local, saber ? light.root : art.start);
            tip = point(local, saber ? light.tip : art.end);
        }
        var patch = saber ? EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class) : null;
        if (light == SaberLight.RED)
            tip = root.lerp(tip, ExecutionMotions.extension(patch, hand, partial));
        if (root.distanceToSqr(tip) < .0001) {
            var previous = TRACKS.get(player);
            if (previous != null) previous[slot] = null;
            return;
        }
        double time = player.tickCount + (double) partial;
        boolean striking = !saber || swinging(player, patch, hand);
        var draw =
                new Ink(
                        new BladeCanvas(buffers.getBuffer(BladeCanvas.LIGHT), view),
                        eye,
                        first ? .69 : 1);
        var track = TRACKS.computeIfAbsent(player, p -> new Track[4]);
        // A color change in the same hand starts a fresh arc, even when the item ID is unchanged.
        if (track[slot] == null
                || !track[slot].item.equals(id.getPath())
                || track[slot].light != light) {
            track[slot] = new Track(id.getPath(), light);
            if (AUDIT)
                LogUtils.getLogger()
                        .info(
                                "[AIF_BLADE] player={} item={} hand={} first={} length={} light={}",
                                player.getId(),
                                id,
                                hand,
                                first,
                                root.distanceTo(tip),
                                light);
        }
        int cut = !striking ? -1 : saber ? ExecutionMotions.saberCut(patch, hand) : 0;
        var ray = new Ray(root, tip, time, cut);
        track[slot].render(draw, ray, art, detail);
        if (saber) {
            // The native mesh supplies the solid core. Add only a very soft outer corona.
            Vec3 side = tip.subtract(root).cross(eye.subtract(root)).normalize();
            double pulse = .14 + .012 * Math.sin(time * .67);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 inner = side.scale(sign * .046);
                Vec3 outer = side.scale(sign * pulse);
                draw.quad(
                        root.add(inner),
                        tip.add(inner),
                        tip.add(outer),
                        root.add(outer),
                        light.rim,
                        .15,
                        light.rim,
                        .15,
                        light.rim,
                        0,
                        light.rim,
                        0);
            }
        } else {
            art.emit(draw, ray, state, detail, hand);
        }
    }

    record Ray(Vec3 root, Vec3 tip, double time, int cut) {
        Vec3 at(double fraction) {
            return root.lerp(tip, fraction);
        }

        // Interpolate on the rotation arc. A chord between tips visibly shortens a fast swing.
        Ray blend(Ray next, double f) {
            Vec3 a = root.lerp(next.root, f);
            Vec3 start = tip.subtract(root).normalize();
            Vec3 end = next.tip.subtract(next.root).normalize();
            double cos = start.dot(end);
            Vec3 direction;
            if (cos > .9) {
                direction = start.lerp(end, f).normalize();
            } else {
                Vec3 tangent = end.subtract(start.scale(cos));
                if (tangent.lengthSqr() < 1e-8)
                    tangent =
                            start.cross(
                                    Math.abs(start.y) < .96
                                            ? new Vec3(0, 1, 0)
                                            : new Vec3(1, 0, 0));
                double angle = f * Math.acos(Math.max(-1, cos));
                direction =
                        start.scale(Math.cos(angle))
                                .add(tangent.normalize().scale(Math.sin(angle)));
            }
            Vec3 b = a.add(direction.scale(root.distanceTo(tip)));
            return new Ray(a, b, time + f * (next.time - time), Math.max(cut, next.cut));
        }
    }

    private static final class Track {
        final String item;
        final SaberLight light;
        final ArrayList<Ray> samples = new ArrayList<>();
        boolean reported;

        Track(String item, SaberLight light) {
            this.item = item;
            this.light = light;
        }

        void render(Ink draw, Ray now, CatLight art, ParticleStatus detail) {
            double life = art == null ? 3.35 : art.life;
            if (detail == ParticleStatus.DECREASED) life *= .78;
            if (detail == ParticleStatus.MINIMAL) life *= .46;
            if (!samples.isEmpty()) {
                Ray prev = samples.get(samples.size() - 1);
                double dt = now.time - prev.time;
                if (dt < -.01 || dt > 1.65 || now.root.distanceToSqr(prev.root) > 6.25)
                    samples.clear();
                else if (dt < .045
                        && samples.size() > 1
                        && now.time - samples.get(samples.size() - 2).time < .095)
                    samples.remove(samples.size() - 1);
            }
            samples.add(now);
            while (samples.size() > 52 || now.time - samples.get(0).time > life + .5)
                samples.remove(0);
            for (int i = 1; i < samples.size(); i++) {
                Ray a = samples.get(i - 1), b = samples.get(i);
                double dt = b.time - a.time;
                int cut = Math.max(a.cut, b.cut);
                if (dt <= .00001 || cut < 0 || now.time - b.time >= life) continue;
                // Never join two strokes across a missed render frame. Shorter early arcs
                // leave a clean silhouette for the opposite hand and the final rising slash.
                if (cut > 0 && a.cut != b.cut && dt > .55) continue;
                double fade = cut == 1 || cut == 2 ? life * .68 : life;
                double span = b.tip.distanceTo(a.tip);
                double speed = span / dt;
                double power = Math.min(1, Math.max(0, (speed - .068) * 2.6));
                if (power < .05 || span > 3.7) continue;
                if (cut > 0) power *= cut == 3 ? 1.38 : 1.14;
                if (AUDIT && !reported && power > .4) {
                    reported = true;
                    LogUtils.getLogger()
                            .info(
                                    "[AIF_BLADE] trail={} speed={} life={} light={}",
                                    item,
                                    speed,
                                    life,
                                    light);
                }
                int pieces =
                        cut > 0
                                ? Math.min(16, 1 + (int) (span / .10))
                                : Math.min(9, 1 + (int) (span / .16));
                Ray last = a;
                for (int j = 1; j <= pieces; j++) {
                    Ray edge = j == pieces ? b : a.blend(b, j / (double) pieces);
                    double u = Math.max(0, 1 - (now.time - last.time) / fade);
                    double v = Math.max(0, 1 - (now.time - edge.time) / fade);
                    ribbon(draw, last, edge, art, power, u * u, v * v, detail);
                    last = edge;
                }
            }
        }

        private void ribbon(
                Ink draw,
                Ray a,
                Ray b,
                CatLight art,
                double power,
                double u,
                double v,
                ParticleStatus detail) {
            int edge = art == null ? light.edge : art.hot;
            int middle = art == null ? light.middle : art.bright;
            int shade = art == null ? light.rim : art.dark;
            double left = power * u, right = power * v;
            double x = .08 + .64 * (1 - u), y = .08 + .64 * (1 - v);
            draw.quad(
                    a.at(x),
                    b.at(y),
                    b.at(.88),
                    a.at(.88),
                    shade,
                    0,
                    shade,
                    0,
                    middle,
                    right * .51,
                    middle,
                    left * .51);
            draw.quad(
                    a.at(.88),
                    b.at(.88),
                    b.at(.98),
                    a.at(.98),
                    middle,
                    left * .51,
                    middle,
                    right * .51,
                    edge,
                    right * .81,
                    edge,
                    left * .81);
            draw.quad(
                    a.at(.98),
                    b.at(.98),
                    b.at(1.08),
                    a.at(1.08),
                    edge,
                    left * .81,
                    edge,
                    right * .81,
                    shade,
                    0,
                    shade,
                    0);
            if (detail == ParticleStatus.ALL) {
                draw.quad(
                        a.at(.67),
                        b.at(.67),
                        b.at(.688),
                        a.at(.688),
                        edge,
                        .39 * left,
                        edge,
                        .39 * right,
                        middle,
                        0,
                        middle,
                        0);
                draw.quad(
                        a.at(1.054),
                        b.at(1.054),
                        b.at(1.071),
                        a.at(1.071),
                        middle,
                        .62 * left,
                        middle,
                        .62 * right,
                        edge,
                        0,
                        edge,
                        0);
            }
        }
    }

    record Ink(BladeCanvas canvas, Vec3 eye, double gain) {
        int color(int rgb, double alpha) {
            return rgb | (int) (255 * Math.min(1, gain * alpha)) << 24;
        }

        void quad(
                Vec3 a,
                Vec3 b,
                Vec3 c,
                Vec3 d,
                int ca,
                double aa,
                int cb,
                double ab,
                int cc,
                double ac,
                int cd,
                double ad) {
            // Face the camera, including when the other hand sweeps in the opposite direction.
            boolean reverse = b.subtract(a).cross(d.subtract(a)).dot(eye.subtract(a)) < 0;
            canvas.point(a, color(ca, aa));
            canvas.point(reverse ? d : b, reverse ? color(cd, ad) : color(cb, ab));
            canvas.point(c, color(cc, ac));
            canvas.point(reverse ? b : d, reverse ? color(cb, ab) : color(cd, ad));
        }

        void spark(Vec3 a, Vec3 b, double width, int hot, int rim, double alpha) {
            Vec3 side = b.subtract(a).cross(eye.subtract(a)).normalize().scale(width);
            Vec3 mid = a.lerp(b, .40);
            quad(a, mid.add(side), b, mid.subtract(side), rim, 0, hot, alpha, rim, 0, hot, alpha);
        }
    }
}
