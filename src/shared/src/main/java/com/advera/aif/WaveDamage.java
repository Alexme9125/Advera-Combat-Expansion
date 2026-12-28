package com.advera.aif;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** The wave and the actual swing must not replace each other's hurt cooldown. */
final class WaveDamage {
    // Epic Fight exposes this field publicly on both loaders. The shipping Forge jar
    // uses the SRG name, whereas Forge development and NeoForge use Mojang names.
    private static final VarHandle LAST_HURT = lastHurt();

    private WaveDamage() {}

    private static VarHandle lastHurt() {
        for (String key : new String[] {"lastHurt", "f_20898_"}) {
            try {
                return MethodHandles.publicLookup()
                        .findVarHandle(LivingEntity.class, key, float.class);
            } catch (NoSuchFieldException | IllegalAccessException unavailable) {
                // Try the other runtime name.
            }
        }
        Fighters.LOG.warn("[aif] Cannot preserve lastHurt. Using standard magic damage cooldown.");
        return null;
    }

    static void hit(LivingEntity victim, ServerPlayer owner) {
        // No direct melee attacker: an arcane-strike enchantment must not proc again.
        var magic = owner.damageSources().indirectMagic(null, owner);
        if (LAST_HURT == null) {
            victim.hurt(magic, 4f);
            return;
        }
        int timer = victim.invulnerableTime;
        float previous = (float) LAST_HURT.get(victim);
        try {
            victim.invulnerableTime = 0;
            victim.hurt(magic, 4f);
        } finally {
            LAST_HURT.set(victim, previous);
            victim.invulnerableTime = timer;
        }
    }
}
