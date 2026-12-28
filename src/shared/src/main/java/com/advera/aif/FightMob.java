package com.advera.aif;

import com.advera.aif.Fighters.Move;
import com.advera.aif.Fighters.Spec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.Animator;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;
import yesman.epicfight.world.damagesource.StunType;
import yesman.epicfight.world.entity.ai.goal.AnimatedAttackGoal;
import yesman.epicfight.world.entity.ai.goal.CombatBehaviors;

/** Owns one mob's state. No changes to target selection, factions, loot or damage values. */
public final class FightMob extends PlatformMob {
    final Spec spec;
    LivingEntity committed;
    boolean resolved;
    Move strikeMove;
    private int nextStrike, faceUntil, repetitions;
    private float strikeYaw;
    private Vec3 strikeOrigin;
    private NativeWarning warning;
    private int nativeUntil, cueAfter;
    private Move nativeMove;
    private NativeSignals signals;
    private boolean activeGoal;

    FightMob(Mob mob, Spec spec) {
        super(mob);
        this.spec = spec;
    }

    public String mode() {
        return spec.mode;
    }

    /** The named rig used for local reaction poses. */
    public String rigName() {
        return spec.rig;
    }

    public boolean hasCombatGoal() {
        return activeGoal;
    }

    public String fighterId() {
        return spec.key();
    }

    @Override
    public boolean overrideRender() {
        return false;
    }

    @Override
    protected void initAI() {
        // The default MobPatch also deletes ranged and special goals. Remove only the
        // selected attack. Never add another source of damage when a mod changes its AI.
        if (spec.bridged()) {
            activeGoal = NativeAttackGoal.install(this);
            return;
        }
        List<WrappedGoal> replace = new ArrayList<>();
        int priority = Integer.MAX_VALUE;
        for (WrappedGoal wrapped : original.goalSelector.getAvailableGoals()) {
            Goal goal = wrapped.getGoal();
            if (goal instanceof AttackGoal) {
                activeGoal = true;
                return;
            }
            boolean matches =
                    spec.goals != null && spec.goals.length > 0
                            ? Arrays.asList(spec.goals).contains(goal.getClass().getSimpleName())
                            : spec.ranged()
                                    ? goal instanceof RangedAttackGoal
                                    : goal instanceof MeleeAttackGoal;
            if (matches) {
                replace.add(wrapped);
                priority = Math.min(priority, wrapped.getPriority());
            }
        }
        if (replace.isEmpty() || (spec.ranged() && !(original instanceof RangedAttackMob))) {
            if (Boolean.getBoolean("aif.audit"))
                Fighters.LOG.warn(
                        "[aif] no matching attack goal for {} {}",
                        spec.key(),
                        original.goalSelector.getAvailableGoals().stream()
                                .map(g -> g.getGoal().getClass().getSimpleName())
                                .toList());
            return;
        }
        AttackGoal goal = new AttackGoal(this);
        replace.forEach(w -> original.goalSelector.removeGoal(w.getGoal()));
        original.goalSelector.addGoal(priority, goal);
        activeGoal = true;
    }

    @Override
    public void initAnimator(Animator animator) {
        super.initAnimator(animator);
        switch (spec.rig) {
            case "spider" ->
                    locomotion(
                            animator,
                            Animations.SPIDER_IDLE,
                            Animations.SPIDER_CRAWL,
                            Animations.SPIDER_DEATH);
            case "golem" ->
                    locomotion(
                            animator,
                            Animations.GOLEM_IDLE,
                            Animations.GOLEM_WALK,
                            Animations.GOLEM_DEATH);
            case "hoglin" ->
                    locomotion(
                            animator,
                            Animations.HOGLIN_IDLE,
                            Animations.HOGLIN_WALK,
                            Animations.HOGLIN_DEATH);
            case "ravager" ->
                    locomotion(
                            animator,
                            Animations.RAVAGER_IDLE,
                            Animations.RAVAGER_WALK,
                            Animations.RAVAGER_DEATH);
            case "vex" ->
                    locomotion(
                            animator,
                            Animations.VEX_IDLE,
                            Animations.VEX_IDLE,
                            Animations.VEX_DEATH);
            default ->
                    locomotion(
                            animator,
                            Animations.BIPED_IDLE,
                            Animations.BIPED_WALK,
                            Animations.BIPED_DEATH);
        }
    }

