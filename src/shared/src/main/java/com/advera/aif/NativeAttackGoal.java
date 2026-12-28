package com.advera.aif;

import java.lang.reflect.Method;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import yesman.epicfight.world.entity.ai.goal.AnimatedAttackGoal;
import yesman.epicfight.world.entity.ai.goal.CombatBehaviors;

/**
 * EF chooses when to start a melee animation. The owning mod still evaluates its hit frames and
 * side effects. In particular, never call FightMob.attack() for these delayed attacks.
 */
final class NativeAttackGoal extends AnimatedAttackGoal<FightMob> {
    private final Starter starter;
    private int nextPath;

    static boolean install(FightMob patch) {
        var spec = patch.spec;
        if (spec.nativeMelee == null || !"getAnimationTick".equals(spec.signal)) return false;
        Mob mob = patch.getOriginal();
        WrappedGoal candidate = null;
        for (WrappedGoal wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof NativeAttackGoal) return true;
            if (wrapped.getGoal() instanceof MeleeAttackGoal) {
                if (candidate != null) return false;
                candidate = wrapped;
            }
        }
        if (candidate == null || candidate.isRunning()) return false;
        MeleeAttackGoal old = (MeleeAttackGoal) candidate.getGoal();
        boolean cataclysm = "AnimationMeleeAttackGoal".equals(spec.nativeMelee);
        if (cataclysm) {
            // Nested names distinguish these tiny animation triggers from goals added by other
            // mods.
            if (!"cataclysm".equals(spec.namespace)
                    || !mob.getClass().getName().startsWith("com.github.L_Ender.cataclysm.entity.")
                    || !old.getClass()
                            .getName()
                            .equals(mob.getClass().getName() + "$AnimationMeleeAttackGoal")) {
                return false;
            }
        } else {
            if (!"doHurtTarget".equals(spec.nativeMelee)
                    || old.getClass() != MeleeAttackGoal.class
                    || !delayedAttack(mob, spec)) return false;
        }
        try {
            Starter trigger = new Starter(mob, old, cataclysm);
            // Probe the reader before mutating the selector. An absent method leaves native AI
            // intact.
            trigger.read();
            NativeAttackGoal goal = new NativeAttackGoal(patch, trigger);
            mob.goalSelector.removeGoal(old);
            mob.goalSelector.addGoal(candidate.getPriority(), goal);
            if (Boolean.getBoolean("aif.audit")) {
                Fighters.LOG.info("[aif] scheduled {} via {}", spec.key(), spec.nativeMelee);
            }
            return true;
        } catch (ReflectiveOperationException | SecurityException ex) {
            Fighters.LOG.warn("[aif] Preserving melee goal for {}", spec.key(), ex);
            return false;
        }
    }

    private static boolean delayedAttack(Mob mob, Fighters.Spec spec) {
        // Only these exact classes have a permanent vanilla goal and an animation-only
        // doHurtTarget in both upstream releases. Never run this on a subclass or different ID.
        if ("cataclysm:endermaptera".equals(spec.key())) {
            return mob.getClass()
                    .getName()
                    .equals(
                            "com.github.L_Ender.cataclysm.entity.AnimationMonster.Endermaptera_Entity");
        }
        if (!"iceandfire".equals(spec.namespace)) return false;
        String stem =
                switch (spec.id) {
                    case "troll" -> "Troll";
                    case "siren" -> "Siren";
                    case "hippogryph" -> "Hippogryph";
                    case "stymphalian_bird" -> "StymphalianBird";
                    default -> null;
                };
        if (stem == null) return false;
        String name = mob.getClass().getName();
        return name.equals("com.github.alexthe666.iceandfire.entity.Entity" + stem)
                || name.equals("com.iafenvoy.iceandfire.entity." + stem + "Entity");
    }

    private NativeAttackGoal(FightMob patch, Starter trigger) {
        super(
                patch,
                CombatBehaviors.<FightMob>builder()
                        .newBehaviorSeries(
                                CombatBehaviors.BehaviorSeries.<FightMob>builder()
                                        .weight(1)
                                        .cooldown(0)
                                        .canBeInterrupted(false)
                                        .looping(false)
                                        .nextBehavior(
                                                CombatBehaviors.Behavior.<FightMob>builder()
                                                        .custom(trigger::ready)
                                                        .behavior(trigger::begin)))
                        .build(patch));
        starter = trigger;
        setFlags(EnumSet.copyOf(trigger.original.getFlags()));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        return super.canUse() && !starter.mob.isNoAi() && starter.original.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return super.canUse() && !starter.mob.isNoAi() && starter.original.canContinueToUse();
    }

    @Override
    public void start() {
        starter.original.start();
        nextPath = 0;
    }

    @Override
    public void stop() {
        starter.original.stop();
    }

    @Override
    public void tick() {
        if (starter.failed) {
            starter.original.tick();
            return;
        }
        Mob mob = starter.mob;
        LivingEntity target = mob.getTarget();
        if (target == null || mobpatch.isStunned() || !starter.idle()) return;
        if (!mobpatch.getEntityState().turningLocked()) {
            mob.getLookControl().setLookAt(target, 30, 30);
            float desired =
                    (float)
                                    Math.toDegrees(
                                            Math.atan2(
                                                    target.getZ() - mob.getZ(),
                                                    target.getX() - mob.getX()))
                            - 90;
            mob.setYRot(Mth.approachDegrees(mob.getYRot(), desired, 30));
            mob.setYBodyRot(mob.getYRot());
        }
        if (!mobpatch.getEntityState().movementLocked() && mob.tickCount >= nextPath) {
            // Preserve the entity's own ground/swim/flying navigator and move controller.
            mob.getNavigation().moveTo(target, mobpatch.spec.speed);
            nextPath = mob.tickCount + 6;
        }
        super.tick();
    }

    private static final class Starter {
        private final Mob mob;
        private final MeleeAttackGoal original;
        private final boolean cataclysm;
        private final Method animation;
        private final Object idle;
        private int nextMelee;
        private boolean failed;

        Starter(Mob mob, MeleeAttackGoal original, boolean cataclysm)
                throws ReflectiveOperationException {
            this.mob = mob;
            this.original = original;
            this.cataclysm = cataclysm;
            animation = mob.getClass().getMethod("getAnimation");
            idle = mob.getClass().getField("NO_ANIMATION").get(null);
        }

        private Object read() throws ReflectiveOperationException {
            return animation.invoke(mob);
        }

        boolean idle() {
            try {
                Object action = read();
                return action == null || action == idle;
            } catch (ReflectiveOperationException ex) {
                failed = true;
                Fighters.LOG.warn("[aif] Resuming original melee for {}", mob.getType(), ex);
                return false;
            }
        }

        boolean ready(FightMob patch) {
            LivingEntity target = mob.getTarget();
            return target != null
                    && mob.tickCount >= nextMelee
                    && !mob.isUsingItem()
                    && mob.canAttack(target)
                    && mob.hasLineOfSight(target)
                    && mob.distanceToSqr(target) <= patch.spec.reach * patch.spec.reach
                    && patch.inRange(target, false);
        }

        void begin(FightMob patch) {
            LivingEntity target = mob.getTarget();
            if (target == null || !idle()) return;
            if (cataclysm) {
                // Each of these overrides only starts an animation. Calling it once also
                // retains the original reach test and the angler's private hug cooldown.
                original.tick();
            } else {
                // The entity chooses its own move, e.g. vertical or horizontal troll strike.
                mob.doHurtTarget(target);
            }
            // The original goal can decline at its tighter reach. Continue closing the gap
            // without spending a cooldown until an animation actually starts.
            if (idle() || failed) return;
            nextMelee = mob.tickCount + 20;
            mob.getNavigation().stop();
            if (Boolean.getBoolean("aif.audit")) {
                Fighters.LOG.info(
                        "[aif] native melee {} tick {}", patch.fighterId(), mob.tickCount);
            }
        }
    }
}
