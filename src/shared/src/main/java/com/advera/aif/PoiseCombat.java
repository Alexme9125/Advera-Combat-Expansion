package com.advera.aif;

import static com.advera.aif.PoiseTargets.safe;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Server-only encounter ownership. Entries exist only for mobs that have joined a fight. */
public final class PoiseCombat {
    private static final String KEY = "aif:poise";
    private static final Map<Mob, Encounter> FIGHTS = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Execution> PERFORMERS = new IdentityHashMap<>();

    private PoiseCombat() {}

    private static final class Encounter {
        final PoiseState state;
        final Map<UUID, Long> contact = new HashMap<>();
        Execution execution;
        boolean braced;
        BreakFall fall;
        long descentAt;

        boolean needsFloor(Mob m) {
            return execution == null
                    && !m.isPassenger()
                    && !m.isInWater()
                    && !m.isInLava()
                    && !BossRealm.grounded(m);
        }

        // Aerial targets start their entire four seconds on landing, never at projectile impact.
        boolean land(Mob m, long now) {
            if (!state.pending || !safe(m) || execution != null) {
                fall = null;
                return false;
            }
            if (m.isPassenger()
                    || m.isInWater()
                    || m.isInLava()
                    || fall == null && !needsFloor(m)) {
                fall = null;
                return true;
            }
            if (fall == null) {
                fall = new BreakFall(m);
                descentAt = now;
            }
            if (fall.land(m, 0)) {
                fall = null;
                return true;
            }
            if (fall.stalled() || m.getY() <= m.level().getMinBuildHeight() + 1) {
                fall = null;
                state.pending = false;
                state.current = 1;
                state.breaker = null;
                return true;
            }
            return false;
        }

        float yaw, head, pitch;
        long lastSent;

        Encounter(int maximum, long now) {
            state = new PoiseState(maximum, now);
        }

        boolean locked(long now) {
            return execution != null
                    || fall != null
                    || now < state.staggerEnd
                    || now < state.breakEnd;
        }

        void constrain(Mob mob, long now) {
            if (!locked(now)) {
                braced = false;
                return;
            }
            if (!braced) {
                braced = true;
                yaw = mob.getYRot();
                head = yaw;
                pitch = mob.getXRot();
                mob.getNavigation().stop();
                mob.stopUsingItem();
                for (var goal : List.copyOf(mob.goalSelector.getAvailableGoals())) {
                    if (goal.isRunning() && !goal.getFlags().isEmpty()) goal.stop();
                }
                var patch = EpicFightCapabilities.getEntityPatch(mob, FightMob.class);
                if (patch != null) {
                    patch.resolved = true;
                    patch.committed = null;
                }
            }
            if (mob instanceof net.minecraft.world.entity.monster.Creeper creeper
                    && !creeper.isIgnited()) creeper.setSwellDir(-1);
            mob.setYRot(yaw);
            mob.setXRot(pitch);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(head);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.setSpeed(0);
            mob.setZza(0);
            mob.setXxa(0);
            mob.setYya(0);
        }
    }

    /** Used by the ordinary AI and the two loader event bridges. */
    public static boolean held(Entity entity) {
        if (entity == null || entity.level().isClientSide() || !entity.isAlive()) return false;
        if (entity instanceof ServerPlayer p) return PERFORMERS.containsKey(p);
        if (!(entity instanceof Mob mob)) return false;
        var fight = FIGHTS.get(mob);
        return fight != null && fight.locked(mob.level().getGameTime()) || BossBattle.held(mob);
    }