    private static void locomotion(
            Animator animator,
            AnimationAccessor<? extends StaticAnimation> idle,
            AnimationAccessor<? extends StaticAnimation> walk,
            AnimationAccessor<? extends StaticAnimation> death) {
        animator.addLivingAnimation(LivingMotions.IDLE, idle);
        animator.addLivingAnimation(LivingMotions.WALK, walk);
        animator.addLivingAnimation(LivingMotions.CHASE, walk);
        animator.addLivingAnimation(LivingMotions.DEATH, death);
    }

    @Override
    public void updateMotion(boolean considerInaction) {
        commonAggressiveMobUpdateMotion(considerInaction);
    }

    @Override
    public AnimationAccessor<? extends StaticAnimation> getHitAnimation(StunType stun) {
        if (stun == StunType.NONE) return null;
        return switch (spec.rig) {
            case "spider" -> Animations.SPIDER_HIT;
            case "vex" -> Animations.VEX_HIT;
            case "biped" ->
                    stun == StunType.LONG
                                    || stun == StunType.KNOCKDOWN
                                    || stun == StunType.NEUTRALIZE
                            ? Animations.BIPED_HIT_LONG
                            : Animations.BIPED_HIT_SHORT;
            default -> Recoil.forRig(spec.rig);
        };
    }

    private boolean ready() {
        LivingEntity target = getTarget();
        return target != null
                && !PoiseCombat.held(original)
                && original.tickCount >= nextStrike
                && !original.isUsingItem()
                && !original.isNoAi()
                && original.hasLineOfSight(target)
                && inRange(target, false);
    }

    boolean inRange(LivingEntity target, boolean contact) {
        Vec3 d = target.position().subtract(original.position());
        double radius = spec.reach + target.getBbWidth() * .5;
        if (spec.ranged()) return d.lengthSqr() <= radius * radius;
        if (d.horizontalDistanceSqr() > radius * radius
                || target.getY() > original.getY() + original.getBbHeight() + .4
                || target.getY() + target.getBbHeight() < original.getY() - .4) return false;
        if (!spec.bridged()) {
            return contact
                    ? strikeMove != null
                            && strikeOrigin != null
                            && covers(
                                    strikeMove,
                                    target.position().subtract(strikeOrigin),
                                    target,
                                    strikeYaw)
                            && covers(strikeMove, d, target, strikeYaw)
                    : select(target) != null;
        }
        double distance = d.horizontalDistance();
        if (distance < .15) return true;
        double rad = Math.toRadians(original.getYRot());
        double dot = (d.z * Math.cos(rad) - d.x * Math.sin(rad)) / distance;
        // Small enemies must still be able to hit a target they overlap.
        if (distance < (original.getBbWidth() + target.getBbWidth()) * .45) return dot > -.35;
        return dot >= (contact ? .32 : .60);
    }

    private boolean covers(Move move, Vec3 delta, LivingEntity target, float yaw) {
        double rad = Math.toRadians(yaw);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        return move.style.covers(
                spec.reach,
                target.getBbWidth() * .5,
                delta.z * cos - delta.x * sin,
                delta.x * cos + delta.z * sin);
    }

    private Move select(LivingEntity target) {
        if (spec.ranged()) return spec.moves.get(0);
        Vec3 delta = target.position().subtract(original.position());
        float yaw = original.getYRot();
        double distance = delta.horizontalDistance();
        // Server-player movement may arrive as position updates instead of horizontal velocity.
        double vx = target.getX() - target.xOld, vz = target.getZ() - target.zOld;
        if (vx * vx + vz * vz < .0001) {
            vx = target.getDeltaMovement().x;
            vz = target.getDeltaMovement().z;
        }
        double side = (vx * delta.z - vz * delta.x) / Math.max(.1, distance);
        double rad = Math.toRadians(yaw), sin = Math.sin(rad), cos = Math.cos(rad);
        Move first = spec.moves.get(0), other = spec.alternative();
        int selected =
                MobMotion.select(
                        first.style,
                        other.style,
                        spec.reach,
                        target.getBbWidth() * .5,
                        delta.z * cos - delta.x * sin,
                        delta.x * cos + delta.z * sin,
                        side,
                        strikeMove == first ? 0 : 1,
                        repetitions);
        return selected < 0 ? null : selected == 0 ? first : other;
    }

