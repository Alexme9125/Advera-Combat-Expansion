package com.advera.aif;

/** Base poise values. Chain entries describe animations, not damage events or collider counts. */
enum PoisePower {
    BARE("fist", 5, 6, 13),
    FIST("fist", 9, 12, 23),
    DAGGER("dagger", 8, 10, 21),
    DUAL_DAGGER("dual_dagger", 7, 8, 9, 28),
    SWORD("sword", 14, 18, 38),
    DUAL_SWORD("dual_sword", 12, 16, 34),
    KATANA("katana", 12, 16, 32),
    LONGSWORD("longsword", 20, 24, 48),
    TACHI("katana", 21, 25, 50),
    SPEAR("spear", 32),
    TWO_HAND_SPEAR("spear", 21, 43),
    TRIDENT("spear", 17, 20, 41),
    AXE("axe", 28, 56),
    HAMMER("hammer", 36, 68),
    GREATSWORD("greatsword", 40, 80),
    TOOL("tool", 14, 28),
    ENERGY("energy", 14, 18, 38),
    GLASS("glass", 14, 18, 38),
    OTHER(null, 5);

    final String execution;
    private final int[] chain;

    PoisePower(String execution, int... chain) {
        this.execution = execution;
        this.chain = chain;
    }

    float mining(float strength) {
        return chain[0] * .5f * Math.min(1, Math.max(strength, 0));
    }

    float combat(String motion, int phase, int chargeTicks) {
        // Special skills take precedence over the weapon's normal attack.
        return switch (motion) {
            case "skill/sweeping_edge" -> 72;
            case "skill/dancing_edge" -> phase == 0 ? 16 : phase == 1 ? 20 : 40;
            case "skill/eviscerate_first" -> 16;
            case "skill/eviscerate_second" -> 40;
            case "skill/blade_rush_combo1",
                    "skill/blade_rush_combo2",
                    "skill/blade_rush_combo3",
                    "skill/rushing_tempo1",
                    "skill/rushing_tempo2",
                    "skill/rushing_tempo3" ->
                    24;
            case "skill/relentless_combo" -> phase < 7 ? 5 : 33;
            case "skill/heartpiercer" -> phase == 0 ? 16 : phase == 1 ? 18 : 36;
            case "skill/grasping_spire_first" -> 28;
            case "skill/grasping_spire_second" -> 52;
            case "skill/the_guillotine" -> 96;
            case "skill/steel_whirlwind" ->
                    (phase < 2 ? 1 : 2) * (25 + 5 * Math.min(30, Math.max(0, chargeTicks)) / 30f);
            case "skill/sharp_stab" -> 64;
            case "skill/battojutsu", "skill/battojutsu_dash" -> 78;
            case "skill/tsunami", "skill/tsunami_reinforced" -> 60;
            case "skill/wrathful_lighting" -> 24;
            case "combat/uchigatana_sheath_auto" -> 30;
            case "combat/dagger_dual_auto4" -> phase == 0 ? 10 : 18;
            // Epic Fight registers the second tool swing as sword_auto4.
            case "combat/sword_auto4" -> TOOL.chain[1];
            default -> basic(motion);
        };
    }

    boolean finisher(String motion, int phase) {
        if (!motion.startsWith("combat/")) return false;
        if (motion.contains("dagger_dual_auto4")) return phase >= 1;
        if (motion.contains("sword_dual_auto")
                || motion.contains("sword_auto")
                || motion.contains("uchigatana_sheath_auto"))
            return motion.endsWith("3") || motion.endsWith("4");
        return motion.endsWith("_auto" + chain.length);
    }

    private float basic(String motion) {
        if (!motion.startsWith("combat/")) return chain[0];
        // Powered-down sabers retain a three-segment sword animation. Delay the tool
        // finisher until that actual combo ends, even when wielding two blades.
        if (this == TOOL
                && (motion.startsWith("combat/sword_auto")
                        || motion.startsWith("combat/sword_dual_auto")))
            return motion.endsWith("3") ? 28 : 14;
        if ((this == ENERGY || this == SWORD || this == GLASS)
                && motion.startsWith("combat/sword_dual_")) return DUAL_SWORD.basic(motion);
        if (motion.endsWith("_dash")) return chain[0] * 1.25f;
        if (motion.endsWith("_airslash")) return chain[0] * 1.5f;
        int i = motion.endsWith("_auto3") ? 2 : motion.endsWith("_auto2") ? 1 : 0;
        return i < chain.length ? chain[i] : chain[0];
    }
}
