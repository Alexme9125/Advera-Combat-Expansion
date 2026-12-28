package com.advera.aif;

/** Standalone Java 17 checks. Uses the same strike and volley rules as the game. */
public final class PoisePowerCheck {
    private PoisePowerCheck() {}

    private static void check(String label, float expected, float actual) {
        if (Float.compare(expected, actual) != 0)
            throw new AssertionError(label + " expected " + expected + ", got " + actual);
    }

    private static void chain(PoisePower power, String animation, int... expected) {
        for (int i = 0; i < expected.length; i++) {
            String id = "combat/" + animation + (expected.length == 1 ? "" : i + 1);
            check(id, expected[i], power.combat(id, 0, 0));
        }
        check(animation + " mining", expected[0] * .5f, power.mining(1));
        check(animation + " partial", expected[0] * .125f, power.mining(.25f));
    }

    private static void skill(String animation, int... expected) {
        for (int i = 0; i < expected.length; i++)
            check(animation, expected[i], PoisePower.SWORD.combat("skill/" + animation, i, 0));
    }

    /** Verifies declared combos, per-contact skill values and rolling ranged limits. */
    public static void main(String[] args) {
        chain(PoisePower.BARE, "fist_auto", 5, 6, 13);
        chain(PoisePower.FIST, "fist_auto", 9, 12, 23);
        chain(PoisePower.SWORD, "sword_auto", 14, 18, 38);
        chain(PoisePower.ENERGY, "sword_auto", 14, 18, 38);
        chain(PoisePower.DUAL_SWORD, "sword_dual_auto", 12, 16, 34);
        chain(PoisePower.DAGGER, "dagger_auto", 8, 10, 21);
        chain(PoisePower.DUAL_DAGGER, "dagger_dual_auto", 7, 8, 9, 10);
        check(
                "dual dagger's second contact",
                18,
                PoisePower.DUAL_DAGGER.combat("combat/dagger_dual_auto4", 1, 0));
        chain(PoisePower.KATANA, "uchigatana_auto", 12, 16, 32);
        check("sheathed", 30, PoisePower.KATANA.combat("combat/uchigatana_sheath_auto", 0, 0));
        chain(PoisePower.LONGSWORD, "longsword_liechtenauer_auto", 20, 24, 48);
        chain(PoisePower.TACHI, "tachi_auto", 21, 25, 50);
        chain(PoisePower.SPEAR, "spear_onehand_auto", 32);
        chain(PoisePower.TWO_HAND_SPEAR, "spear_twohand_auto", 21, 43);
        chain(PoisePower.TRIDENT, "trident_auto", 17, 20, 41);
        chain(PoisePower.AXE, "axe_auto", 28, 56);
        chain(PoisePower.HAMMER, "axe_auto", 36, 68);
        chain(PoisePower.GREATSWORD, "greatsword_auto", 40, 80);
        chain(PoisePower.TOOL, "axe_auto", 14, 28);
        check("tool alias", 28, PoisePower.TOOL.combat("combat/sword_auto4", 0, 0));
        check("idle saber second", 14, PoisePower.TOOL.combat("combat/sword_auto2", 0, 0));
        check("idle saber finish", 28, PoisePower.TOOL.combat("combat/sword_auto3", 0, 0));
        check("dual energy swords", 34, PoisePower.ENERGY.combat("combat/sword_dual_auto3", 0, 0));
        check("dash", 17.5f, PoisePower.SWORD.combat("combat/sword_dash", 0, 0));
        check("jump", 21, PoisePower.SWORD.combat("combat/sword_airslash", 0, 0));
        check("mount", 14, PoisePower.SWORD.combat("combat/sword_mount_attack", 0, 0));
        check("unrecognized attack", 14, PoisePower.SWORD.combat("", 2, 0));
        check("unknown item", 5, PoisePower.OTHER.combat("", 2, 0));
        skill("sweeping_edge", 72);
        skill("dancing_edge", 16, 20, 40);
        skill("the_guillotine", 96);
        skill("eviscerate_first", 16);
        skill("eviscerate_second", 40);
        skill("relentless_combo", 5, 5, 5, 5, 5, 5, 5, 33);
        skill("heartpiercer", 16, 18, 36);
        skill("grasping_spire_first", 28);
        skill("grasping_spire_second", 52);
        skill("steel_whirlwind", 25, 25, 50);
        check("full charge", 60, PoisePower.GREATSWORD.combat("skill/steel_whirlwind", 2, 30));
        check("charge cap", 30, PoisePower.GREATSWORD.combat("skill/steel_whirlwind", 1, 60));
        check(
                "partial charge",
                27.5f,
                PoisePower.GREATSWORD.combat("skill/steel_whirlwind", 0, 15));
        skill("sharp_stab", 64);
        skill("battojutsu", 78);
        skill("battojutsu_dash", 78);
        skill("tsunami", 60);
        skill("tsunami_reinforced", 60);
        skill("wrathful_lighting", 24);
        for (int i = 1; i <= 3; i++) {
            skill("blade_rush_combo" + i, 24);
            skill("rushing_tempo" + i, 24);
        }

        int poise = 240;
        for (int i = 1; i <= 11; i++) {
            poise -= (int) PoisePower.SWORD.combat("combat/sword_auto" + ((i - 1) % 3 + 1), 0, 0);
            if (i == 4) check("first node", 156, poise);
            if (i == 8) check("second node", 68, poise);
            if (i == 11) check("break", -2, poise);
        }
        var ranged = new PoiseVolley();
        check("arrow", 12, ranged.take(0, 12, false, true));
        check("crossbow capped", 8, ranged.take(2, 16, false, true));
        check("mode switch", 0, ranged.take(19, 20, false, false));
        check("first expiry", 6, ranged.take(20, 20, false, false));
        check("second expiry", 8, ranged.take(22, 20, false, true));
        check("idle then attack", 20, ranged.take(42, 20, false, true));
        var sustained = new PoiseVolley();
        for (int i = 0; i < 80; i++) {
            check("channel tick " + i, i % 5 == 0 ? 4 : 0, sustained.take(i, 4, true, true));
        }
        check("mining projectile", 10, new PoiseVolley().take(0, 20, false, false));
    }
}
