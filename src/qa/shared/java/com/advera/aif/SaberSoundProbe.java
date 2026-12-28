package com.advera.aif;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.network.EpicFightNetworkManager;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Real combat actions on the dedicated QA account, including two negative sound controls. */
final class SaberSoundProbe {
    private static Mob attacker;
    private static int hits, clashes;
    private static boolean active;

    private SaberSoundProbe() {}

    static void heard(String id) {
        if (!active) return;
        if (id.equals("aif:saber.hit")) hits++;
        if (id.equals("aif:saber.guard")) clashes++;
        if (id.startsWith("aif:") || id.startsWith("epicfight:"))
            Fighters.LOG.info("[AIF_AUDIO] sound={}", id);
    }

    static boolean frame(ServerPlayer player, ServerPlayerPatch patch, int tick) throws Exception {
        int test = tick / 56, t = tick % 56;
        var level = player.serverLevel();
        if (t == 0) {
            hits = clashes = 0;
            active = true;
            player.setGameMode(GameType.SURVIVAL);
            player.setHealth(player.getMaxHealth());
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(.5, 85, .5, 0, 0);
            var witness = level.getServer().getPlayerList().getPlayerByName("AifWitness");
            if (witness != null) witness.connection.teleport(-3.45, 85, 1.45, -90, 6);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            var stack =
                    test == 3
                            ? new ItemStack(Items.IRON_SWORD)
                            : new ItemStack(
                                    BuiltInRegistries.ITEM.get(
                                            ResourceLocation.parse("mhera:quantum_saber")));
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            if (test < 2) {
                var charge =
                        Class.forName("com.machinera.mhera.power.FeItems")
                                .getMethod("charge", ItemStack.class, long.class);
                // A single charging operation is capped; leave enough for the hit AND idle drain.
                for (int i = 0; i < 10; i++) charge.invoke(null, stack, 100000L);
                player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
                if (test == 0)
                    player.setItemInHand(
                            InteractionHand.MAIN_HAND, CatStudioProbe.redSaber(player, stack));
            }
            patch.toEpicFightMode(true);
            patch.setStamina(patch.getMaxStamina());
            var slot = patch.getSkill(SkillSlots.GUARD);
            slot.setSkill(ProbeEvents.soundGuard(test == 1));
            EpicFightNetworkManager.sendToPlayer(slot.createSyncPacketToLocalPlayer(), player);
            attacker =
                    (Mob)
                            BuiltInRegistries.ENTITY_TYPE
                                    .get(ResourceLocation.parse("minecraft:husk"))
                                    .create(level);
            attacker.setNoAi(true);
            attacker.getAttribute(Attributes.MAX_HEALTH).setBaseValue(test < 2 ? 300 : 240);
            attacker.setHealth(attacker.getMaxHealth());
            attacker.moveTo(.5, 85, 2.23, 180, 0);
            attacker.yHeadRot = attacker.yBodyRot = attacker.yRotO = 180;
            level.addFreshEntity(attacker);
            Fighters.LOG.info(
                    "[AIF_AUDIO] test={} blade={}", test, SaberLight.of(player.getMainHandItem()));
        }
        if (t == 9) {
            patch.setAttackTarget(attacker);
            ProbeEvents.basic(patch);
        }
        if (t == 26) {
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(.5, 85, .5, 0, 0);
            attacker.setDeltaMovement(Vec3.ZERO);
            attacker.moveTo(.5, 85, 2.20, 180, 0);
            attacker.yHeadRot = attacker.yBodyRot = attacker.yRotO = 180;
            patch.setStamina(patch.getMaxStamina());
        }
        if (t == 30) attacker.swing(InteractionHand.MAIN_HAND);
        if (t == 34) {
            var hand = player.getMainHandItem();
            Fighters.LOG.info(
                    "[AIF_AUDIO] atGuard={} activeBlade={} charge={}",
                    test,
                    SaberLight.of(hand),
                    Class.forName("com.machinera.mhera.power.FeItems")
                            .getMethod("stored", ItemStack.class)
                            .invoke(null, hand));
            var guard = (GuardSkill) ProbeEvents.soundGuard(test == 1);
            boolean holding = patch.startSkillHolding(guard);
            var slot = patch.getSkill(SkillSlots.GUARD);
            Fighters.LOG.info(
                    "[AIF_AUDIO] start={} held={} active={} battle={} stamina={} weapon={} dot={}",
                    holding,
                    patch.getHoldingSkill() == guard,
                    slot.isActivated(),
                    patch.isEpicFightMode(),
                    patch.getStamina(),
                    patch.getPrimaryItemCapability().getWeaponCategory(),
                    player.getViewVector(1).dot(attacker.position().subtract(player.position())));
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().mobAttack(attacker), 3);
        }
        if (t == 45) patch.resetHolding();
        if (t < 55) return false;
        int expected = test < 2 ? 1 : 0;
        boolean success =
                hits == expected
                        && clashes == expected
                        && attacker.getHealth() < attacker.getMaxHealth()
                        && player.getHealth() == player.getMaxHealth();
        Fighters.LOG.info(
                "[AIF_AUDIO] result={} hits={} guards={} damage={} hp={} success={}",
                test,
                hits,
                clashes,
                attacker.getMaxHealth() - attacker.getHealth(),
                player.getHealth(),
                success);
        active = false;
        attacker.discard();
        attacker = null;
        return test == 3;
    }
}
