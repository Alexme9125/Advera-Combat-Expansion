package com.advera.aif;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.skill.Skill;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.skill.guard.ParryingSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.damagesource.EpicFightDamageSources;
import yesman.epicfight.world.damagesource.EpicFightDamageTypeTags;
import yesman.epicfight.world.damagesource.StunType;

/** Isolated, opt-in server test. Feed real hurt and guard hooks controlled animation timestamps. */
final class PoiseSourceProbe {
    private final List<Entity> spawned = new ArrayList<>();
    private final ServerPlayer player;
    private final ServerPlayerPatch patch;
    private int checks;

    private PoiseSourceProbe(ServerPlayer player, ServerPlayerPatch patch) {
        this.player = player;
        this.patch = patch;
    }

    static void run(ServerPlayer player, ServerPlayerPatch patch) {
        if (!player.getGameProfile().getName().equals("AifTester")
                || player.isUsingItem()
                || PoiseCombat.held(player)) {
            Fighters.LOG.warn("[AIF_SOURCES] skipped: expected an idle AifTester");
            return;
        }
        var probe = new PoiseSourceProbe(player, patch);
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        var velocity = player.getDeltaMovement();
        var stamina = patch.getStamina();
        boolean battle = patch.isEpicFightMode();
        var play = patch.getAnimator().getPlayerFor(Animations.SWORD_AUTO1);
        var original = play.getAnimation();
        float previous = play.getPrevElapsedTime(), current = play.getElapsedTime();
        try {
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            probe.attacks();
            probe.projectiles();
            probe.channels();
            probe.parry();
            Fighters.LOG.info("[AIF_SOURCES] passed checks={}", probe.checks);
        } catch (Throwable failure) {
            Fighters.LOG.error("[AIF_SOURCES] failed after {} checks", probe.checks, failure);
        } finally {
            for (Entity entity : probe.spawned) entity.discard();
            player.stopUsingItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            player.setItemInHand(InteractionHand.OFF_HAND, off);
            if (battle) patch.toEpicFightMode(true);
            else patch.toVanillaMode(true);
            player.setDeltaMovement(velocity);
            patch.setStamina(stamina);
            play.setPlayAnimation(original);
            play.setElapsedTime(previous, current);
            patch.updateEntityState();
        }
    }

