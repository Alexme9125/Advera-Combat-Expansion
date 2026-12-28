package com.advera.aif;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class PoisePlatform {
    static void init(IEventBus modBus) {
        var sounds = DeferredRegister.create(Registries.SOUND_EVENT, "aif");
        ExecutionSounds.register(sounds::register);
        sounds.register(modBus);
        PoiseHits.init(modBus);
        ManualPlatform.init(modBus);
        PoiseSync.init(modBus);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(PoisePlatform::tick);
        bus.addListener((ServerTickEvent.Pre event) -> ManualCombat.before(event.getServer()));
        bus.addListener(PoisePlatform::join);
        bus.addListener(PoisePlatform::leave);
        bus.addListener(PoisePlatform::tracking);
        bus.addListener(PoisePlatform::knockback);
        bus.addListener(PoisePlatform::mount);
        bus.addListener(PoisePlatform::teleport);
        bus.addListener(PoisePlatform::stopping);
        bus.addListener(EventPriority.HIGHEST, PoisePlatform::glassSound);
    }

    private static void glassSound(PlayLevelSoundEvent.AtPosition event) {
        if (ExecutionSounds.suppress(event.getLevel(), event.getPosition(), event.getSound()))
            event.setCanceled(true);
    }

    private static void tick(ServerTickEvent.Post event) {

        PoiseCombat.tick(event.getServer());
        RadiantWaves.tick();
        ManualCombat.tick(event.getServer());
    }

    private static void join(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof Mob mob) PoiseCombat.restore(mob);
        else if (event.getEntity() instanceof Projectile projectile
                && projectile.getOwner() instanceof Mob shooter
                && PoiseCombat.held(shooter)) event.setCanceled(true);
    }

    private static void leave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) PoiseCombat.leave(event.getEntity());
    }

    private static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer
                && event.getTarget() instanceof Mob mob) PoiseCombat.track(viewer, mob);
    }

    private static void knockback(LivingKnockBackEvent event) {
        if (PoiseCombat.held(event.getEntity())) event.setCanceled(true);
        else if (event.getEntity() instanceof ServerPlayer p) ManualCombat.knocked(p);
    }

    private static void mount(EntityMountEvent event) {
        if (event.isMounting()
                && (PoiseCombat.held(event.getEntityMounting())
                        || PoiseCombat.held(event.getEntityBeingMounted())))
            event.setCanceled(true);
    }

    private static void teleport(EntityTeleportEvent.EnderEntity event) {
        if (PoiseCombat.held(event.getEntity())) event.setCanceled(true);
    }

    private static void stopping(ServerStoppingEvent event) {
        PoiseCombat.clear();
        RadiantWaves.clear();
        WeaponStrikes.clear();
        ManualCombat.clear();
    }

    static double reach(Player player) {
        return player.entityInteractionRange();
    }

    static boolean unlimited(ItemStack stack) {
        return stack.has(DataComponents.UNBREAKABLE)
                || stack.getComponents().keySet().stream()
                        .anyMatch(
                                type ->
                                        net.minecraft.resources.ResourceLocation.parse(
                                                        "twilightforest:infinite_glass_sword")
                                                .equals(
                                                        net.minecraft.core.registries
                                                                .BuiltInRegistries
                                                                .DATA_COMPONENT_TYPE
                                                                .getKey(type)));
    }

    static InteractionHand animationHand(
            yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch patch,
            InteractionHand hand) {
        return hand;
    }
}