    private void strike() {
        LivingEntity target = getTarget();
        if (target == null) return;
        Move move = select(target);
        if (move == null) return;
        repetitions = strikeMove == move ? Math.min(2, repetitions + 1) : 1;
        strikeMove = move;
        strikeYaw = original.getYRot();
        strikeOrigin = original.position();
        faceUntil = spec.ranged() ? 0 : original.tickCount + move.windup + move.active + 1;
        committed = target;
        resolved = false;
        nextStrike = original.tickCount + Math.max(spec.cooldown, move.duration());
        playAnimationSynchronized(move.clip, 0);
        trace(move);
    }

    void step(Move move, float before, float now) {
        if (move != strikeMove
                || resolved
                || spec.ranged()
                || !original.onGround()
                || original.isPassenger()
                || original.isVehicle()
                || original.isInWater()
                || original.isNoAi()
                || !original.isAlive()
                || isStunned()
                || PoiseCombat.held(original)
                || committed == null
                || committed != getTarget()
                || !committed.isAlive()
                || !original.hasLineOfSight(committed)) return;
        double amount =
                move.lunge
                        * (MobMotion.step(move.style, move.windup, now)
                                - MobMotion.step(move.style, move.windup, before));
        if (amount <= 0) return;
        double rad = Math.toRadians(strikeYaw);
        Vec3 stride = new Vec3(-Math.sin(rad) * amount, 0, Math.cos(rad) * amount);
        var box = original.getBoundingBox().move(stride);
        var level = original.level();
        if (box.inflate(.04).intersects(committed.getBoundingBox())
                || !level.noCollision(original, box)
                || level.noCollision(original, box.deflate(.04, 0, .04).move(0, -.12, 0))) return;
        original.move(MoverType.SELF, stride);
    }

    private void trace(Move move) {
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[aif] play {} {} tick {}", spec.key(), move.name, original.tickCount);
    }

    private NativeSignals signals() {
        if (signals == null) signals = NativeSignals.of(original.getClass(), spec);
        return signals;
    }

    @Override
    void observe() {
        if (PoiseCombat.held(original)
                || !spec.bridged()
                || !original.isAlive()
                || original.isNoAi()) return;
        Move move = signals().poll(original, spec);
        if (move != null) echo(move, false);
        else if (!isStunned() && original.tickCount >= nativeUntil) {
            if (warning == null) warning = NativeWarning.forSpec(spec);
            Move cue = warning.poll(original);
            if (cue != null) playAnimationSynchronized(cue.prepare, 0);
        }
    }

    static void projectile(Entity entity) {
        if (entity instanceof Projectile projectile
                && projectile.getOwner() instanceof Mob mob
                && Fighters.managed(mob.getType())) {
            FightMob patch = EpicFightCapabilities.getEntityPatch(mob, FightMob.class);
            if (patch == null || !patch.spec.bridged()) return;
            for (Move move : patch.spec.moves) {
                if (move.projectile
                        || "projectile".equals(patch.spec.signal) && move.secondary == null) {
                    patch.echo(move, true);
                    return;
                }
            }
        }
    }

    private void echo(Move move, boolean atImpact) {
        int tick = original.tickCount;
        boolean primary =
                nativeMove != null && nativeMove.secondary != null && move.secondary == null;
        boolean newShot = move.projectile && nativeMove != move;
        if (isStunned() || (tick < cueAfter && !primary && !newShot)) return;
        cueAfter =
                tick
                        + ("contact".equals(spec.signal)
                                ? Math.max(move.duration(), spec.cooldown)
                                : Math.max(2, move.active));
        // The native animator was already running when its signal reached this post-tick hook.
        // Include the one-tick link into the Echo so its release follows the native contact.
        int skip = atImpact ? move.windup : signals().offset(move);
        nativeUntil = tick + move.duration() - skip + 1;
        nativeMove = move;
        playAnimationSynchronized(move.clip, -skip * .05f);
        trace(move);
    }

