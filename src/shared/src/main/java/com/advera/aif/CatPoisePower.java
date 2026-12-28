package com.advera.aif;

/** Per-target poise budget for one native Cataclysm action, before applying mode scaling. */
enum CatPoisePower {
    SAND(12, true),
    TENDON(14, true),
    PULSE(18),
    CHARGE(38),
    SHIELD_RUSH(32),
    FIRE_COUNTER(32),
    SEA_COUNTER(36),
    VORTEX(42),
    INCINERATOR(48, 12, 72, 10),
    IMMOLATOR(52, 10, 72, 10),
    RUSH(34, 8, 50, 5),
    SPIRAL(38, 10, 58, 5),
    ANNIHILATOR(88),
    VOID_FORGE(40, 10, 60, 5),
    INFERNAL_FORGE(58),
    CORE(14, true),
    RING(16, true),
    SPEAR(18, true),
    BARDICHE(20, true),
    BRONTES(20, true),
    ASTRAPE(18, true),
    ANCHOR(20, true),
    WAVE(16, true),
    BOW(14, true),
    DESERT(16, true),
    MISSILE(16, true),
    HOWITZER(20, true),
    VOID_SHELL(18, true),
    LASER(4, true),
    SAW(5, true);
    final int first, extra, cap, spacing;
    final boolean ranged;

    CatPoisePower(int power) {
        this(power, false);
    }

    CatPoisePower(int power, boolean ranged) {
        this(power, 0, power, 0, ranged);
    }

    CatPoisePower(int first, int extra, int cap, int spacing) {
        this(first, extra, cap, spacing, false);
    }

    CatPoisePower(int first, int extra, int cap, int spacing, boolean ranged) {
        this.first = first;
        this.extra = extra;
        this.cap = cap;
        this.spacing = spacing;
        this.ranged = ranged;
    }

    static CatPoisePower action(String path, boolean crouch, float pitch) {
        return switch (path) {
            case "ancient_spear" -> SAND;
            case "tidal_claws" -> TENDON;
            case "gauntlet_of_bulwark" -> crouch ? null : CHARGE;
            case "bulwark_of_the_flame" -> crouch ? SHIELD_RUSH : null;
            case "gauntlet_of_maelstrom" -> VORTEX;
            case "the_incinerator" -> INCINERATOR;
            case "the_immolator" -> IMMOLATOR;
            case "soul_render" -> crouch ? SPIRAL : RUSH;
            case "the_annihilator" -> ANNIHILATOR;
            case "void_forge" -> VOID_FORGE;
            case "infernal_forge" -> INFERNAL_FORGE;
            case "void_core" -> pitch > 70 ? RING : CORE;
            case "coral_spear" -> SPEAR;
            case "coral_bardiche" -> BARDICHE;
            case "brontes" -> BRONTES;
            case "astrape" -> ASTRAPE;
            case "ceraunus" -> crouch ? WAVE : ANCHOR;
            case "cursed_bow" -> BOW;
            case "wrath_of_the_desert" -> DESERT;
            case "wither_assault_shoulder_weapon" -> crouch ? HOWITZER : MISSILE;
            case "void_assault_shoulder_weapon" -> VOID_SHELL;
            default -> null;
        };
    }

    boolean accepts(String id) {
        return switch (this) {
            case SAND -> id.equals("sandstorm_projectile");
            case TENDON -> id.equals("tidal_tentacle");
            case CHARGE, SHIELD_RUSH -> id.equals("wall_watcher");
            case VORTEX -> id.equals("void_vortex");
            case INCINERATOR, IMMOLATOR -> id.equals("flame_strike");
            case RUSH, SPIRAL -> id.equals("phantom_halberd");
            case VOID_FORGE, CORE, RING -> id.equals("void_rune");
            case SPEAR -> id.equals("coral_spear");
            case BARDICHE -> id.equals("coral_bardiche");
            case BRONTES -> id.equals("brontes") || id.equals("spark") || lightning(id);
            case ASTRAPE -> id.equals("lightning_spear") || lightning(id);
            case ANCHOR -> id.equals("player_ceraunus");
            case WAVE -> id.equals("wave");
            case BOW -> id.equals("phantom_arrow");
            case DESERT -> id.equals("cursed_sandstorm");
            case MISSILE -> id.equals("wither_missile");
            case HOWITZER -> id.equals("wither_howitzer");
            case VOID_SHELL -> id.equals("void_howitzer") || id.equals("void_rune");
            default -> false;
        };
    }

    private static boolean lightning(String id) {
        return id.equals("lightning_area_effect") || id.equals("lightning_storm");
    }

    /** One instance per victim per cast, shared by every child and delayed pulse. */
    static final class Limit {
        private int used;
        private long next;

        int take(CatPoisePower skill, long now) {
            if (now < next || used >= skill.cap) return 0;
            int cost = Math.min(skill.cap - used, used == 0 ? skill.first : skill.extra);
            used += cost;
            next = now + skill.spacing;
            return cost;
        }
    }
}
