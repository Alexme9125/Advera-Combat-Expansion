package com.advera.aif;

import static com.advera.aif.CatPoisePower.*;

/** Pure Java checks for native branches, nested impacts and sustained fire. */
public final class CatPoiseCheck {
    private CatPoiseCheck() {}

    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }

    private static void route(String item, CatPoisePower normal, CatPoisePower alt, String entity) {
        check(action(item, false, 70) == normal, item);
        check(action(item, true, 70) == alt, item + " crouch");
        if (entity != null) check(normal.accepts(entity), item + " projectile");
    }

    public static void main(String[] args) {
        route("tidal_claws", TENDON, TENDON, "tidal_tentacle");
        route("ancient_spear", SAND, SAND, "sandstorm_projectile");
        route("gauntlet_of_guard", null, null, null);
        route("gauntlet_of_bulwark", CHARGE, null, "wall_watcher");
        route("bulwark_of_the_flame", null, SHIELD_RUSH, null);
        route("gauntlet_of_maelstrom", VORTEX, VORTEX, "void_vortex");
        route("soul_render", RUSH, SPIRAL, "phantom_halberd");
        route("the_annihilator", ANNIHILATOR, ANNIHILATOR, null);
        route("the_immolator", IMMOLATOR, IMMOLATOR, "flame_strike");
        route("the_incinerator", INCINERATOR, INCINERATOR, "flame_strike");
        route("void_forge", VOID_FORGE, VOID_FORGE, "void_rune");
        route("infernal_forge", INFERNAL_FORGE, INFERNAL_FORGE, null);
        route("void_core", CORE, CORE, "void_rune");
        check(action("void_core", false, 70.01f) == RING, "ring angle");
        route("coral_spear", SPEAR, SPEAR, "coral_spear");
        route("coral_bardiche", BARDICHE, BARDICHE, "coral_bardiche");
        route("brontes", BRONTES, BRONTES, "brontes");
        route("astrape", ASTRAPE, ASTRAPE, "lightning_spear");
        route("ceraunus", ANCHOR, WAVE, "player_ceraunus");
        route("cursed_bow", BOW, BOW, "phantom_arrow");
        route("wrath_of_the_desert", DESERT, DESERT, "cursed_sandstorm");
        route("wither_assault_shoulder_weapon", MISSILE, HOWITZER, "wither_missile");
        route("void_assault_shoulder_weapon", VOID_SHELL, VOID_SHELL, "void_howitzer");
        check(VOID_SHELL.accepts("void_rune") && !HOWITZER.accepts("void_rune"), "shell runes");
        check(WAVE.accepts("wave") && !ANCHOR.accepts("wave"), "waves");
        check(
                HOWITZER.accepts("wither_howitzer") && !MISSILE.accepts("wither_howitzer"),
                "grenade");
        check(BRONTES.accepts("spark") && ASTRAPE.accepts("lightning_storm"), "lightning");
        check(
                !TENDON.accepts("tidal_hook") && !PULSE.accepts("wall_watcher"),
                "unrelated controls");

        for (var skill : values()) {
            Limit victim = new Limit();
            int total = victim.take(skill, 100);
            check(total == skill.first, skill.name());
            check(victim.take(skill, 100) == 0, skill + " overlap");
            for (int tick = 101; tick < 300; tick++) {
                int next = victim.take(skill, tick);
                if (next > 0) check((tick - 100) % skill.spacing == 0, skill + " interval");
                total += next;
            }
            check(total == skill.cap, skill + " total");
            check(new Limit().take(skill, 100) == skill.first, skill + " another target");
        }
        check(
                (PULSE.cap + CHARGE.cap) == 56 && RUSH.cap == 50 && ANNIHILATOR.cap == 88,
                "heavy hits");
        for (var skill : new CatPoisePower[] {SAW, LASER}) {
            PoiseVolley budget = new PoiseVolley();
            float total = 0;
            for (int tick = 0; tick < 20; tick++)
                total += budget.take(tick, skill.first, true, true);
            check(total == 4 * skill.first, skill + " sustained");
            check(
                    budget.take(20, skill.first, true, false) == skill.first * .5f,
                    skill + " normal");
        }
        PoiseVolley shared = new PoiseVolley();
        check(shared.take(0, BOW.first, false, true) == 14, "bow volley");
        check(shared.take(1, WAVE.first, false, false) == 3, "shared mode limit");
        check(shared.take(19, MISSILE.first, false, true) == 0, "rolling limit");
    }
}