    static boolean interrupt(net.minecraft.world.damagesource.DamageSource source) {
        if (!source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK)
                || !(source.getDirectEntity() instanceof Mob mob)
                || source.getEntity() != mob
                || mob.level().isClientSide()
                || !Fighters.managed(mob.getType())) return false;
        var patch = EpicFightCapabilities.getEntityPatch(mob, FightMob.class);
        return patch != null && patch.spec.bridged() && patch.isStunned();
    }

    @Override
    public EpicFightDamageSource getEpicFightDamageSource() {
        var source = super.getEpicFightDamageSource();
        if (source != null || !spec.bridged() || isLogicalClient()) return source;
        // DamageSources.mobAttack is the authoritative emission point for native melee.
        // Never call hurt() from this hook, and do not convert magic or projectile damage.
        if (original.tickCount >= cueAfter) {
            if ("contact".equals(spec.signal)
                    || "swing".equals(spec.signal)
                            && original.swinging
                            && original.tickCount >= nativeUntil) {
                echo(spec.moves.get(0), true);
            } else if ("getAnimationTick".equals(spec.signal)) {
                Move immediate = signals().poll(original, spec, true);
                if (immediate != null) echo(immediate, true);
            }
        }
        if (nativeMove != null && original.tickCount < nativeUntil && !isStunned())
            return getDamageSource(nativeMove.clip, InteractionHand.MAIN_HAND)
                    .setBaseImpact(spec.impact)
                    .setInitialPosition(original.position());
        return source;
    }

    private static final class AttackGoal extends AnimatedAttackGoal<FightMob> {
        private final FightMob fighter;
        private final Mob mob;
        private final boolean ownsNavigation;
        private int nextPath;

        AttackGoal(FightMob f) {
            super(
                    f,
                    CombatBehaviors.<FightMob>builder()
                            .newBehaviorSeries(
                                    CombatBehaviors.BehaviorSeries.<FightMob>builder()
                                            .weight(1)
                                            .cooldown(0)
                                            .canBeInterrupted(false)
                                            .looping(false)
                                            .nextBehavior(
                                                    CombatBehaviors.Behavior.<FightMob>builder()
                                                            .custom(FightMob::ready)
                                                            .behavior(FightMob::strike)))
                            .build(f));
            fighter = f;
            mob = f.original;
            ownsNavigation = f.spec.speed > 0 && !f.spec.id.equals("wraith");
            setFlags(ownsNavigation ? EnumSet.of(Flag.MOVE, Flag.LOOK) : EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public boolean canUse() {
            return super.canUse() && mob.canAttack(mob.getTarget()) && !mob.isNoAi();
        }

        @Override
        public void start() {
            mob.setAggressive(true);
            nextPath = 0;
        }

        @Override
        public void stop() {
            fighter.committed = null;
            fighter.resolved = true;
            fighter.faceUntil = 0;
            if (ownsNavigation) mob.getNavigation().stop();
            mob.setAggressive(false);
        }

        @Override
        public void tick() {
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            var state = fighter.getEntityState();
            if (mob.tickCount < fighter.faceUntil && !fighter.isStunned()) {
                mob.setYRot(fighter.strikeYaw);
                mob.setYBodyRot(fighter.strikeYaw);
                mob.setYHeadRot(fighter.strikeYaw);
            } else if (!state.turningLocked()) {
                mob.getLookControl().setLookAt(target, 35, 35);
                float desired =
                        (float)
                                        Math.toDegrees(
                                                Math.atan2(
                                                        target.getZ() - mob.getZ(),
                                                        target.getX() - mob.getX()))
                                - 90;
                mob.setYRot(Mth.approachDegrees(mob.getYRot(), desired, 32));
                mob.setYBodyRot(mob.getYRot());
            }
            if (ownsNavigation) {
                double threshold = fighter.spec.reach * (fighter.spec.ranged() ? .80 : .82);
                if (state.movementLocked()
                        || (mob.distanceToSqr(target) <= threshold * threshold
                                && mob.hasLineOfSight(target))) {
                    mob.getNavigation().stop();
                    nextPath = 0;
                } else if (mob.tickCount >= nextPath) {
                    mob.getNavigation().moveTo(target, fighter.spec.speed);
                    nextPath = mob.tickCount + 6;
                }
            }
            super.tick();
        }
    }
}
