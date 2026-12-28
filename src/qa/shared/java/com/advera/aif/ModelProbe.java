package com.advera.aif;

import com.advera.aif.Fighters.Move;
import com.advera.aif.Fighters.Spec;
import com.advera.aif.client.CombatPose;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Only packaged by -PaifProbe. Never adds a test entity to the level or changes its renderer. */
final class ModelProbe {
    private static final boolean CAPTURE = Boolean.getBoolean("aif.capture");
    private static final int LIMIT =
            Math.min(12, Math.max(0, Integer.getInteger("aif.captureLimit", 8)));
    private static final String RUN = Long.toUnsignedString(System.currentTimeMillis(), 36);
    private static final Set<String> CAPTURED = new HashSet<>();
    private static final Map<String, Group> GROUPS = new LinkedHashMap<>();
    private static boolean inspected;
    private static int lastAttempt = -1;
    private static int nextShot;

    private final Constructor<?> newRig;
    private final Method resolve;
    private final Field fields;
    private int fighters,
            models,
            moves,
            validClips,
            bound,
            requested,
            missing,
            aliases,
            empty,
            errors;

    private ModelProbe() throws ReflectiveOperationException {
        var rig = Class.forName(CombatPose.class.getName() + "$Rig");
        newRig = rig.getDeclaredConstructor(Object.class);
        resolve = rig.getDeclaredMethod("resolve", Move.class);
        fields = rig.getDeclaredField("fields");
        newRig.setAccessible(true);
        resolve.setAccessible(true);
        fields.setAccessible(true);
    }

    private static String charging = "";
    private static int chargeTime;

