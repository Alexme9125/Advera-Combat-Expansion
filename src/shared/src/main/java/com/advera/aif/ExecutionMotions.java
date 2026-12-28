package com.advera.aif;

import com.advera.aif.client.ExecutionMotionAim;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import yesman.epicfight.api.animation.AnimationClip;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationBuilder;
import yesman.epicfight.api.animation.JointTransform;
import yesman.epicfight.api.animation.Keyframe;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.animation.TransformSheet;
import yesman.epicfight.api.animation.property.AnimationProperty.ActionAnimationProperty;
import yesman.epicfight.api.animation.types.ActionAnimation;
import yesman.epicfight.api.animation.types.DynamicAnimation;
import yesman.epicfight.api.animation.types.EntityState;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.gameasset.Armatures;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Epic Fight presentation of an execution. Damage belongs entirely to the server encounter. */
public final class ExecutionMotions {
    private static final Map<String, AnimationAccessor<Motion>> CLIPS = new LinkedHashMap<>();

    private ExecutionMotions() {}

    /** Register in fixed order, even when a weapon's owning mod isn't installed. */
    public static void register(AnimationBuilder builder) {
        for (var move : ExecutionChoreography.ALL) {
            CLIPS.put(
                    move.name(),
                    builder.<Motion>nextAccessor(
                            "execution/" + move.name(), accessor -> new Motion(accessor, move)));
        }
        // Register all colors and both leading hands in a stable order on both peers.
        for (String id : ExecutionChoreography.HAND_VARIANTS.keySet().stream().sorted().toList()) {
            CLIPS.put(
                    id,
                    builder.<Motion>nextAccessor(
                            "execution/" + id, accessor -> new Motion(accessor, moveFor(id))));
        }
    }

    private static ExecutionChoreography.Move moveFor(String kind) {
        var alternate = ExecutionChoreography.HAND_VARIANTS.get(kind);
        return alternate != null ? alternate : ExecutionChoreography.find(kind);
    }

    /**
     * Registered animation used for all the move's actual contacts in Epic Fight's damage source.
     */
    public static AnimationAccessor<? extends StaticAnimation> clip(String kind) {
        return CLIPS.get(kind);
    }

    /** Total game ticks, including recovery. */
    public static int duration(String kind) {
        return moveFor(kind).duration();
    }

    /** Game tick on which the committed strike connects. */
    public static int hitTick(String kind) {
        return moveFor(kind).hitTick();
    }

    /** Start the authored in-place performance on the server, attacker and tracking clients. */
    public static boolean play(ServerPlayer player, String kind) {
        var clip = clip(kind);
        var patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (clip == null || patch == null || patch.getAnimator() == null) return false;
        // Use EF's normal base-layer handoff. Instant playback leaves the previous weapon's
        // composite grip on top, pinning the arms even though the hips are already moving.
        // The three rapid saber cuts need the whole transition tick. Skipping it puts
        // the tip past the target before the damage and the recoil reach observers.
        patch.playAnimationSynchronized(
                clip, moveFor(kind).quantum() || kind.startsWith("dual_") ? 0 : -.05f);
        return true;
    }

