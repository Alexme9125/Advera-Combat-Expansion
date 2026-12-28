package com.advera.aif;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Blade palette and endpoints in model pixels, measured from the item origin. */
public enum SaberLight {
    BLUE(0xedffff, 0x53caff, 0x247aff, -2.25f, 12.7f),
    RED(0xffede7, 0xff4538, 0xff0b1a, -2.25f, 12.7f),
    // Nano uses a baked item model. Its active blade runs from Y=10.1 to 29 around Y=8.
    NANO(0xe0ffef, 0x78ffb6, 0x34dc91, 2.1f, 21f);
    public final int edge, middle, rim;
    public final float root, tip;

    SaberLight(int edge, int middle, int rim, float root, float tip) {
        this.edge = edge;
        this.middle = middle;
        this.rim = rim;
        this.root = root / 16;
        this.tip = tip / 16;
    }

    /** Includes inactive blades, which use the same control to switch on. */
    public static boolean isSaber(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null
                && id.getNamespace().equals("mhera")
                && (id.getPath().equals("quantum_saber") || id.getPath().equals("nano_saber"));
    }

    /** Compare equipment snapshots without treating an FE update as a weapon swap. */
    public static boolean chargeOnly(ItemStack before, ItemStack after) {
        return before.getItem() == after.getItem()
                && isSaber(before)
                && !ItemStack.matches(before, after)
                && PoiseHits.chargeOnly(before, after);
    }

    /** Only a lit quantum saber selects a quantum execution. Old stacks default to blue. */
    public static SaberLight of(ItemStack stack) {
        return "mhera:quantum_saber".equals(PoiseWeapon.id(stack))
                ? PoiseHits.saberLight(stack)
                : null;
    }

    /** Both energized blades leave an arc. Ignore any dye flag on a nano saber. */
    public static SaberLight forTrail(ItemStack stack) {
        return switch (PoiseWeapon.id(stack)) {
            case "mhera:quantum_saber" -> PoiseHits.saberLight(stack);
            case "mhera:nano_saber" -> PoiseHits.saberLight(stack) == null ? null : NANO;
            default -> null;
        };
    }
}