    // Opt-in, dedicated offline test account only. A server-side useItem call on its own
    // is cancelled immediately by a client whose use key is not held.
    private static void chargeWeapon() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.getScoreboardName().equals("AifTester")) return;
        String id = PoiseWeapon.id(mc.player.getMainHandItem());
        int threshold =
                switch (id) {
                    case "cataclysm:the_immolator" -> 45;
                    case "cataclysm:the_annihilator" -> 40;
                    case "cataclysm:the_incinerator" -> 60;
                    default -> -1;
                };
        if (Math.abs(mc.player.getX() + 5.5) > .8
                || Math.abs(mc.player.getZ() - .5) > .8
                || Math.abs(mc.player.getY() - 85) > .1
                || mc.screen != null) threshold = -1;
        if (threshold < 0) {
            if (!charging.isEmpty()) mc.options.keyUse.setDown(false);
            charging = "";
            return;
        }
        if (!charging.equals(id)) {
            charging = id;
            chargeTime = 0;
        }
        chargeTime++;
        mc.options.keyUse.setDown(chargeTime >= 17 && chargeTime < 17 + threshold + 6);
    }

    static void tick() {
        if (Boolean.getBoolean("aif.poiseTest")) {
            chargeWeapon();
            CatStudioKeys.tick();
        }
        if (inspected) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.tickCount < 80) return;
        inspected = true;
        try {
            var probe = new ModelProbe();
            Fighters.installed(probe::inspect);
            Fighters.LOG.info(
                    "[AIF_MODELS] summary fighters={} models={} moves={} validClips={} "
                            + "bound={} requested={} missing={} aliases={} empty={} errors={}",
                    probe.fighters,
                    probe.models,
                    probe.moves,
                    probe.validClips,
                    probe.bound,
                    probe.requested,
                    probe.missing,
                    probe.aliases,
                    probe.empty,
                    probe.errors);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            Fighters.LOG.error("[AIF_MODELS] initialization failed", ex);
        }
    }

    private void inspect(EntityType<? extends LivingEntity> type, Spec spec) {
        fighters++;
        var mc = Minecraft.getInstance();
        Object rig = null;
        String modelName = "<unavailable>";
        try {
            // Construct a client replica solely to resolve the renderer. Never join or tick it.
            var entity = type.create(mc.level);
            if (entity == null) throw new IllegalStateException("Entity factory returned null");
            var renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof LivingEntityRenderer<?, ?> living)) {
                throw new IllegalStateException("Not a LivingEntityRenderer: " + renderer);
            }
            Object model = living.getModel();
            modelName = model.getClass().getSimpleName();
            rig = newRig.newInstance(model);
            models++;
            Fighters.LOG.info(
                    "[AIF_MODELS] {} renderer={} model={} mode={} moves={}",
                    spec.key(),
                    renderer.getClass().getSimpleName(),
                    modelName,
                    spec.mode,
                    spec.attacks().size());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            errors++;
            Fighters.LOG.warn("[AIF_MODELS] {} could not resolve model", spec.key(), ex);
        }
        for (Move move : spec.attacks()) {
            moves++;
            String key = spec.key() + "/" + move.name;
            try {
                var animation = move.clip.get();
                var clip = animation.getAnimationClip();
                var root = clip.getJointTransform("Root");
                float time = clip.getClipTime();
                float expected = move.duration() * 0.05F;
                boolean valid =
                        animation instanceof BattleClips.Choreography action
                                && action.move() == move
                                && Float.isFinite(time)
                                && time > 0
                                && Math.abs(time - expected) < 1.0e-4F
                                && root != null
                                && root.getKeyframes().length >= 3;
                if (move.warning)
                    valid &=
                            move.prepare.get() instanceof BattleClips.Choreography cue
                                    && cue.warning()
                                    && cue.move() == move
                                    && Math.abs(move.prepare.get().getTotalTime() * 20 - 9) < .01;
                if (valid) validClips++;
                else
                    Fighters.LOG.warn(
                            "[AIF_MODELS] {} invalid clip={} expected={}", key, time, expected);
                Fighters.LOG.info("[AIF_MODELS] clip {} seconds={} valid={}", key, time, valid);
            } catch (RuntimeException | LinkageError ex) {
                errors++;
                Fighters.LOG.warn("[AIF_MODELS] {} clip unavailable", key, ex);
            }
            requested += move.bones.size();
            if (rig == null) {
                empty++;
                missing += move.bones.size();
                continue;
            }
            try {
                var matches = (List<?>) resolve.invoke(rig, move);
                bound += matches.size();
                if (matches.isEmpty()) empty++;
                if (matches.size() != move.bones.size() || matches.isEmpty()) {
                    List<String> misses = new ArrayList<>();
                    // Distinguish alternate names resolving to one joint from absent joints.
                    for (var bone : move.bones.entrySet()) {
                        Move single = new Move();
                        single.name = move.name + "/" + bone.getKey();
                        single.bones = Map.of(bone.getKey(), bone.getValue());
                        if (((List<?>) resolve.invoke(rig, single)).isEmpty())
                            misses.add(bone.getKey());
                    }
                    int duplicate = move.bones.size() - matches.size() - misses.size();
                    aliases += duplicate;
                    missing += misses.size();
                    var names =
                            new TreeSet<>(
                                    ((Map<?, ?>) fields.get(rig))
                                            .keySet().stream().map(String::valueOf).toList());
                    Fighters.LOG.warn(
                            "[AIF_MODELS] binding {} model={} bound={}/{} missing={} "
                                    + "aliases={} available={}",
                            key,
                            modelName,
                            matches.size(),
                            move.bones.size(),
                            misses,
                            duplicate,
                            names);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                errors++;
                Fighters.LOG.warn("[AIF_MODELS] {} binding failed", key, ex);
            }
        }
    }

    /** Reserve sample slots for every installed mod and both native and replacement moves. */
    private static final class Group {
        final Set<Boolean> wanted = new HashSet<>();
        int remaining;
        int taken;

        boolean accepts(boolean nativeMove) {
            return remaining > 0 && (remaining > wanted.size() || wanted.contains(nativeMove));
        }

        static Group forSpec(Spec spec) {
            if (GROUPS.isEmpty()) {
                Fighters.installed(
                        (type, s) ->
                                GROUPS.computeIfAbsent(s.namespace, k -> new Group())
                                        .wanted
                                        .add(s.bridged()));
                int index = 0;
                for (var group : GROUPS.values()) {
                    group.remaining =
                            LIMIT / GROUPS.size() + (index++ < LIMIT % GROUPS.size() ? 1 : 0);
                }
            }
            return GROUPS.get(spec.namespace);
        }
    }

    private record Shot(Spec spec, Move move, float elapsed, double score) {}

    private static void poiseCapture() {
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || mc.level == null
                || mc.screen != null
                || !mc.player.getScoreboardName().startsWith("Aif")) return;
        if (mc.player.tickCount < 40) return;
        var actor =
                mc.level.players().stream()
                        .filter(p -> p.getScoreboardName().equals("AifTester"))
                        .findFirst()
                        .orElse(null);
        if (actor == null) return;
        if (actor == mc.player)
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        var patch =
                EpicFightCapabilities.getEntityPatch(
                        actor,
                        yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch.class);
        if (patch == null) return;
        if (Boolean.getBoolean("aif.redSaber") || Boolean.getBoolean("aif.trailTest")) {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.Husk mob
                        && mob.distanceToSqr(mc.player) < 58
                        && mob.getMaxHealth() >= 300
                        && mob.tickCount >= 28
                        && mob.tickCount < 90) {
                    if (Boolean.getBoolean("aif.trailTest")
                            && mob.tickCount > 52
                            && mob.getMaxHealth() != 470
                            && mob.getMaxHealth() != 478) return;
                    String key = "saber-" + mob.getId() + "-" + mob.tickCount;
                    if (CAPTURED.add(key))
                        Screenshot.grab(
                                mc.gameDirectory,
                                RUN + "-" + key + ".png",
                                mc.getMainRenderTarget(),
                                msg -> {});
                    return;
                }
            }
            return;
        }
        String name = null;
        var playback = patch.getAnimator().getPlayerFor(null);
        if (playback != null && playback.getRealAnimation() != null) {
            var key = playback.getRealAnimation().registryName();
            if (key != null
                    && key.getNamespace().equals("aif")
                    && key.getPath().startsWith("execution/")) {
                var kind = key.getPath().substring(10);
                int frame = Math.round(20 * playback.getElapsedTime());
                int contact = ExecutionMotions.hitTick(kind);
                if (Boolean.getBoolean("aif.poiseFilm")
                        && actor != mc.player
                        && (!kind.equals("sword") || actor.getYRot() < -10)
                        && frame >= 0
                        && frame <= ExecutionMotions.duration(kind)) {
                    String frameName =
                            "film-"
                                    + kind
                                    + "-"
                                    + String.format(java.util.Locale.ROOT, "%03d", frame);
                    if (CAPTURED.add(frameName))
                        Screenshot.grab(
                                mc.gameDirectory,
                                RUN + "-" + frameName + ".png",
                                mc.getMainRenderTarget(),
                                msg -> {});
                }
                if (frame >= contact + 1 && frame <= contact + 3) name = kind + "-contact";
                else if (frame >= contact / 2 && frame < contact - 3) name = kind + "-windup";
            }
        }
        if (name == null)
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.Husk mob
                        && mob.distanceToSqr(mc.player) < 48
                        && mob.getMaxHealth() > 250
                        && mob.tickCount > 12
                        && mob.tickCount < 100) {
                    name = "husk-" + (mob.tickCount / 9);
                    break;
                }
            }
        if (name == null || !CAPTURED.add(name)) return;
        Screenshot.grab(
                mc.gameDirectory,
                "poise-" + RUN + "-" + name + ".png",
                mc.getMainRenderTarget(),
                result -> Fighters.LOG.info("[AIF_CAPTURE] {}", result.getString()));
    }

    static void capture(Camera camera, Frustum frustum) {
        if (Boolean.getBoolean("aif.poiseTest")) poiseCapture();
        if (!CAPTURE || CAPTURED.size() >= LIMIT) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null || mc.isPaused()) return;
        int tick = mc.player.tickCount;
        if (tick == lastAttempt || tick < nextShot) return;
        lastAttempt = tick;
        Shot best = null;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity actor)
                    || !actor.isAlive()
                    || !Fighters.managed(actor.getType())
                    || actor.isInvisibleTo(mc.player)
                    || !frustum.isVisible(actor.getBoundingBox())) continue;
            var patch = EpicFightCapabilities.getEntityPatch(actor, FightMob.class);
            if (patch == null
                    || patch.getAnimator() == null
                    || patch.isStunned()
                    || CAPTURED.contains(patch.fighterId())) continue;
            Group group = Group.forSpec(patch.spec);
            if (group == null || !group.accepts(patch.spec.bridged())) continue;
            var player = patch.getAnimator().getPlayerFor(null);
            if (player == null
                    || player.isEmpty()
                    || player.getAnimation().get().isLinkAnimation()
                    || !(player.getRealAnimation().get()
                            instanceof BattleClips.Choreography action)) continue;
            var move = action.move();
            float elapsed = player.getElapsedTime() * 20;
            float start = group.taken % 2 == 0 ? move.windup * .74F : move.windup;
            if (elapsed < start || elapsed > move.windup + move.active + 1) continue;
            Vec3 center = actor.getBoundingBox().getCenter();
            Vec3 offset = center.subtract(camera.getPosition());
            double distance = offset.length();
            if (distance < 1 || distance > Math.max(9, actor.getBbHeight() * 8)) continue;
            double focus = offset.normalize().dot(new Vec3(camera.getLookVector()));
            if (focus < .86
                    || mc.level
                                    .clip(
                                            new ClipContext(
                                                    camera.getPosition(),
                                                    center,
                                                    ClipContext.Block.COLLIDER,
                                                    ClipContext.Fluid.NONE,
                                                    mc.player))
                                    .getType()
                            != HitResult.Type.MISS) continue;
            double score =
                    4 * focus + actor.getBbHeight() / distance + (patch.spec.bridged() ? .4 : 0);
            if (best == null || score > best.score)
                best = new Shot(patch.spec, move, elapsed, score);
        }
        if (best == null) return;
        Group group = GROUPS.get(best.spec.namespace);
        group.remaining--;
        group.taken++;
        group.wanted.remove(best.spec.bridged());
        CAPTURED.add(best.spec.key());
        nextShot = tick + 7;
        String file =
                ("aif-"
                                        + RUN
                                        + "-"
                                        + CAPTURED.size()
                                        + "-"
                                        + best.spec.key()
                                        + "-"
                                        + best.move.name)
                                .replaceAll("[^a-zA-Z0-9_-]", "_")
                        + ".png";
        Fighters.LOG.info("[AIF_CAPTURE] {} tick={}/{}", file, best.elapsed, best.move.duration());
        // Only the game framebuffer after the world pass. No desktop pixels, chat or UI.
        Screenshot.grab(
                mc.gameDirectory,
                file,
                mc.getMainRenderTarget(),
                result -> Fighters.LOG.info("[AIF_CAPTURE] {}", result.getString()));
    }
}
