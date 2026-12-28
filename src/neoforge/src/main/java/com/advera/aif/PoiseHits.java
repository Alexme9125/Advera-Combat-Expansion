package com.advera.aif;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.registry.entries.EpicFightSkillDataKeys;
import yesman.epicfight.registry.entries.EpicFightSynchedAnimationVariableKeys;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Platform attack hooks. Vanilla cooldowns and energy are sampled before damage changes them. */
public final class PoiseHits {
    private PoiseHits() {}

    /** Installs the server-side listeners alongside the mod's other combat hooks. */
    public static void init(IEventBus modBus) {
        var events = NeoForge.EVENT_BUS;
        events.addListener(EventPriority.LOWEST, PoiseHits::launched);
        events.addListener(EventPriority.HIGHEST, PoiseHits::blocking);
        events.addListener(EventPriority.LOWEST, true, PoiseHits::blocked);
        events.addListener(EventPriority.HIGHEST, true, PoiseHits::knocked);
        events.addListener(EventPriority.LOWEST, PoiseHits::brand);
        events.addListener(EventPriority.LOWEST, PoiseHits::loose);
        events.addListener(EventPriority.HIGHEST, PoiseHits::attack);
        events.addListener(EventPriority.LOWEST, PoiseHits::ordinary);
        events.addListener(PoiseHits::miss);
        events.addListener((ServerStoppedEvent event) -> PoiseDamage.clear());
    }

    static int duration(ItemStack stack, ServerPlayer player) {
        return stack.getUseDuration(player);
    }

    private static void blocking(LivingShieldBlockEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            CatPoise.blocking(event, player, event.getDamageSource());
    }

    private static void blocked(LivingShieldBlockEvent event) {
        if (event.getEntity() instanceof ServerPlayer)
            CatPoise.blocked(
                    event,
                    !event.isCanceled() && event.getBlocked() && event.getBlockedDamage() > 0);
    }

    private static void knocked(LivingKnockBackEvent event) {
        if (!event.getEntity().level().isClientSide()) CatPoise.knocked(event.getEntity());
    }

    private static void brand(MobEffectEvent.Added event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer target
                && event.getEffectSource() instanceof net.minecraft.server.level.ServerPlayer from
                && event.getEffectInstance().getEffect().value().isBeneficial())
            BossBattle.support(from, target);
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) return;
        var instance = event.getEffectInstance();
        if (instance != null
                && instance.getDuration() == 40
                && "cataclysm:blazing_brand"
                        .equals(
                                String.valueOf(
                                        BuiltInRegistries.MOB_EFFECT.getKey(
                                                instance.getEffect().value()))))
            CatPoise.brand(mob);
    }

    private static void launched(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || CatPoise.spawned(event.getEntity())) return;
        if (event.getEntity() instanceof Projectile projectile
                && projectile.getOwner() instanceof ServerPlayer player)
            PoiseDamage.launched(player, projectile);
    }

    private static void loose(ArrowLooseEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            PoiseDamage.loose(player, event.getCharge());
    }

    private static void ordinary(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) RadiantWaves.vanilla(player);
    }

    private static void miss(PlayerInteractEvent.LeftClickEmpty event) {
        var player = event.getEntity();
        if (!player.level().isClientSide() || !RadiantWaves.sword(player.getMainHandItem())) return;
        var patch = EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode()) PoiseSync.swingInAir();
    }

    private static void attack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PoiseDamage.attack(player);
    }

    /**
     * Processes an accepted hit once. All eligibility checks are applied by the combat controller.
     */
    public static void hit(Mob target, DamageSource source) {
        PoiseDamage.hit(target, source);
    }

    static int nextAttack(
            yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch<?> patch) {
        var slot = patch.getSkill(SkillSlots.COMBO_ATTACKS);
        Integer next =
                slot == null
                        ? null
                        : slot.getDataManager().getDataValue(EpicFightSkillDataKeys.COMBO_COUNTER);
        return next == null ? 0 : next;
    }

    static int charge(ServerPlayerPatch patch) {
        return patch.getAnimator()
                .getVariables()
                .get(
                        EpicFightSynchedAnimationVariableKeys.CHARGING_TICKS.get(),
                        Animations.STEEL_WHIRLWIND)
                .orElse(0);
    }

    static boolean fromCrossbow(AbstractArrow arrow) {
        return arrow.getWeaponItem() != null
                && arrow.getWeaponItem().getItem() instanceof net.minecraft.world.item.CrossbowItem;
    }

    private static final ResourceLocation SABER_ACTIVE =
            ResourceLocation.parse("mhera:saber_active");
    private static final ResourceLocation SABER_RED = ResourceLocation.parse("mhera:saber_red");

    static SaberLight saberLight(ItemStack stack) {
        var components = BuiltInRegistries.DATA_COMPONENT_TYPE;
        var active = components.get(SABER_ACTIVE);
        if (active == null || !Boolean.TRUE.equals(stack.get(active))) return null;
        var red = components.get(SABER_RED);
        return red != null && Boolean.TRUE.equals(stack.get(red))
                ? SaberLight.RED
                : SaberLight.BLUE;
    }

    static boolean chargeOnly(ItemStack before, ItemStack after) {
        var charge = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.parse("mhera:fe"));
        if (charge == null) return false;
        var a = before.copy();
        var b = after.copy();
        a.remove(charge);
        b.remove(charge);
        return ItemStack.matches(a, b);
    }

    static boolean powered(ItemStack stack) {
        var components = BuiltInRegistries.DATA_COMPONENT_TYPE;
        var active = components.get(SABER_ACTIVE);
        var charge = components.get(ResourceLocation.parse("mhera:fe"));
        return active != null
                && charge != null
                && Boolean.TRUE.equals(stack.get(active))
                && stack.get(charge) instanceof Number fe
                && fe.longValue() >= 1600;
    }
}
