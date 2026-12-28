package com.advera.aif;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Stable wire order. Times are the native minimum/full charge and the visual follow-through. */
public enum CatSkill {
    ANCIENT_SPEAR(0, 0, 14),
    TIDAL_CLAWS(0, 7, 14),
    GAUNTLET_OF_GUARD(0, 12, 14),
    GAUNTLET_OF_BULWARK(20, 20, 14),
    GAUNTLET_OF_MAELSTROM(0, 16, 14),
    THE_INCINERATOR(60, 60, 16),
    SOUL_RENDER(0, 60, 16),
    MEAT_SHREDDER(0, 7, 14),
    THE_ANNIHILATOR(40, 40, 16),
    THE_IMMOLATOR(45, 45, 16),
    VOID_FORGE(0, 0, 16),
    INFERNAL_FORGE(0, 0, 16),
    VOID_CORE(0, 0, 14),
    CORAL_SPEAR(10, 10, 12),
    CORAL_BARDICHE(10, 10, 12),
    BRONTES(12, 20, 16),
    ASTRAPE(12, 20, 12),
    CERAUNUS(12, 20, 12),
    CURSED_BOW(3, 20, 12),
    WRATH_OF_THE_DESERT(3, 20, 12),
    LASER_GATLING(0, 5, 14),
    WITHER_ASSAULT_SHOULDER_WEAPON(12, 20, 12),
    VOID_ASSAULT_SHOULDER_WEAPON(12, 20, 12),
    BULWARK_OF_THE_FLAME(0, 5, 14),
    AZURE_SEA_SHIELD(0, 5, 14),
    BLACK_STEEL_TARGE(0, 5, 14);

    private static final Map<String, CatSkill> BY_ID = new HashMap<>();

    static {
        for (var skill : values()) BY_ID.put(skill.path, skill);
    }

    public final String path;
    public final int minimum, full, recovery;

    CatSkill(int minimum, int full, int recovery) {
        this.path = name().toLowerCase(Locale.ROOT);
        this.minimum = minimum;
        this.full = full;
        this.recovery = recovery;
    }

    /** Optional content, resolved by registry key, never by creating a foreign item. */
    public static CatSkill of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && id.getNamespace().equals("cataclysm") ? BY_ID.get(id.getPath()) : null;
    }

    /** Whether this skill needs two copies for use. */
    public boolean paired() {
        return this == THE_ANNIHILATOR || this == THE_IMMOLATOR;
    }

    /** Only weapons with a native branch change on crouch. */
    public boolean alternate(boolean crouch, float pitch) {
        return switch (this) {
            case VOID_CORE -> pitch > 70;
            case SOUL_RENDER,
                    CERAUNUS,
                    WITHER_ASSAULT_SHOULDER_WEAPON,
                    BULWARK_OF_THE_FLAME,
                    GAUNTLET_OF_BULWARK ->
                    crouch;
            default -> false;
        };
    }
}