    /** Whether this player is still performing one of our executions. */
    public static boolean playing(ServerPlayer player) {
        var patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || patch.getAnimator() == null) return false;
        var current = patch.getAnimator().getPlayerFor(null);
        return current != null
                && !current.isEnd()
                && current.getRealAnimation().get() instanceof Motion;
    }

    /** Expose the red thrust's visual length to the held mesh and its separate luminous rim. */
    public static float extension(LivingEntityPatch<?> patch, InteractionHand hand, float partial) {
        if (patch == null || patch.getAnimator() == null) return 1;
        var playing = patch.getAnimator().getPlayerFor(null);
        if (playing == null
                || playing.getRealAnimation() == null
                || !(playing.getRealAnimation().get() instanceof Motion motion)
                || !motion.move.name().equals("energy_red")
                || motion.move.leftLead() != (hand != patch.getPrimaryHand())) return 1;
        float t =
                playing.getPrevElapsedTime()
                        + (playing.getElapsedTime() - playing.getPrevElapsedTime()) * partial;
        return ExecutionChoreography.extension(20 * t);
    }

    /** Positive values select an execution cut. Zero keeps ordinary swings, -1 hides the trail. */
    public static int saberCut(LivingEntityPatch<?> patch, InteractionHand hand) {
        if (patch == null || patch.getAnimator() == null) return 0;
        var playing = patch.getAnimator().getPlayerFor(null);
        if (playing == null
                || playing.getRealAnimation() == null
                || !(playing.getRealAnimation().get() instanceof Motion motion)) return 0;
        var move = motion.move;
        float tick = playing.getElapsedTime() * 20;
        if (move.name().equals("energy")) return tick >= 15.5f && tick <= 25 ? 0 : -1;
        if (!move.quantum()) return -1;
        int killed = ExecutionMotionAim.earlyKill(patch, move.name());
        return move.saberCut(tick, hand != patch.getPrimaryHand(), killed);
    }

    /** Cancel only this performance. Never interrupt a replacement animation from another mod. */
    public static void stop(ServerPlayer player) {
        var patch = EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
        if (patch == null || patch.getAnimator() == null) return;
        var current = patch.getAnimator().getPlayerFor(null);
        if (current == null
                || current.isEnd()
                || !(current.getRealAnimation().get() instanceof Motion)) return;
        if (current.getAnimation().get().isLinkAnimation()) {
            // Stopping only the link leaves the cancelled action queued as its destination.
            patch.getAnimator().reserveAnimation(null);
            patch.playAnimationInstantly(Animations.BIPED_IDLE);
            patch.stopPlaying(Animations.BIPED_IDLE);
        } else {
            patch.stopPlaying(current.getRealAnimation());
        }
    }

    private static final class Motion extends ActionAnimation {
        private final ExecutionChoreography.Move move;
        private AnimationClip variant;

        Motion(AnimationAccessor<Motion> accessor, ExecutionChoreography.Move move) {
            super(.05f, accessor, Armatures.BIPED);
            this.move = move;
            stateSpectrumBlueprint
                    .removeState(EntityState.TURNING_LOCKED)
                    .newTimePair(0, Float.MAX_VALUE)
                    .addState(EntityState.CAN_USE_ITEM, false)
                    .addState(EntityState.CAN_SWITCH_HAND_ITEM, false);
            addProperty(ActionAnimationProperty.STOP_MOVEMENT, true);
            addProperty(ActionAnimationProperty.REMOVE_DELTA_MOVEMENT, true);
            // Separate model weight shifts from world motion, including during interpolation.
            addProperty(
                    ActionAnimationProperty.COORD,
                    new TransformSheet(
                            new Keyframe[] {
                                new Keyframe(0, JointTransform.empty()),
                                new Keyframe(move.duration() * .05f, JointTransform.empty())
                            }));
        }

        @Override
        public void loadAnimation() {
            animationClip = ExecutionRig.bake(move);
            var alternate = ExecutionChoreography.VARIANTS.get(move.name());
            if (alternate != null) variant = ExecutionRig.bake(alternate);
        }

        @Override
        public void begin(LivingEntityPatch<?> patch) {
            if (patch.isLogicalClient()) {
                ExecutionMotionAim.begin(patch);
                BossMotion.begin(patch);
            }
            super.begin(patch);
        }

        @Override
        public Pose getPoseByTime(LivingEntityPatch<?> patch, float time, float partialTicks) {
            AnimationClip selected = getAnimationClip();
            if (variant != null && variantApplies(patch)) selected = variant;
            float recovery = 0;
            if (patch.isLogicalClient()) {
                int at = ExecutionMotionAim.earlyKill(patch, move.name());
                if (at >= 0) {
                    int end =
                            ExecutionFootwork.releaseAfterKill(at, move.hitTick(), move.duration());
                    recovery = ExecutionFootwork.smooth((time * 20 - at - 1) / (end - at - 1));
                    time = Math.min(time, (at + 1) * .05f);
                }
            }
            Pose boss =
                    patch.isLogicalClient()
                            ? BossMotion.sample(
                                    patch,
                                    move,
                                    selected == variant && variant != null,
                                    time,
                                    partialTicks)
                            : null;
            Pose pose = boss == null ? selected.getPoseInTime(time) : boss;
            if (boss == null && patch.isLogicalClient())
                ExecutionMotionAim.apply(
                        patch,
                        pose,
                        move.name(),
                        time * 20,
                        move.hitTick(),
                        move.duration(),
                        partialTicks,
                        variant != null && selected == variant,
                        move.leftLead());
            if (recovery > 0) {
                var ready = selected.getPoseInTime(0);
                for (var joint : ready.getJointTransformData().entrySet()) {
                    var name = joint.getKey();
                    pose.putJointData(
                            name,
                            JointTransform.interpolate(pose.get(name), joint.getValue(), recovery));
                }
            }
            modifyPose(this, pose, patch, time, partialTicks);
            return pose;
        }

        private boolean variantApplies(LivingEntityPatch<?> patch) {
            var holder = patch.getOriginal();
            InteractionHand primary = patch.getPrimaryHand();
            if (move.name().equals("spear")) {
                // A shield should stay on the forearm instead of following the spear shaft.
                return ExecutionReach.shield(
                        primary == InteractionHand.MAIN_HAND
                                ? holder.getOffhandItem()
                                : holder.getMainHandItem());
            }
            return switch (PoiseWeapon.id(holder.getItemInHand(primary))) {
                case "mhera:chainsaw", "cataclysm:meat_shredder" -> move.name().equals("axe");
                case "mhera:drill", "mhera:diamond_drill", "mhera:iridium_drill" ->
                        move.name().equals("tool");
                default -> false;
            };
        }

        @Override
        protected void move(
                LivingEntityPatch<?> patch, AssetAccessor<? extends DynamicAnimation> animation) {
            // The locked actor stays in place, even on a ledge.
        }
    }
}
