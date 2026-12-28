package com.advera.aif;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import yesman.epicfight.api.animation.SynchedAnimationVariableKeys;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.skill.SkillDataKeys;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Platform attack hooks. Vanilla cooldowns and energy are sampled before damage changes them. */
public final class PoiseHits {
    private PoiseHits() {}

    /** Installs the server-side listeners alongside the mod's other combat hooks. */
    public static void init(IEventBus modBus) {
        var events = MinecraftForge.EVENT_BUS;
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
        return stack.getUseDuration();
    }

    private static void blocking(ShieldBlockEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            CatPoise.blocking(event, player, event.getDamageSource());
    }

    private static void blocked(ShieldBlockEvent event) {
        if (event.getEntity() instanceof ServerPlayer)
            CatPoise.blocked(event, !event.isCanceled() && event.getBlockedDamage() > 0);
    }

    private static void knocked(LivingKnockBackEvent event) {
        if (!event.getEntity().level().isClientSide()) CatPoise.knocked(event.getEntity());
    }

    private static void brand(MobEffectEvent.Added event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer target
                && event.getEffectSource() instanceof net.minecraft.server.level.ServerPlayer from
                && event.getEffectInstance().getEffect().isBeneficial())
            BossBattle.support(from, target);
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) return;
        var instance = event.getEffectInstance();
        if (instance != null
                && instance.getDuration() == 40
                && "cataclysm:blazing_brand"
                        .equals(
                                String.valueOf(
                                        net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                                                .getKey(instance.getEffect()))))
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
        var slot = patch.getSkill(SkillSlots.BASIC_ATTACK);
        Integer next =
                slot == null
                        ? null
                        : slot.getDataManager().getDataValue(SkillDataKeys.COMBO_COUNTER.get());
        return next == null ? 0 : next;
    }

    static int charge(ServerPlayerPatch patch) {
        return patch.getAnimator()
                .getVariables()
                .get(SynchedAnimationVariableKeys.CHARGING_TICKS.get(), Animations.STEEL_WHIRLWIND)
                .orElse(0);
    }

    static boolean fromCrossbow(AbstractArrow arrow) {
        return arrow.shotFromCrossbow();
    }

    static SaberLight saberLight(ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null || !tag.getBoolean("mhera_saber_active")) return null;
        return tag.getBoolean("mhera_saber_red") ? SaberLight.RED : SaberLight.BLUE;
    }

    static boolean chargeOnly(ItemStack before, ItemStack after) {
        var a = before.copy();
        var b = after.copy();
        a.removeTagKey("mhera_fe");
        b.removeTagKey("mhera_fe");
        return ItemStack.matches(a, b);
    }

    static boolean powered(ItemStack stack) {
        var tag = stack.getTag();
        return tag != null
                && tag.getBoolean("mhera_saber_active")
                && tag.getLong("mhera_fe") >= 1600;
    }
}
