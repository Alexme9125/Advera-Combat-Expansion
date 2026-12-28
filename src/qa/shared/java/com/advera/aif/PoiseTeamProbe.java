package com.advera.aif;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Runs only on two named, disposable clients in the isolated poise arena. */
final class PoiseTeamProbe {
    private static int elapsed = -1, checks;
    private static Mob mob;
    private static Vec3 position;
    private static boolean landed;
    private static final java.util.Map<
                    net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState>
            basin = new java.util.HashMap<>();

    static int begin(MinecraftServer s) {
        if (!Boolean.getBoolean("aif.poiseTest") || elapsed >= 0) return 0;
        elapsed = 0;
        checks = 0;
        return 1;
    }

    private static ServerPlayerPatch patch(ServerPlayer p) {
        return EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
    }

    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
        Fighters.LOG.info("[AIF_TEAM] pass {}", name);
    }

    private static void prepare(ServerPlayer p, boolean first) {
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.connection.teleport(first ? .0 : 1.25, 85, .5, first ? -13 : 22, 4);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        patch(p).toEpicFightMode(true);
    }

    private static void summon(ServerPlayer player, boolean large) {
        var world = player.serverLevel();
        if (mob != null) mob.discard();
        mob = large ? EntityType.RAVAGER.create(world) : EntityType.HUSK.create(world);
        mob.setNoAi(!large);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
        mob.setHealth(300);
        mob.moveTo(.5, 85, large ? 2.72 : 2.12, 180, 0);
        world.addFreshEntity(mob);
        if (large) mob.setTarget(player);
        position = mob.position();
    }

    static void tick(MinecraftServer s) {
        if (elapsed < 0) return;
        var p = s.getPlayerList().getPlayerByName("AifTester");
        var q = s.getPlayerList().getPlayerByName("AifWitness");
        if (p == null || q == null) {
            BossArenaProbe.restoreBasin(s.overworld(), basin);
            elapsed = -1;
            Fighters.LOG.warn("[AIF_TEAM] waiting for both accounts");
            return;
        }
        long now = p.level().getGameTime();
        try {
            int t = elapsed++;
            if (t == 0) {
                prepare(p, true);
                prepare(q, false);
                summon(p, false);
            }
            if (t == 10) {
                PoiseCombat.reduce(mob, p, 100);
                var st = PoiseCombat.state(mob);
                check(
                        st.maximum == 100
                                && st.canExecute(now, p.getUUID())
                                && !st.canExecute(now, q.getUUID()),
                        "initial priority");
            }
            if (t == 39) {
                patch(q).setAttackTarget(mob);
                check(!PoiseCombat.replaceAttack(patch(q)), "tick 29 denied");
            }
            if (t == 40) {
                patch(q).setAttackTarget(mob);
                ProbeEvents.basic(patch(q));
                check(PoiseCombat.held(q), "tick 30 teammate");
                patch(p).setAttackTarget(mob);
                check(
                        !PoiseCombat.replaceAttack(patch(p)) && !PoiseCombat.held(p),
                        "same tick exclusive");
            }
            if (t == 49) {
                check(
                        mob.getHealth() < 300 && PoiseCombat.held(q),
                        "teammate can intervene between sword contacts");
                mob.invulnerableTime = 0;
                check(mob.hurt(p.damageSources().playerAttack(p), 400), "teammate damage");
                check(!mob.isAlive() && !PoiseCombat.held(q), "early kill releases immunity");
            }
            if (t == 50) {
                summon(p, true);
                PoiseCombat.reduce(mob, p, 90);
                check(
                        PoiseCombat.state(mob).maximum == 180 && PoiseCombat.held(mob),
                        "ravager threshold");
                mob.setDeltaMovement(1, 0, 0);
            }
            if (t == 59)
                check(
                        PoiseCombat.held(mob) && position.distanceToSqr(mob.position()) < .0001,
                        "cannot drift while staggered");
            if (t == 60) {
                check(!PoiseCombat.held(mob), "stagger expires");
                mob.moveTo(.5, 85, 2.72, 180, 0);
                PoiseCombat.reduce(mob, p, 90);
                check(PoiseCombat.held(mob), "full break");
            }
            if (t == 139) {
                patch(p).setAttackTarget(mob);
                ProbeEvents.basic(patch(p));
                check(PoiseCombat.held(p), "tick 79 admission");
            }
            if (t == 142)
                check(PoiseCombat.held(p) && PoiseCombat.held(mob), "late finisher retained");
            if (t == 172) {
                var st = PoiseCombat.state(mob);
                check(
                        !PoiseCombat.held(p)
                                && !PoiseCombat.held(mob)
                                && st.phase(now) == PoiseState.PROTECTED,
                        "late release and recovery");
                PoiseCombat.reduce(mob, p, 200);
                check(st.current == 180 && mob.getHealth() < 300, "recovery immune to poise only");
            }
            if (t == 193) {
                PoiseCombat.reduce(mob, p, 14);
                check(PoiseCombat.state(mob).current == 166, "rearmed");
                PoiseCombat.leave(mob);
                PoiseCombat.restore(mob);
                check(PoiseCombat.state(mob).current == 166, "rehydrated");
                mob.discard();
                summon(p, false);
                var glass =
                        new ItemStack(
                                net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                        net.minecraft.resources.ResourceLocation.parse(
                                                "twilightforest:glass_sword")));
                ProbeEvents.infinite(glass);
                p.setItemInHand(InteractionHand.MAIN_HAND, glass);
                prepare(q, false);
            }
            int firstGlass = 205;
            int release = firstGlass + ExecutionMotions.duration("glass");
            int secondGlass = release + 6;
            if (t == firstGlass || t == secondGlass) {
                patch(p).setAttackTarget(mob);
                ProbeEvents.basic(patch(p));
                check(PoiseCombat.held(p), "unlimited direct start " + t);
            }
            if (t == firstGlass + ExecutionMotions.hitTick("glass") - 1)
                check(
                        mob.getHealth() == 300
                                && PoiseCombat.held(p)
                                && !p.getMainHandItem().isEmpty(),
                        "blade stays planted before snap");
            if (t == release + 2) {
                check(
                        mob.isAlive()
                                && mob.getHealth() < 160
                                && !p.getMainHandItem().isEmpty()
                                && !PoiseCombat.held(p),
                        "unlimited release");
            }
            if (t == secondGlass + ExecutionMotions.duration("glass") + 3) {
                check(
                        !mob.isAlive() && !p.getMainHandItem().isEmpty() && !PoiseCombat.held(p),
                        "unlimited repeat kill");
                prepare(p, true);
                summon(p, false);
                mob.moveTo(0, 85, 3.05, 180, 0);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            if (t == 290) {
                PoiseCombat.reduce(mob, p, 100);
                patch(p).setAttackTarget(mob);
                check(
                        PoiseCombat.held(mob)
                                && !PoiseTargets.inReach(p, mob)
                                && !PoiseCombat.replaceAttack(patch(p))
                                && !PoiseCombat.held(p)
                                && !PoiseCombat.state(mob).spent,
                        "bare fist cannot claim an unreachable break");
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            }
            if (t == 292) {
                var point = ExecutionReach.point(p, mob);
                check(
                        !ExecutionReach.shield(p) && ExecutionReach.boss(p, point, "spear"),
                        "non-shield offhand keeps shaft reach");
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                check(
                        ExecutionReach.shield(p) && !ExecutionReach.boss(p, point, "spear"),
                        "shield bash needs a nearer target");
                mob.moveTo(.5, 85, 2.12, 180, 0);
                check(
                        ExecutionReach.boss(p, ExecutionReach.point(p, mob), "spear"),
                        "shield bash fits at close range");
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            }
            if (t == 302) {
                mob.setHealth(1);
                patch(p).setAttackTarget(mob);
                ProbeEvents.basic(patch(p));
                check(PoiseCombat.held(p) && ExecutionMotions.playing(p), "lethal opener starts");
            }
            if (t == 311) {
                p.invulnerableTime = 0;
                check(
                        !mob.isAlive()
                                && PoiseCombat.held(p)
                                && !p.hurt(p.damageSources().generic(), 1),
                        "first strike kills and starts protected recovery");
            }
            if (t == 317) {
                p.invulnerableTime = 0;
                check(
                        !PoiseCombat.held(p) && p.hurt(p.damageSources().generic(), 1),
                        "early lethal contact releases immunity before second strike");
            }
            if (t == 320) {
                check(!ExecutionMotions.playing(p), "no empty follow-up after early kill");
                mob.discard();
            }
            if (t == 321) {
                prepare(p, true);
                landed = false;
                mob = EntityType.GHAST.create(p.serverLevel());
                mob.setNoAi(true);
                mob.setNoGravity(true);
                mob.moveTo(.5, 97, 4.3, 180, 0);
                p.serverLevel().addFreshEntity(mob);
            }
            if (t == 325) {
                mob.setDeltaMovement(.19, 0, 0);
                PoiseCombat.reduce(mob, p, 300);
                var st = PoiseCombat.state(mob);
                check(
                        st.pending && !st.canExecute(now, p.getUUID()),
                        "airborne ghast waits to land");
            }
            if (t == 330) {
                PoiseCombat.reduce(mob, p, 1);
                check(
                        mob.getX() > .57
                                && mob.getY() < 97
                                && mob.getY() > 86
                                && PoiseCombat.held(mob)
                                && PoiseCombat.state(mob).pending,
                        "glide keeps momentum and survives another hit");
            }
            if (t > 330 && !landed && PoiseCombat.state(mob).phase(now) == PoiseState.BROKEN) {
                var st = PoiseCombat.state(mob);
                check(
                        mob.getY() < 85.04
                                && st.left(now) >= 79
                                && st.priority(now) >= 29
                                && st.canExecute(now, p.getUUID())
                                && !st.canExecute(now, q.getUUID()),
                        "landing starts full window and owner priority");
                landed = true;
            }
            if (t == 365) {
                check(landed && PoiseCombat.held(mob), "flying mob remains grounded for execution");
                mob.discard();
                BossArenaProbe.fillBasin(p.serverLevel(), basin);
                p.connection.teleport(32.5, 89, .5, 0, 13);
                mob = EntityType.DROWNED.create(p.serverLevel());
                mob.setNoAi(true);
                mob.setNoGravity(true);
                mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
                mob.setHealth(300);
                mob.moveTo(32.5, 89, 2.12, 180, 0);
                p.serverLevel().addFreshEntity(mob);
            }
            if (t == 373) {
                PoiseCombat.reduce(mob, p, 300);
                check(
                        mob.isInWater()
                                && p.isInWater()
                                && !p.onGround()
                                && PoiseCombat.state(mob).canExecute(now, p.getUUID()),
                        "underwater opening without a floor");
                patch(p).setAttackTarget(mob);
                ProbeEvents.basic(patch(p));
                check(
                        PoiseCombat.held(p) && PoiseCombat.state(mob).spent,
                        "underwater basic attack starts execution");
            }
            if (t == 406) {
                check(
                        mob.getHealth() < 280 && !PoiseCombat.held(p),
                        "underwater target takes both strikes and releases");
                mob.discard();
                prepare(p, true);
                BossArenaProbe.restoreBasin(p.serverLevel(), basin);
                elapsed = -1;
                Fighters.LOG.info("[AIF_TEAM] finished checks={}", checks);
            }
        } catch (Throwable ex) {
            if (mob != null) mob.discard();
            BossArenaProbe.restoreBasin(p.serverLevel(), basin);
            elapsed = -1;
            Fighters.LOG.error("[AIF_TEAM] failed after {} checks", checks, ex);
        }
    }
}