    /**
     * Suppress only direct attacks from a disabled mob. An arrow already in flight is independent.
     */
    public static boolean block(LivingEntity victim, DamageSource source, float amount) {
        if (victim.level().isClientSide()) return false;
        if (victim instanceof ServerPlayer player && held(player)) return true;
        if (victim instanceof ServerPlayer damaged) ManualCombat.incoming(damaged, source);
        var direct = source.getDirectEntity();
        if (direct instanceof Mob mob && mob != victim && held(mob)) return true;
        if (direct instanceof ServerPlayer p) {
            Execution action = PERFORMERS.get(p);
            // Sample the original attack before armor, including the correct offhand and
            // enchantments.
            if (action != null && action.striking && action.target == victim)
                action.captureBase(amount);
            if (action != null
                    && !action.striking
                    && source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK))
                return true;
        }
        return false;
    }

    /** Machinera charges by damage event. Suppress only this exact follow-up's second debit. */
    public static boolean paidSaberContact(DamageSource source) {
        if (!(source.getEntity() instanceof ServerPlayer player)) return false;
        var action = PERFORMERS.get(player);
        return action != null && action.paidSaberContact(source);
    }

    /** Only suppress vanilla indicators for the victim of an in-progress, synchronous strike. */
    public static boolean impactAt(ServerLevel level, double x, double y, double z) {
        if (PERFORMERS.isEmpty() || !level.getServer().isSameThread()) return false;
        for (var action : PERFORMERS.values()) {
            var mob = action.target;
            if (action.striking
                    && mob.level() == level
                    && mob.getX() == x
                    && mob.getZ() == z
                    && y >= mob.getY()
                    && y <= mob.getY() + mob.getBbHeight()) return true;
        }
        return false;
    }

    /** Final accepted damage, after armor, cancellation and absorption. */
    public static void damaged(Mob target, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer striker && BossCatalog.enabled(target))
            ManualRewards.participate(target, striker);
        if (BossCatalog.enabled(target)) {
            if (BossBattle.striking(target)) return;
            if (!target.isAlive()) {
                var actor = BossBattle.performer(target);
                if (actor != null && PERFORMERS.get(actor) != null)
                    end(PERFORMERS.get(actor), true);
                return;
            }
            if (BossHunt.graze(target, source)) return;
            BossBattle.hitSource(target, source);
            return;
        }
        Encounter fight = FIGHTS.get(target);
        if (fight != null
                && fight.execution != null
                && fight.execution.striking
                && source.getEntity() == fight.execution.player) return;
        if (!target.isAlive()) {
            if (fight != null && fight.execution != null && !fight.execution.striking)
                end(fight.execution, true);
            return;
        }
        PoiseHits.hit(target, source);
    }

    private static Encounter encounter(Mob mob, long now) {
        return FIGHTS.computeIfAbsent(mob, m -> new Encounter(PoiseTargets.maximum(m), now));
    }

    /** The only point that accepts a player hit or parry as poise loss. */
    public static void reduce(Mob mob, ServerPlayer player, float amount) {
        if (!(amount > 0) || !Float.isFinite(amount) || !PoiseTargets.eligible(mob, player)) return;
        if (BossCatalog.enabled(mob)) {
            BossBattle.reduce(mob, player, amount);
            return;
        }
        long now = mob.level().getGameTime();
        Encounter fight = encounter(mob, now);
        var s = fight.state;
        fight.contact.put(player.getUUID(), now);
        // Only the landing tick can open a pending break. An extra hit must not bypass it.
        s.advance(now, false, fight.execution != null);
        int old = s.phase(now);
        amount += ManualCombat.consumeBonus(mob, player);
        if (s.reduce(
                now,
                amount,
                player.getUUID(),
                safe(mob) && !fight.needsFloor(mob),
                fight.execution != null)) {
            ManualCombat.reduced(player, mob, s);
            if (old != s.phase(now)) {
                mob.lookAt(
                        net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        player.getEyePosition());
                reaction(mob, s.phase(now));
            }
            fight.constrain(mob, now);
            persist(mob, s);
            broadcast(mob, fight, false);
        }
    }

    static void reaction(Mob mob, int phase) {
        if (phase != PoiseState.BROKEN && phase != PoiseState.STAGGER) return;
        boolean broken = phase == PoiseState.BROKEN;
        var level = (ServerLevel) mob.level();
        level.playSound(
                null,
                mob.blockPosition(),
                broken ? SoundEvents.SHIELD_BREAK : SoundEvents.SHIELD_BLOCK,
                mob.getSoundSource(),
                broken ? .95f : .6f,
                broken ? .8f : .66f);
        level.sendParticles(
                broken ? ParticleTypes.CRIT : ParticleTypes.POOF,
                mob.getX(),
                mob.getY() + mob.getBbHeight() * .6,
                mob.getZ(),
                broken ? 18 : 6,
                mob.getBbWidth() * .36,
                .22,
                mob.getBbWidth() * .36,
                .12);
    }

    /** After the combo's stamina check, before ordinary attack playback. */
    public static boolean replaceAttack(ServerPlayerPatch patch) {
        ServerPlayer player = patch.getOriginal();
        if (PERFORMERS.containsKey(player) || ManualCombat.locked(player)) return true;
        if (!patch.isEpicFightMode()
                || player.isPassenger()
                || (!player.onGround() && !player.isInWater())
                || player.isUsingItem()
                || player.isSprinting()) return false;
        LivingEntity chosen = patch.getTarget();
        if (chosen == null) {
            var start = player.getEyePosition();
            var ray = player.getLookAngle().scale(3);
            var hit =
                    ProjectileUtil.getEntityHitResult(
                            player,
                            start,
                            start.add(ray),
                            player.getBoundingBox().expandTowards(ray).inflate(1),
                            e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable(),
                            9);
            if (hit != null) chosen = (LivingEntity) hit.getEntity();
        }
        if (BossBattle.replace(patch, chosen)) return true;
        if (!(chosen instanceof Mob mob)
                || !PoiseTargets.supported(player, mob)
                || BossCatalog.enabled(mob)
                || !safe(mob)
                || !PoiseTargets.eligible(mob, player)
                || !PoiseTargets.inReach(player, mob)) return false;
        String kind = PoiseWeapon.kind(player);
        if (kind == null) return false;
        boolean glass = kind.equals("glass");
        long now = mob.level().getGameTime();
        Encounter fight = FIGHTS.get(mob);
        if (fight == null && !glass) return false;
        if (fight == null) fight = encounter(mob, now);
        var s = fight.state;
        if (fight.execution != null || s.pending) return false;
        boolean down = s.breakEnd > now;
        if (down ? !s.canExecute(now, player.getUUID()) : !glass) return false;
        var action = new Execution(player, mob, kind, now);
        if (!ExecutionMotions.play(player, action.motion)) return false;
        if (down) s.spent = true;
        else
            mob.lookAt(
                    net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    player.getEyePosition());
        s.lastCombat = now;
        fight.contact.put(player.getUUID(), now);
        fight.execution = action;
        PERFORMERS.put(player, action);
        fight.constrain(mob, now);
        persist(mob, s);
        broadcast(mob, fight, false);
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_POISE] start={} mob={} at={} kind={} health={}",
                    player.getId(),
                    mob.getId(),
                    now,
                    kind,
                    mob.getHealth());
        return true;
    }

    static void startBoss(Execution e) {
        PERFORMERS.put(e.player, e);
    }

    static void end(Execution action, boolean abort) {
        if (!PERFORMERS.remove(action.player, action)) return;
        if (abort && !action.player.isRemoved()) ExecutionMotions.stop(action.player);
        Mob mob = action.target;
        if (action.boss) {
            BossBattle.ended(action);
            return;
        }
        Encounter f = FIGHTS.get(mob);
        if (f != null && f.execution == action) {
            f.execution = null;
            long now = mob.level().getGameTime();
            f.state.advance(now, false, false);
            if (mob.isAlive() && !mob.isRemoved()) {
                f.constrain(mob, now);
                persist(mob, f.state);
                broadcast(mob, f, false);
            }
        }
    }

    static void tick(MinecraftServer server) {
        if (!PERFORMERS.isEmpty())
            for (var action : List.copyOf(PERFORMERS.values())) {
                long now = action.player.level().getGameTime();
                if (!action.tick(now)) end(action, now < action.ends);
            }
        BossBattle.tick(server);
        if (FIGHTS.isEmpty()) return;
        var iterator = FIGHTS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Mob mob = entry.getKey();
            var f = entry.getValue();
            if (!mob.isAlive() || mob.isRemoved()) {
                iterator.remove();
                continue;
            }
            long now = mob.level().getGameTime();
            var s = f.state;
            if ((mob.getTarget() != null && mob.getTarget().isAlive())
                    || mob.isAggressive()
                    || f.fall != null) s.lastCombat = now;
            if (f.execution == null
                    && (now - s.lastCombat >= PoiseState.DISENGAGE
                            || s.current >= s.maximum && now >= s.guardEnd
                            || PoiseTargets.excluded(mob))) {
                mob.getPersistentData().remove(KEY);
                ManualRewards.clear(mob);
                broadcast(mob, f, true);
                iterator.remove();
                continue;
            }
            boolean falling = f.fall != null;
            boolean arrived = f.land(mob, now);
            boolean changed =
                    s.advance(now, safe(mob) && (!s.pending || arrived), f.execution != null)
                            || falling != (f.fall != null)
                            || arrived;
            if (changed && s.phase(now) == PoiseState.BROKEN) reaction(mob, PoiseState.BROKEN);
            if (s.priority(now) > 0) {
                ServerPlayer owner = server.getPlayerList().getPlayer(s.breaker);
                if (owner == null || !PoiseTargets.eligible(mob, owner)) {
                    s.breaker = null;
                    changed = true;
                }
            }
            f.constrain(mob, now);
            if (changed || now - f.lastSent >= 20) {
                f.contact.values().removeIf(t -> now - t >= 60);
                persist(mob, s);
                broadcast(mob, f, false);
            }
        }
    }

    private static void broadcast(Mob mob, Encounter fight, boolean clear) {
        var level = (ServerLevel) mob.level();
        fight.lastSent = level.getGameTime();
        for (ServerPlayer viewer :
                level.getChunkSource().chunkMap.getPlayers(mob.chunkPosition(), false)) {
            if (viewer.distanceToSqr(mob) <= 4096 || clear) send(viewer, mob, fight, clear);
        }
    }

    static void track(ServerPlayer viewer, Mob mob) {
        BossBattle.track(viewer, mob);
        var f = FIGHTS.get(mob);
        if (f != null) send(viewer, mob, f, false);
    }

    private static void send(ServerPlayer viewer, Mob mob, Encounter f, boolean clear) {
        long now = mob.level().getGameTime();
        var s = f.state;
        var owner = s.priority(now) > 0 ? viewer.serverLevel().getPlayerByUUID(s.breaker) : null;
        int phase = clear ? PoiseState.CLEAR : s.phase(now);
        int ticks = s.left(now);
        if (!clear && f.fall != null) {
            phase = PoiseSnapshot.WAITING;
            ticks = (int) Math.max(0, 400 - (now - f.descentAt));
        }
        if (!clear && f.execution != null && s.current == 0 && phase != PoiseState.BROKEN) {
            phase = PoiseState.BROKEN;
            ticks = (int) Math.max(0, f.execution.ends - now);
        }
        PoiseSync.send(
                viewer,
                mob,
                (int) Math.ceil(s.current),
                s.maximum,
                phase,
                ticks,
                owner == null ? -1 : owner.getId(),
                s.priority(now),
                s.spent,
                f.execution == null ? -1 : f.execution.player.getId(),
                now - f.contact.getOrDefault(viewer.getUUID(), -100L) < 60);
    }

    private static void persist(Mob mob, PoiseState s) {
        var tag = new CompoundTag();
        tag.putFloat("value", s.current);
        tag.putInt("max", s.maximum);
        tag.putLong("combat", s.lastCombat);
        tag.putLong("down", s.breakEnd);
        tag.putLong("recover", s.guardEnd);
        tag.putLong("stagger", s.staggerEnd);
        tag.putLong("next", s.nextStagger);
        tag.putBoolean("pending", s.pending);
        tag.putBoolean("used", s.spent);
        if (s.breaker != null) tag.putUUID("player", s.breaker);
        mob.getPersistentData().put(KEY, tag);
    }

    static void restore(Mob mob) {
        if (BossCatalog.enabled(mob)) {
            BossBattle.join(mob);
            mob.getPersistentData().remove(KEY);
            return;
        }
        var data = mob.getPersistentData();
        if (!data.contains(KEY)) return;
        var tag = data.getCompound(KEY);
        long now = mob.level().getGameTime();
        int max = tag.getInt("max");
        float value = tag.getFloat("value");
        if (max <= 0
                || max > 240
                || !(value >= 0 && value <= max)
                || PoiseTargets.excluded(mob)
                || now - tag.getLong("combat") >= PoiseState.DISENGAGE && mob.getTarget() == null) {
            data.remove(KEY);
            return;
        }
        var f = new Encounter(max, now);
        var s = f.state;
        s.current = value;
        s.lastCombat = Math.min(now, tag.getLong("combat"));
        s.breakEnd = Math.min(now + PoiseState.DOWN, tag.getLong("down"));
        s.guardEnd = Math.min(now + PoiseState.RECOVER, tag.getLong("recover"));
        s.staggerEnd = Math.min(now + 12, tag.getLong("stagger"));
        s.nextStagger = Math.min(now + 20, tag.getLong("next"));
        s.spent = tag.getBoolean("used");
        s.pending = tag.getBoolean("pending");
        s.breaker = tag.hasUUID("player") ? tag.getUUID("player") : null;
        if (value == 0 && s.breakEnd == 0 && !s.pending) {
            data.remove(KEY);
            return;
        }
        if (s.breakEnd <= now && !s.pending) s.spent = false;
        s.advance(now, false, false);
        FIGHTS.put(mob, f);
    }

    static void leave(Entity entity) {
        if (entity instanceof ServerPlayer p) {
            RadiantWaves.leave(p);
            WeaponStrikes.leave(p);
            var action = PERFORMERS.get(p);
            if (action != null) end(action, true);
        }
        if (entity instanceof Mob mob) {
            BossBattle.leave(mob);
            var f = FIGHTS.remove(mob);
            if (f != null && f.execution != null && !f.execution.killed && !f.execution.striking)
                end(f.execution, true);
        }
    }

    static void clear() {
        FIGHTS.clear();
        BossBattle.clear();
        PERFORMERS.clear();
    }

    static PoiseState state(Mob mob) {
        var f = FIGHTS.get(mob);
        return f == null ? null : f.state;
    }
}
