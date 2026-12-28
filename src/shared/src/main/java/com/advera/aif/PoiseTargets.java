package com.advera.aif;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Shared rules for target selection, the HUD and authoritative server eligibility. */
public final class PoiseTargets {
    private PoiseTargets() {}

    private static final Set<String> RESERVED =
            Set.of(
                    "minecraft:wither",
                    "minecraft:ender_dragon",
                    "twilightforest:naga",
                    "twilightforest:lich",
                    "twilightforest:minoshroom",
                    "twilightforest:hydra",
                    "twilightforest:knight_phantom",
                    "twilightforest:ur_ghast",
                    "twilightforest:alpha_yeti",
                    "twilightforest:snow_queen",
                    "twilightforest:plateau_boss",
                    "aether:slider",
                    "aether:valkyrie_queen",
                    "aether:sun_spirit",
                    "cataclysm:ignis",
                    "cataclysm:netherite_monstrosity",
                    "cataclysm:ender_guardian",
                    "cataclysm:the_harbinger",
                    "cataclysm:the_leviathan",
                    "cataclysm:ancient_remnant",
                    "cataclysm:maledictus",
                    "cataclysm:scylla",
                    "cataclysm:amethyst_crab",
                    "cataclysm:aptrgangr",
                    "cataclysm:clawdian",
                    "cataclysm:coral_golem",
                    "cataclysm:coralssus",
                    "cataclysm:ender_golem",
                    "cataclysm:ignited_berserker",
                    "cataclysm:ignited_revenant",
                    "cataclysm:kobolediator",
                    "cataclysm:the_prowler",
                    "cataclysm:wadjet",
                    "iceandfire:fire_dragon",
                    "iceandfire:ice_dragon",
                    "iceandfire:lightning_dragon",
                    "iceandfire:hydra",
                    "iceandfire:cyclops",
                    "iceandfire:gorgon",
                    "iceandfire:sea_serpent",
                    "iceandfire:myrmex_queen",
                    "iceandfire:dread_queen");
    private static final Set<TagKey<EntityType<?>>> EXCLUDED =
            Set.of(
                    tag("c:bosses"),
                    tag("forge:bosses"),
                    tag("minecraft:bosses"),
                    tag("aif:poise_excluded"));

    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(name));
    }

    private static String key(Mob target) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString();
    }

    static boolean excluded(Mob mob) {
        if (mob.getType().is(tag("aif:poise_excluded"))) return true;
        int id = BossCatalog.id(mob);
        if (id != 0) return BossCatalog.friendly(mob, id);
        if (RESERVED.contains(key(mob))) return true;
        for (var tag : EXCLUDED) if (mob.getType().is(tag)) return true;
        return false;
    }

    /** Size of this individual, sampled before the first successful attack. */
    public static int maximum(Mob mob) {
        return switch (key(mob)) {
            case "twilightforest:death_tome", "aether:zephyr" -> 60;
            case "aether:sentry" -> 100;
            default -> PoiseState.size(mob.getBbWidth(), mob.getBbHeight());
        };
    }

    /** Only hostile, living opponents participate. Never use mob category to infer boss status. */
    public static boolean eligible(Mob mob, Player player) {
        if (player == null
                || !player.isAlive()
                || player.isSpectator()
                || mob.level() != player.level()
                || !mob.isAlive()
                || mob.isRemoved()
                || mob.isInvulnerable()
                || excluded(mob)
                || player.isAlliedTo(mob)
                || mob.isAlliedTo(player)) return false;
        if (mob instanceof OwnableEntity owned && owned.getOwnerUUID() != null) {
            var owner = owned.getOwner();
            if (player.getUUID().equals(owned.getOwnerUUID())
                    || owner instanceof Player
                    || owner != null && owner.isAlliedTo(player)) return false;
        }
        int id = BossCatalog.id(mob);
        if (id != 0 && !BossCatalog.juvenile(mob, id)) {
            if (mob.level().getEntity(mob.getId()) != mob) return false;
            return id != 38 || mob.getTarget() instanceof Player || mob.isAggressive();
        }
        if (mob instanceof NeutralMob neutral)
            return mob.getTarget() instanceof Player
                    || neutral.isAngryAt(player)
                    || mob.isAggressive();
        return mob instanceof Enemy
                || mob.getType().getCategory() == MobCategory.MONSTER
                || mob.getTarget() instanceof Player
                || mob.isAggressive()
                || (Fighters.managed(mob.getType())
                        && !key(mob).equals("twilightforest:loyal_zombie"));
    }

    /**
     * Defer a break until the original capture has released any player. Jockeys may stay mounted.
     */
    public static boolean safe(Mob mob) {
        return !(mob.getVehicle() instanceof Player)
                && mob.getPassengers().stream().noneMatch(e -> e instanceof Player);
    }

    /** Both the simulated swimming approach and the HUD use the same submerged boss types. */
    public static boolean aquatic(Mob mob, int id) {
        return mob.isInWater()
                && switch (id) {
                    case 16, 19, 23, 24, 25, 30, 32, 36 -> true;
                    default -> false;
                };
    }

    /** A swimmer can execute an immersed opponent. Dry jump attacks stay ordinary attacks. */
    public static boolean supported(Player actor, Mob mob) {
        return actor.onGround() || actor.isInWater() && mob.isInWater();
    }

    /**
     * Measure reach to the visible hitbox, so large enemies never require walking into the model.
     */
    public static boolean inReach(Player player, Mob mob) {
        if (!mob.isAlive() || player.level() != mob.level() || mob.isInvisibleTo(player))
            return false;
        var box = mob.getBoundingBox();
        var eye = player.getEyePosition();
        var point =
                new Vec3(
                        Mth.clamp(eye.x, box.minX, box.maxX),
                        Mth.clamp(eye.y, box.minY, box.maxY),
                        Mth.clamp(eye.z, box.minZ, box.maxZ));
        var delta = point.subtract(eye);
        double range = Math.min(2.8, PoisePlatform.reach(player));
        if (delta.lengthSqr() > range * range || !ExecutionReach.ordinary(player, mob))
            return false;
        Vec3 look = player.getLookAngle();
        return (delta.lengthSqr() < .04
                        || look.dot(delta.normalize()) >= .7071067
                        || box.clip(eye, eye.add(look.scale(range))).isPresent())
                && player.hasLineOfSight(mob);
    }
}
