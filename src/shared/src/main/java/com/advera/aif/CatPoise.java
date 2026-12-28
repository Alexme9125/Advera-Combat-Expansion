package com.advera.aif;

import static com.advera.aif.CatPoisePower.*;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;

/** Server-side attribution of native Cataclysm effects. Never attacks, spawns or moves entities. */
public final class CatPoise {
    private CatPoise() {}

    private static final Map<Entity, Cast> EFFECTS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Cast> CHARGES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Cast> RUSHES = new WeakHashMap<>();
    private static final Map<ServerPlayer, Left> LEFT = new WeakHashMap<>();
    private static final ArrayDeque<Frame> ACTIVE = new ArrayDeque<>();

    private record Frame(Entity subject, Cast cast) {}

    private record Left(long tick, Set<UUID> contacts) {}

    private static final class Cast {
        final WeakReference<ServerPlayer> owner;
        final CatPoisePower skill;
        final boolean battle;
        final long start;
        final float scale;
        final Set<UUID> melee;
        final Map<UUID, Limit> targets = new HashMap<>();

        Cast(ServerPlayer player, CatPoisePower skill, float scale) {
            owner = new WeakReference<>(player);
            this.skill = skill;
            this.scale = scale;
            battle = PoiseWeapon.battle(player);
            start = player.level().getGameTime();
            melee = skill == SAND || skill == TENDON ? contacts(player) : Set.of();
        }

        void apply(Mob target, ServerPlayer player) {
            if (owner.get() != player
                    || melee.contains(target.getUUID())
                    || !PoiseTargets.eligible(target, player)) return;
            float cost =
                    targets.computeIfAbsent(target.getUUID(), key -> new Limit())
                                    .take(skill, target.level().getGameTime())
                            * scale;
            if (cost <= 0) return;
            if (skill.ranged) PoiseDamage.spend(target, player, cost, false, battle);
            else PoiseCombat.reduce(target, player, battle ? cost : cost * .5f);
        }
    }

    static void clear() {
        ACTIVE.clear();
        LEFT.clear();
        EFFECTS.clear();
        CHARGES.clear();
        RUSHES.clear();
        guard = null;
    }

    private static Set<UUID> contacts(ServerPlayer player) {
        long now = player.level().getGameTime();
        Left left = LEFT.get(player);
        if (left == null || left.tick != now) {
            left = new Left(now, new HashSet<>());
            LEFT.put(player, left);
        }
        return left.contacts;
    }

    // hurtEnemy can run on either side of the damage event. The cast shares this mutable set.
    static void melee(ServerPlayer player, Mob mob, ItemStack used) {
        if (left(used) || left(player.getMainHandItem()) || left(player.getOffhandItem()))
            contacts(player).add(mob.getUUID());
    }

    private static boolean left(ItemStack stack) {
        return switch (PoiseWeapon.id(stack)) {
            case "cataclysm:ancient_spear", "cataclysm:tidal_claws" -> true;
            default -> false;
        };
    }

    /** Resolves only the Cataclysm namespace, even if an add-on reuses an item's path. */
    public static String path(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && id.getNamespace().equals("cataclysm") ? id.getPath() : "";
    }

    /**
     * Observes one synchronous native call. Only an actual effect or damage can spend its budget.
     */
    public static void begin(LivingEntity actor, ItemStack stack, int remaining) {
        if (!(actor instanceof ServerPlayer player)) return;
        var skill = action(path(stack), player.isShiftKeyDown(), player.getXRot());
        int held = Math.max(0, PoiseHits.duration(stack, player) - remaining);
        float scale = skill == BOW || skill == DESERT ? BowItem.getPowerForTime(held) : 1;
        Cast cast = skill == null ? null : new Cast(player, skill, scale);
        ACTIVE.push(new Frame(actor, cast));
        if (skill == RUSH && held > 0) RUSHES.put(player, cast);
        if (!player.isFallFlying() && (skill == SHIELD_RUSH || skill == CHARGE && held >= 20))
            CHARGES.put(player, cast);
    }

    /** The shockwave is independent of whether the later charge is released. */
    public static void pulse(LivingEntity actor) {
        if (actor instanceof ServerPlayer player)
            ACTIVE.push(new Frame(actor, new Cast(player, PULSE, 1)));
    }

    /** A successful brand application is the native gauntlet's non-damaging impact. */
    static void brand(Mob mob) {
        Cast cast = current();
        if (cast != null && cast.skill == PULSE) {
            ServerPlayer player = cast.owner.get();
            if (player != null) cast.apply(mob, player);
        }
    }

