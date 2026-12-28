package com.advera.aif;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.world.damagesource.EpicFightDamageSource;
import yesman.epicfight.world.damagesource.EpicFightDamageTypeTags;

/** Server-only attack attribution. The damage event, not the animation or swing, spends poise. */
public final class PoiseDamage {
    private static final Map<ServerPlayer, Action> PLAYERS = new WeakHashMap<>();
    private static final Map<Projectile, Shot> SHOTS = new WeakHashMap<>();
    private static final Map<DamageSource, Set<UUID>> SOURCES = new WeakHashMap<>();
    private static final ThreadLocal<Channel> CHANNEL = new ThreadLocal<>();
    // These tridents are AbstractArrows rather than subclasses of ThrownTrident.
    private static final Set<String> TRIDENTS =
            Set.of(
                    "cataclysm:coral_spear",
                    "cataclysm:coral_bardiche",
                    "cataclysm:player_ceraunus",
                    "iceandfire:tide_trident");

    private record Channel(ServerPlayer shooter, LivingEntity target, long tick) {}

    private record Contact(UUID victim, int phase) {}

    private static final class Action {
        final Map<Mob, PoiseVolley> budgets = new WeakHashMap<>();
        final Map<Mob, Long> parries = new WeakHashMap<>();
        final Set<Contact> contacts = new HashSet<>();
        ResourceLocation animation;
        boolean gauntlet;
        long swingTick = -1, bowTick = -1, volleyTick = -1;
        float cooldown = 1, bowPower = 1;
        PoisePower weapon;
        Set<UUID> volley;
        boolean[] marked;

        float spend(Mob victim, float cost, boolean sustained, boolean battle) {
            return budgets.computeIfAbsent(victim, m -> new PoiseVolley())
                    .take(victim.level().getGameTime(), cost, sustained, battle);
        }
    }

    private record Shot(
            UUID owner,
            boolean battle,
            float cost,
            boolean continuous,
            Set<UUID> impacts,
            Set<UUID> recalled,
            net.minecraft.world.phys.Vec3 origin,
            boolean bow,
            boolean[] marked) {}

    private PoiseDamage() {}

    private static Action action(ServerPlayer player) {
        return PLAYERS.computeIfAbsent(player, p -> new Action());
    }

    static void clear() {
        CatPoise.clear();
        PLAYERS.clear();
        SHOTS.clear();
        SOURCES.clear();
        CHANNEL.remove();
    }

    /** A new attack animation opens a new set of eligible phase/target pairs. */
    public static void begin(ServerPlayer player, ResourceLocation motion) {
        ManualCombat.attack(player);
        var a = action(player);
        a.animation = motion;
        // The first and final punches can be made with an empty opposite hand. Identify
        // the active stance before the temporary swap inside Epic Fight's damage call.
        a.gauntlet =
                motion != null
                        && motion.getPath().startsWith("biped/combat/fist_")
                        && (PoiseWeapon.profile(player, player.getMainHandItem()) == PoisePower.FIST
                                || PoiseWeapon.profile(player, player.getOffhandItem())
                                        == PoisePower.FIST);
        a.contacts.clear();
    }

    /** Called exclusively by the successful melee branch of Epic Fight's precision parry. */
    public static void parry(ServerPlayer player, Entity source) {
        if (!(source instanceof Mob mob) || !mob.isAlive() || !PoiseWeapon.battle(player)) return;
        counter(player, mob, BossBattle.parry(mob, player));
    }

    static void counter(ServerPlayer player, Mob mob, float power) {
        long tick = player.level().getGameTime();
        Long last = action(player).parries.put(mob, tick);
        if (last == null || last != tick)
            PoiseCombat.reduce(mob, player, PoiseWeapon.battle(player) ? power : power * .5f);
    }

    /** Brackets a direct held-item pulse whose native fire/magic source omits the attacker. */
    public static void channel(LivingEntity caster, LivingEntity target) {
        if (caster instanceof ServerPlayer player)
            CHANNEL.set(new Channel(player, target, player.level().getGameTime()));
    }

    /** Removes active-item attribution before independent status effects or damage ticks run. */
    public static void endChannel() {
        CHANNEL.remove();
    }

    static void attack(ServerPlayer player) {
        var a = action(player);
        a.swingTick = player.level().getGameTime();
        a.cooldown = player.getAttackStrengthScale(.5f);
        // Epic Fight temporarily puts the striking weapon into the main hand.
        a.weapon = PoiseWeapon.profile(player, player.getMainHandItem());
    }

