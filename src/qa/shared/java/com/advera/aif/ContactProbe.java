package com.advera.aif;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.damagesource.EpicFightDamageSources;
import yesman.epicfight.world.damagesource.StunType;

/** Disposable server regression test. No real player inventory is used. */
final class ContactProbe {
    private static Mob[] mobs;
    private static IronGolem[] targets;
    private static int time;
    private static float first;
    private static boolean stunned;

    static int run(MinecraftServer server) {
        if (mobs != null) return 0;
        var level = server.overworld();
        for (String id : new String[] {"nano_saber", "quantum_saber"}) {
            try {
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mhera:" + id));
                var stack = new ItemStack(item);
                var player = ProbeEvents.player(level, new GameProfile(UUID.randomUUID(), "AifQa"));
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var energy = Class.forName("com.machinera.mhera.power.FeItems");
                var charge = energy.getMethod("charge", ItemStack.class, long.class);
                var stored = energy.getMethod("stored", ItemStack.class);
                for (int n = 0; n < 25 && (long) stored.invoke(null, stack) < 5000; n++)
                    charge.invoke(null, stack, 100000L);
                player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
                long before = (long) stored.invoke(null, stack);
                var target = EntityType.IRON_GOLEM.create(level);
                target.setNoAi(true);
                target.moveTo(0, 85, 2, 0, 0);
                level.addFreshEntity(target);
                boolean hit =
                        target.hurt(
                                EpicFightDamageSources.playerAttack(player)
                                        .setAnimation(Animations.SWORD_AUTO1),
                                5);
                long after = (long) stored.invoke(null, stack);
                target.discard();
                player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
                var other = EntityType.IRON_GOLEM.create(level);
                other.setNoAi(true);
                other.moveTo(0, 85, 2, 0, 0);
                level.addFreshEntity(other);
                boolean offHit =
                        other.hurt(
                                EpicFightDamageSources.playerAttack(player)
                                        .setAnimation(Animations.SWORD_AUTO1),
                                5);
                other.discard();
                long off = (long) stored.invoke(null, stack);
                Fighters.LOG.info(
                        "[AIF_CONTACT] sword={} hit={} offHit={} start={} spent={} offSpent={} wear={} creative={}",
                        id,
                        hit,
                        offHit,
                        before,
                        before - after,
                        after - off,
                        stack.getDamageValue(),
                        player.isCreative());
            } catch (Throwable ex) {
                Fighters.LOG.error("[AIF_CONTACT] sword test failed {}", id, ex);
            }
        }
        mobs = new Mob[3];
        targets = new IronGolem[3];
        time = 0;
        first = -1;
        stunned = false;
        for (int i = 0; i < 3; i++) {
            var mob =
                    (Mob)
                            BuiltInRegistries.ENTITY_TYPE
                                    .get(ResourceLocation.parse("twilightforest:kobold"))
                                    .create(level);
            var dummy = EntityType.IRON_GOLEM.create(level);
            mob.moveTo(6 * i, 85, 0, 0, 0);
            dummy.moveTo(6 * i, 85, 1.35, 180, 0);
            mob.setPersistenceRequired();
            dummy.setNoAi(true);
            level.addFreshEntity(dummy);
            level.addFreshEntity(mob);
            mob.setTarget(dummy);
            mobs[i] = mob;
            targets[i] = dummy;
        }
        return 1;
    }

    static void tick() {
        if (mobs == null) return;
        ++time;
        if (time == 4) {
            first = targets[0].getHealth();
            var patch = EpicFightCapabilities.getEntityPatch(mobs[1], FightMob.class);
            stunned = patch.applyStun(StunType.SHORT, .55f);
            targets[2].moveTo(12, 85, 9, 180, 0);
        }
        if (time == 16) {
            Fighters.LOG.info(
                    "[AIF_CONTACT] windup={} contact={} stunned={} interrupted={} evaded={}",
                    first,
                    targets[0].getHealth(),
                    stunned,
                    targets[1].getHealth(),
                    targets[2].getHealth());
            for (var m : mobs) m.discard();
            for (var d : targets) d.discard();
            mobs = null;
            targets = null;
        }
    }
}
