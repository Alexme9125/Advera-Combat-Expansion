package com.advera.aif;

import com.advera.aif.Fighters.Move;
import com.advera.aif.Fighters.Spec;
import java.util.ArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import yesman.epicfight.api.animation.AnimationClip;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.JointTransform;
import yesman.epicfight.api.animation.Keyframe;
import yesman.epicfight.api.animation.TransformSheet;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.DynamicAnimation;
import yesman.epicfight.api.animation.types.EntityState;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Animation clips are built on both sides from the same attack description. Native timed attacks
 * are strictly observational. Only Strike may initiate a hit.
 */
public final class BattleClips {
    public interface Choreography {
        Move move();

        default boolean warning() {
            return false;
        }
    }

    private static JointTransform rotation(Move m, float scale) {
        JointTransform transform = JointTransform.empty();
        float rad = (float) (Math.PI / 180) * scale;
        transform.rotation().rotationYXZ(m.yaw * rad, m.pitch * rad, m.roll * rad);
        return transform;
    }

    static AnimationClip bake(Move m) {
        return bake(m, false);
    }

    private static AnimationClip bake(Move m, boolean warning) {
        AnimationClip clip = new AnimationClip();
        int duration = warning ? 9 : m.duration();
        clip.setClipTime(duration * .05f);
        var frames = new ArrayList<Keyframe>(duration + 1);
        for (int tick = 0; tick <= duration; tick++) {
            var pose =
                    warning
                            ? MobMotion.warning(m.style, tick)
                            : MobMotion.sample(m.style, m.windup, duration, m.repeats, tick);
            frames.add(new Keyframe(tick * .05f, rotation(m, pose.core().turn())));
        }
        clip.addJointTransform("Root", new TransformSheet(frames));
        clip.setBaked();
        return clip;
    }

    /**
     * A cue for a multi-part mob's own attack. Never locks, moves or hits the mob a second time.
     */
    static final class Echo extends StaticAnimation implements Choreography {
        private final Move move;
        private final boolean warning;

        Echo(AnimationAccessor<Echo> a, Spec spec, Move move, boolean warning) {
            super(.05f, false, a, spec.armature());
            this.move = move;
            this.warning = warning;
            stateSpectrumBlueprint
                    .newTimePair(0, (warning ? 9 : move.duration()) * .05f)
                    .addState(EntityState.UPDATE_LIVING_MOTION, false);
        }

        @Override
        public boolean warning() {
            return warning;
        }

        @Override
        public boolean isMainFrameAnimation() {
            return true;
        }

        @Override
        public Move move() {
            return move;
        }

        @Override
        public void loadAnimation() {
            animationClip = bake(move, warning);
        }
    }

    static final class Strike extends AttackAnimation implements Choreography {
        private final Move move;

        Strike(AnimationAccessor<Strike> a, Spec spec, Move move) {
            super(
                    .05f,
                    move.windup * .035f,
                    move.windup * .05f - .00001f,
                    (move.windup + move.active) * .05f,
                    move.duration() * .05f,
                    null,
                    spec.armature().get().rootJoint,
                    a,
                    spec.armature());
            this.move = move;
        }

        @Override
        public Move move() {
            return move;
        }

        @Override
        public void loadAnimation() {
            animationClip = bake(move);
        }

        // NeoForge's default player speed correction also applies to monsters. Both editions
        // must use the authored seconds so a long wind-up never speeds itself up.
        @Override
        public float getPlaySpeed(LivingEntityPatch<?> patch, DynamicAnimation animation) {
            return 1;
        }

        // Grounded steps go through actual entity collision. No prediction on the client.
        @Override
        protected void move(
                LivingEntityPatch<?> patch, AssetAccessor<? extends DynamicAnimation> animation) {
            if (patch.isLogicalClient()
                    || !(patch instanceof FightMob fighter)
                    || animation.get().isLinkAnimation()) return;
            var player = fighter.getAnimator().getPlayerFor(getAccessor());
            if (player != null)
                fighter.step(move, player.getPrevElapsedTime() * 20, player.getElapsedTime() * 20);
        }

        @Override
        protected void hurtCollidingEntities(
                LivingEntityPatch<?> entity,
                float before,
                float now,
                EntityState oldState,
                EntityState state,
                Phase phase) {
            if (!(entity instanceof FightMob patch)
                    || patch.resolved
                    || patch.strikeMove != move
                    || now * 20 + .001f < move.windup) return;
            // One contact test. A target that dodged cannot be caught again during recovery.
            patch.resolved = true;
            var mob = patch.getOriginal();
            LivingEntity target = patch.getTarget();
            if (!mob.isAlive()
                    || mob.isNoAi()
                    || PoiseCombat.held(mob)
                    || target == null
                    || !mob.canAttack(target)
                    || target != patch.committed
                    || !target.isAlive()
                    || target.isSpectator()
                    || target instanceof Player p && p.isCreative()
                    || !mob.hasLineOfSight(target)
                    || !patch.inRange(target, true)) return;
            if (patch.spec.ranged()) {
                if (mob instanceof RangedAttackMob archer) {
                    archer.performRangedAttack(
                            target,
                            Math.max(
                                    .1f,
                                    Math.min(
                                            1, mob.distanceTo(target) / (float) patch.spec.reach)));
                }
                return;
            }
            var source = getEpicFightDamageSource(patch, target, phase);
            var result = patch.attack(source, target, InteractionHand.MAIN_HAND);
            patch.getCurrentlyAttackTriedEntities().add(target);
            if (result.resultType.shouldCount())
                patch.getCurrentlyActuallyHitEntities().add(target);
            if (result.resultType.dealtDamage()) {
                var hit = getHitSound(patch, phase);
                if (hit != null)
                    mob.level()
                            .playSound(
                                    null, target.blockPosition(), hit, mob.getSoundSource(), 1, 1);
                spawnHitParticle((ServerLevel) mob.level(), patch, target, phase);
            }
        }
    }
}