    static void loose(ServerPlayer player, int charge) {
        var a = action(player);
        a.bowTick = player.level().getGameTime();
        a.bowPower = BowItem.getPowerForTime(Math.max(charge, 0));
    }

    static void launched(ServerPlayer player, Projectile projectile) {
        if (projectile.level().isClientSide()) return;
        var a = action(player);
        long tick = player.level().getGameTime();
        if (tick != a.volleyTick) {
            a.volleyTick = tick;
            a.volley = new HashSet<>();
            a.marked = new boolean[1];
        }
        ItemStack held = player.isUsingItem() ? player.getUseItem() : player.getMainHandItem();
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType()).toString();
        float cost;
        boolean continuous = false;
        if (projectile instanceof ThrownTrident || TRIDENTS.contains(id)) cost = 20;
        else if (id.equals("mhera:laser_bullet")) cost = 12;
        else if (id.equals("cataclysm:laser_beam")) {
            cost = CatPoisePower.LASER.first;
            continuous = true;
        } else if (projectile instanceof AbstractArrow arrow) {
            if (PoiseHits.fromCrossbow(arrow)) cost = 16;
            else if (a.bowTick == tick) cost = 12 * a.bowPower;
            else if (held.getItem() instanceof CrossbowItem) cost = 16;
            else if (held.getItem() instanceof BowItem)
                cost = 12 * Math.min(1, (float) arrow.getDeltaMovement().length() / 3);
            else cost = 12;
        } else if (held.getItem() instanceof CrossbowItem) cost = 16;
        else
            cost =
                    switch (PoiseWeapon.id(held)) {
                        case "mhera:mining_laser",
                                "aether:cloud_staff",
                                "iceandfire:pixie_wand",
                                "iceandfire:lich_staff",
                                "twilightforest:twilight_scepter",
                                "twilightforest:ice_bomb" ->
                                12;
                        case "iceandfire:tide_trident" -> 20;
                        default -> 8;
                    };
        SHOTS.put(
                projectile,
                new Shot(
                        player.getUUID(),
                        PoiseWeapon.battle(player),
                        cost,
                        continuous,
                        a.volley,
                        new HashSet<>(),
                        player.position(),
                        projectile instanceof AbstractArrow arrow
                                && !(projectile instanceof ThrownTrident)
                                && !TRIDENTS.contains(id)
                                && !ManualProjectiles.returned(projectile)
                                && (PoiseHits.fromCrossbow(arrow)
                                        || held.getItem() instanceof CrossbowItem
                                        || a.bowTick == tick && a.bowPower >= 1),
                        a.marked));
    }

    private static void ranged(
            Mob target, ServerPlayer player, Projectile projectile, DamageSource source) {
        Shot shot = SHOTS.get(projectile);
        if (shot == null || !shot.owner().equals(player.getUUID())) {
            // Reloaded projectiles and genuine reflected shots may have no original launch event.
            if (projectile.getOwner() != player) return;
            launched(player, projectile);
            shot = SHOTS.get(projectile);
        }
        if (shot == null) return;
        if (projectile instanceof ThrownTrident
                && source.is(EpicFightDamageTypeTags.WEAPON_INNATE)) {
            if (shot.recalled().add(target.getUUID())) PoiseCombat.reduce(target, player, 28);
            return;
        }
        if (!shot.impacts().add(target.getUUID())) return;
        boolean far = shot.origin.distanceToSqr(target.position()) >= 25;
        boolean mark = shot.bow && far && !shot.marked[0] && PoiseTargets.eligible(target, player);
        if (mark) shot.marked[0] = true;
        boolean mirror = ManualProjectiles.returned(projectile);
        ManualCombat.ranged(
                player,
                target,
                projectile,
                mark && !mirror,
                far && !mirror,
                shot.battle(),
                mirror ? Math.min(8, shot.cost()) : shot.cost(),
                shot.continuous());
    }

    static void spend(
            Mob target, ServerPlayer player, float cost, boolean sustained, boolean battle) {
        float amount = action(player).spend(target, cost, sustained, battle);
        if (amount > 0) PoiseCombat.reduce(target, player, amount);
    }

    static void hit(Mob target, DamageSource source) {
        if (!target.isAlive()
                || target.level().isClientSide()
                || source.is(EpicFightDamageTypeTags.EXECUTION)) return;
        long tick = target.level().getGameTime();
        var channel = CHANNEL.get();
        if (channel != null
                && channel.tick() == tick
                && channel.shooter().level() == target.level()
                && (channel.target() == null
                        ? source.is(DamageTypes.WITHER)
                        : channel.target() == target
                                && (source.is(DamageTypes.IN_FIRE)
                                        || source.is(DamageTypes.MAGIC)
                                        || source.is(DamageTypes.PLAYER_ATTACK)))) {
            spend(target, channel.shooter(), 4, true, PoiseWeapon.battle(channel.shooter()));
            return;
        }
        if (ManualStrike.landed(target, source) || CatPoise.hit(target, source)) return;
        Entity owner = source.getEntity();
        Entity direct = source.getDirectEntity();
        // Both supported versions invert the trident and its owner for the recall skill.
        if (owner instanceof ThrownTrident trident
                && direct instanceof ServerPlayer caller
                && source.is(EpicFightDamageTypeTags.WEAPON_INNATE)) {
            ranged(target, caller, trident, source);
            return;
        }
        if (!(owner instanceof ServerPlayer player) || player.level() != target.level()) return;
        if (direct instanceof Projectile projectile) {
            ranged(target, player, projectile, source);
            return;
        }
        if (direct != player) return;
        String damage =
                source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
        if (damage.equals("cataclysm:shredder") || damage.equals("twilightforest:lifedrain")) {
            float cost = damage.equals("cataclysm:shredder") ? CatPoisePower.SAW.first : 4;
            spend(target, player, cost, true, PoiseWeapon.battle(player));
            return;
        }
        if (!source.is(DamageTypes.PLAYER_ATTACK)
                && !(source instanceof EpicFightDamageSource
                        && source.is(DamageTypes.LIGHTNING_BOLT))) return;
        if (!SOURCES.computeIfAbsent(source, s -> new HashSet<>()).add(target.getUUID())) return;
        var a = action(player);
        boolean battle = PoiseWeapon.battle(player);
        var patch = PoiseWeapon.patch(player);
        EpicFightDamageSource epic =
                source instanceof EpicFightDamageSource ef
                        ? ef
                        : patch == null ? null : patch.getEpicFightDamageSource();
        ItemStack used =
                epic != null && !epic.getUsedItem().isEmpty()
                        ? epic.getUsedItem()
                        : player.getMainHandItem();
        CatPoise.melee(player, target, used);
        var weapon =
                a.swingTick == tick && a.weapon != null
                        ? a.weapon
                        : PoiseWeapon.profile(player, used);
        if (!battle || epic == null || patch == null) {
            float cooldown = a.swingTick == tick ? a.cooldown : player.getAttackStrengthScale(.5f);
            PoiseCombat.reduce(
                    target, player, battle ? weapon.combat("", 0, 0) : weapon.mining(cooldown));
            return;
        }
        var anim = epic.getAnimation();
        var id = anim.registryName();
        String motion =
                id != null
                                && id.getNamespace().equals("epicfight")
                                && id.getPath().startsWith("biped/")
                        ? id.getPath().substring(6)
                        : "";
        int phase = 0;
        if (anim.get() instanceof AttackAnimation attack && attack.phases.length > 1) {
            var playback = patch.getAnimator().getPlayerFor(anim);
            float time =
                    playback.getAnimation().get().isLinkAnimation() ? 0 : playback.getElapsedTime();
            phase = Math.min(attack.phases.length - 1, attack.getPhaseOrderByTime(time));
        }
        if (motion.equals("skill/wrathful_lighting")) {
            if (!source.is(DamageTypes.LIGHTNING_BOLT)) return;
            phase = 0;
        }
        if (id != null && id.equals(a.animation)) {
            if (!a.contacts.add(new Contact(target.getUUID(), phase))) return;
            if (a.gauntlet && weapon == PoisePower.BARE) weapon = PoisePower.FIST;
        }
        int charge = motion.equals("skill/steel_whirlwind") ? PoiseHits.charge(patch) : 0;
        if (BossCatalog.enabled(target)) BossBattle.finalSwing(weapon.finisher(motion, phase));
        boolean ground =
                motion.startsWith("combat/")
                        && (motion.contains("_auto") || motion.endsWith("_sheath_auto"));
        ManualCombat.melee(
                player,
                target,
                weapon.combat(motion, phase, charge),
                ground,
                weapon.finisher(motion, phase));
    }
}