    private Mob target() {
        var level = player.serverLevel();
        var mob = EntityType.HUSK.create(level);
        mob.moveTo(player.getX() + 2, player.getY(), player.getZ() + 2, 0, 0);
        mob.setNoAi(true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
        mob.setHealth(300);
        spawned.add(mob);
        if (!level.addFreshEntity(mob)) throw new AssertionError("husk not spawned");
        return mob;
    }

    private void expect(Mob mob, float expected, String step) {
        var state = PoiseCombat.state(mob);
        float value = state == null ? 100 : state.current;
        if (Math.abs(expected - value) > .001f)
            throw new AssertionError(step + " expected=" + expected + " actual=" + value);
        checks++;
    }

    private void hit(Mob mob, DamageSource source) {
        mob.invulnerableTime = 0;
        if (!mob.hurt(source, 3)) throw new AssertionError("rejected hit " + source);
    }

    private void attacks() {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        patch.toVanillaMode(false);
        var dummy = target();
        float scale = player.getAttackStrengthScale(.5f);
        hit(dummy, player.damageSources().playerAttack(player));
        expect(dummy, 100 - 7 * scale, "vanilla");
        patch.toEpicFightMode(false);
        dummy = target();
        var source =
                EpicFightDamageSources.playerAttack(player)
                        .setAnimation(Animations.SWORD_AUTO1)
                        .setStunType(StunType.NONE);
        hit(dummy, source);
        expect(dummy, 86, "first hit");
        hit(dummy, source);
        expect(dummy, 86, "duplicate source");
        var second = target();
        hit(second, source);
        expect(second, 86, "distinct target");
        hit(
                dummy,
                EpicFightDamageSources.playerAttack(player)
                        .setAnimation(Animations.SWEEPING_EDGE)
                        .setStunType(StunType.NONE));
        expect(dummy, 14, "sweeping edge");
        hit(dummy, player.damageSources().magic());
        expect(dummy, 14, "magic excluded");

        var dagger =
                new ItemStack(
                        BuiltInRegistries.ITEM.get(ResourceLocation.parse("cataclysm:athame")));
        if (!dagger.isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, dagger);
            player.setItemInHand(InteractionHand.OFF_HAND, dagger.copy());
            if (!"dual_dagger".equals(PoiseWeapon.kind(player)))
                throw new AssertionError("dual daggers");
            var play = patch.getAnimator().getPlayerFor(Animations.DAGGER_DUAL_AUTO4);
            var attack = Animations.DAGGER_DUAL_AUTO4;
            play.setPlayAnimation(attack);
            attack.get().begin(patch);
            dummy = target();
            play.setElapsedTime(.15f);
            for (int i = 0; i < 2; i++)
                hit(
                        dummy,
                        EpicFightDamageSources.playerAttack(player)
                                .setAnimation(attack)
                                .setStunType(StunType.NONE));
            expect(dummy, 90, "duplicate collider");
            play.setElapsedTime(.29f);
            hit(
                    dummy,
                    EpicFightDamageSources.playerAttack(player)
                            .setAnimation(attack)
                            .setStunType(StunType.NONE));
            expect(dummy, 72, "independent dagger phase");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var combo = Animations.RELENTLESS_COMBO;
        var play = patch.getAnimator().getPlayerFor(combo);
        play.setPlayAnimation(combo);
        combo.get().begin(patch);
        dummy = target();
        for (var phase : combo.get().phases) {
            play.setElapsedTime(phase.preDelay);
            hit(
                    dummy,
                    EpicFightDamageSources.playerAttack(player)
                            .setAnimation(combo)
                            .setStunType(StunType.NONE));
        }
        expect(dummy, 32, "eight strikes");
        Fighters.LOG.info(
                "[AIF_SOURCES] melee ok vanillaScale={} daggers={}", scale, !dagger.isEmpty());
    }

    private <T extends Projectile> T launch(EntityType<T> type) {
        T projectile = type.create(player.serverLevel());
        projectile.setOwner(player);
        projectile.setPos(player.getX(), player.getEyeY(), player.getZ());
        projectile.setDeltaMovement(0, 0, 3);
        spawned.add(projectile);
        if (!player.serverLevel().addFreshEntity(projectile))
            throw new AssertionError("no projectile");
        return projectile;
    }

    private void projectiles() {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        var arrow = launch(EntityType.ARROW);
        var duplicate = launch(EntityType.ARROW);
        var dummy = target();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        patch.toVanillaMode(false);
        hit(dummy, EpicFightDamageSources.arrow(arrow, player));
        hit(dummy, EpicFightDamageSources.arrow(duplicate, player));
        expect(dummy, 88, "snapshot and spread");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
        var trident = launch(EntityType.TRIDENT);
        patch.toEpicFightMode(false);
        dummy = target();
        hit(dummy, EpicFightDamageSources.trident(trident, player));
        expect(dummy, 90, "mining trident");
        for (int i = 0; i < 2; i++)
            hit(
                    dummy,
                    EpicFightDamageSources.trident(player, trident)
                            .addRuntimeTag(EpicFightDamageTypeTags.WEAPON_INNATE));
        expect(dummy, 62, "recall once");
        Fighters.LOG.info("[AIF_SOURCES] projectile snapshot, volley and return ok");
    }

    private void channels() {
        var dummy = target();
        PoiseDamage.channel(player, dummy);
        try {
            hit(dummy, player.damageSources().inFire());
            hit(dummy, player.damageSources().magic());
        } finally {
            PoiseDamage.endChannel();
        }
        expect(dummy, 96, "channel pulse");
        var other = target();
        hit(other, player.damageSources().inFire());
        expect(other, 100, "ordinary fire excluded");
    }

    // The local player needs the temporary slot before its first parry data update.
    private void syncGuard(yesman.epicfight.skill.SkillContainer slot) {
        yesman.epicfight.network.EpicFightNetworkManager.sendToPlayer(
                slot.createSyncPacketToLocalPlayer(), player);
        yesman.epicfight.network.EpicFightNetworkManager.sendToAllPlayerTrackingThisEntity(
                slot.createSyncPacketToRemotePlayer(), player);
    }

    private void parry() throws ReflectiveOperationException {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        // 20.15 uses TakeDamageEvent.Attack, 21.18 uses TakeDamageEvent.Income and a patch
        // argument.
        var method =
                Arrays.stream(ParryingSkill.class.getDeclaredMethods())
                        .filter(m -> m.getName().equals("guard"))
                        .findFirst()
                        .orElseThrow();
        boolean neo = method.getParameterCount() == 7;
        String registry =
                neo
                        ? "yesman.epicfight.registry.entries.EpicFightSkills"
                        : "yesman.epicfight.gameasset.EpicFightSkills";
        Object value = Class.forName(registry).getField("PARRYING").get(null);
        var skill = (ParryingSkill) (value instanceof Supplier<?> ref ? ref.get() : value);
        var slot = patch.getSkill(SkillSlots.GUARD);
        if (slot.getSkill() != null)
            throw new AssertionError("test player must have a clear guard slot");
        var dummy = target();
        var type = method.getParameterTypes()[neo ? 3 : 2];
        var ctor =
                Arrays.stream(type.getConstructors())
                        .filter(c -> c.getParameterCount() == 3)
                        .findFirst()
                        .orElseThrow();
        try {
            slot.setSkill(skill);
            syncGuard(slot);
            skill.startHolding(slot);
            for (int i = 0; i < 2; i++) {
                Object event = ctor.newInstance(patch, player.damageSources().mobAttack(dummy), 1f);
                if (neo)
                    method.invoke(
                            skill,
                            slot,
                            patch.getPrimaryItemCapability(),
                            patch,
                            event,
                            0f,
                            1f,
                            true);
                else
                    method.invoke(
                            skill, slot, patch.getPrimaryItemCapability(), event, 0f, 1f, true);
                expect(dummy, 64, i == 0 ? "precision parry" : "ordinary guard");
            }
            Fighters.LOG.info("[AIF_SOURCES] precision parry and regular guard ok");
        } finally {
            slot.setSkill((Skill) null);
            syncGuard(slot);
        }
    }
}
