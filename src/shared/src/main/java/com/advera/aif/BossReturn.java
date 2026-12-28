package com.advera.aif;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Epic Fight's melee collider normally drops nonliving projectiles. Let the native projectile
 * decide the result of one aimed contact, including the distinction between a bolt and a bomb.
 */
final class BossReturn {
    private BossReturn() {}

    static void strike(ServerPlayer actor) {
        if (actor.isSpectator() || !actor.isAlive()) return;
        Vec3 from = actor.getEyePosition();
        double reach = Math.min(3.25, PoisePlatform.reach(actor));
        var obstruction = actor.pick(reach, 1, false);
        if (obstruction.getType() == HitResult.Type.BLOCK)
            reach = Math.min(reach, obstruction.getLocation().distanceTo(from));
        Vec3 end = from.add(actor.getLookAngle().scale(reach));
        Projectile pick = null;
        double best = reach * reach;
        for (var shot :
                actor.level()
                        .getEntitiesOfClass(
                                Projectile.class, actor.getBoundingBox().inflate(reach + .8))) {
            if (ManualProjectiles.spent(shot) || !shot.isAlive() || shot.getOwner() == actor)
                continue;
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).toString();
            boolean compatible =
                    switch (id) {
                        case "aether:ice_crystal",
                                "aether:thunder_crystal",
                                "twilightforest:lich_bolt",
                                "twilightforest:lich_bomb",
                                "twilightforest:hydra_mortar",
                                "cataclysm:ignis_abyss_fireball" ->
                                true;
                        case "minecraft:fireball", "twilightforest:ur_ghast_fireball" ->
                                shot.getOwner() instanceof net.minecraft.world.entity.Mob m
                                        && BossCatalog.id(m) == 6;
                        default -> false;
                    };
            if (!compatible || !actor.hasLineOfSight(shot)) continue;
            var box = shot.getBoundingBox().inflate(.46);
            var impact = box.contains(from) ? from : box.clip(from, end).orElse(null);
            if (impact == null || impact.distanceToSqr(from) > best) continue;
            pick = shot;
            best = impact.distanceToSqr(from);
        }
        if (pick != null
                && pick.hurt(actor.damageSources().playerAttack(actor), 1)
                && Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_RETURN] player={} projectile={} id={}",
                    actor.getId(),
                    BuiltInRegistries.ENTITY_TYPE.getKey(pick.getType()),
                    pick.getId());
    }
}