    /** Binds the delayed charge/rush tick to the item that started it, including after a swap. */
    public static void charge(LivingEntity actor, boolean rush) {
        if (!(actor instanceof ServerPlayer player)) return;
        var map = rush ? RUSHES : CHARGES;
        Cast cast = map.get(player);
        if (cast != null && player.level().getGameTime() - cast.start > (rush ? 32 : 12)) {
            map.remove(player);
            cast = null;
        }
        ACTIVE.push(new Frame(actor, cast));
    }

    /** Shares the original cast with secondary entities produced during a native impact. */
    public static void effect(Entity entity) {
        if (!entity.level().isClientSide()) ACTIVE.push(new Frame(entity, EFFECTS.get(entity)));
    }

    /** Ends a synchronous call without losing the parent of a nested effect. */
    public static void end(Entity subject) {
        if (subject != null
                && !subject.level().isClientSide()
                && !ACTIVE.isEmpty()
                && ACTIVE.peek().subject == subject) ACTIVE.pop();
    }

    private static Cast current() {
        return ACTIVE.isEmpty() ? null : ACTIVE.peek().cast;
    }

    static boolean spawned(Entity effect) {
        Cast cast = current();
        if (cast == null) return false;
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(effect.getType());
        if (!(cast.skill == BOW && effect instanceof AbstractArrow)
                && !(id != null
                        && id.getNamespace().equals("cataclysm")
                        && cast.skill.accepts(id.getPath()))) return false;
        if (effect instanceof Projectile projectile
                && projectile.getOwner() != null
                && projectile.getOwner() != cast.owner.get()) return false;
        EFFECTS.put(effect, cast);
        ServerPlayer owner = cast.owner.get();
        if (owner != null) CatActions.spawned(owner, cast.skill);
        return true;
    }

    static boolean hit(Mob target, DamageSource source) {
        Entity direct = source.getDirectEntity();
        Cast cast = direct == null ? null : EFFECTS.get(direct);
        if (cast != null) {
            ServerPlayer player = cast.owner.get();
            if (player != null
                    && (source.getEntity() == player
                            || source.getEntity() == direct
                            || source.getEntity() == null)) cast.apply(target, player);
            return true;
        }
        cast = current();
        if (cast == null
                || !(source.getEntity() instanceof ServerPlayer player)
                || direct != player
                || cast.owner.get() != player) return false;
        boolean matched =
                switch (cast.skill) {
                    case ANNIHILATOR, RUSH -> source.is(DamageTypes.MOB_ATTACK);
                    case INFERNAL_FORGE -> source.is(DamageTypes.PLAYER_ATTACK);
                    case CHARGE, SHIELD_RUSH -> source.is(DamageTypes.MOB_PROJECTILE);
                    case VORTEX, INCINERATOR, IMMOLATOR -> source.is(DamageTypeTags.IS_EXPLOSION);
                    default -> false;
                };
        if (matched) cast.apply(target, player);
        return matched;
    }

    // The two native counter windows differ across loaders. Both branches knock back exactly
    // the direct attacker during the shield event, including targets immune to the debuff.
    private static Guard guard;

    private static final class Guard {
        final Object event;
        final ServerPlayer player;
        final Mob mob;
        final String item;
        boolean counter;

        Guard(Object event, ServerPlayer player, Mob mob, String item) {
            this.event = event;
            this.player = player;
            this.mob = mob;
            this.item = item;
        }
    }

    static void blocking(Object event, ServerPlayer player, DamageSource source) {
        guard = null;
        if (!(source.getDirectEntity() instanceof Mob mob)) return;
        String item = path(player.getUseItem());
        if (item.equals("bulwark_of_the_flame") || item.equals("azure_sea_shield"))
            guard = new Guard(event, player, mob, item);
    }

    static void knocked(LivingEntity target) {
        if (guard != null && guard.mob == target) guard.counter = true;
    }

    static void blocked(Object event, boolean success) {
        Guard g = guard;
        if (g == null || g.event != event) return;
        guard = null;
        if (!success || !g.counter) return;
        CatActions.counter(g.player, g.item);
        CatPoisePower skill = g.item.equals("azure_sea_shield") ? SEA_COUNTER : FIRE_COUNTER;
        PoiseDamage.counter(g.player, g.mob, skill.first);
    }
}
