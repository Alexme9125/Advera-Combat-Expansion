package com.advera.aif;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Mob;

/** Stable numbers match the design index in spec/bosses. No optional mod class is linked. */
public final class BossCatalog {
    private static final Map<String, Integer> IDS = new HashMap<>();

    static {
        IDS.put("twilightforest:naga", 1);
        IDS.put("twilightforest:lich", 2);
        IDS.put("twilightforest:minoshroom", 3);
        IDS.put("twilightforest:hydra", 4);
        IDS.put("twilightforest:knight_phantom", 5);
        IDS.put("twilightforest:ur_ghast", 6);
        IDS.put("twilightforest:alpha_yeti", 7);
        IDS.put("twilightforest:snow_queen", 8);
        IDS.put("aether:slider", 9);
        IDS.put("aether:valkyrie_queen", 10);
        IDS.put("aether:sun_spirit", 11);
        IDS.put("cataclysm:netherite_monstrosity", 12);
        IDS.put("cataclysm:ender_guardian", 13);
        IDS.put("cataclysm:ignis", 14);
        IDS.put("cataclysm:the_harbinger", 15);
        IDS.put("cataclysm:the_leviathan", 16);
        IDS.put("cataclysm:ancient_remnant", 17);
        IDS.put("cataclysm:maledictus", 18);
        IDS.put("cataclysm:scylla", 19);
        IDS.put("cataclysm:ender_golem", 20);
        IDS.put("cataclysm:ignited_revenant", 21);
        IDS.put("cataclysm:ignited_berserker", 22);
        IDS.put("cataclysm:amethyst_crab", 23);
        IDS.put("cataclysm:coral_golem", 24);
        IDS.put("cataclysm:coralssus", 25);
        IDS.put("cataclysm:the_prowler", 26);
        IDS.put("cataclysm:kobolediator", 27);
        IDS.put("cataclysm:wadjet", 28);
        IDS.put("cataclysm:aptrgangr", 29);
        IDS.put("cataclysm:clawdian", 30);
        IDS.put("iceandfire:fire_dragon", 31);
        IDS.put("iceandfire:ice_dragon", 32);
        IDS.put("iceandfire:lightning_dragon", 33);
        IDS.put("iceandfire:cyclops", 34);
        IDS.put("iceandfire:gorgon", 35);
        IDS.put("iceandfire:sea_serpent", 36);
        IDS.put("iceandfire:hydra", 37);
        IDS.put("iceandfire:myrmex_queen", 38);
    }

    private BossCatalog() {}

    /** Encounter number, or zero for an unsupported entity. */
    public static int id(Mob mob) {
        return IDS.getOrDefault(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString(), 0);
    }

    /** Growth stage used only for Ice and Fire dragons. */
    public static int stage(Mob mob) {
        return BossAccess.num(mob, "getDragonStage", 3);
    }

    static boolean juvenile(Mob mob, int id) {
        return id >= 31 && id <= 33 && stage(mob) < 3;
    }

    public static boolean enabled(Mob mob) {
        int i = id(mob);
        return i > 0 && !juvenile(mob, i);
    }

    static boolean friendly(Mob m, int id) {
        return (id >= 31
                        && id <= 33
                        && (BossAccess.bool(m, "isModelDead")
                                || BossAccess.bool(m, "isTame")
                                || BossAccess.bool(m, "isTamed")
                                || BossAccess.bool(m, "isMobDead")))
                || id == 2 && BossAccess.bool(m, "isShadowClone")
                || id == 38 && BossAccess.num(m, "getGrowthStage", 2) < 2;
    }

    static BossProfile profile(Mob m, int id) {
        return BossProfile.of(
                id,
                id >= 31 && id <= 33 ? stage(m) : 0,
                m.getMaxHealth(),
                id == 36 && BossAccess.bool(m, "isAncient"));
    }
}
