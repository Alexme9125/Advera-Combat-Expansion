package com.advera.aif;

import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;

/** Classifies the weapon actually dealing a hit, including offhand-only and alternating attacks. */
public final class PoiseWeapon {
    private static final Set<String> HAMMERS =
            Set.of(
                    "minecraft:mace",
                    "aether:hammer_of_kingbdogz",
                    "cataclysm:the_annihilator",
                    "cataclysm:the_immolator",
                    "cataclysm:void_forge",
                    "cataclysm:infernal_forge",
                    "cataclysm:brontes",
                    "iceandfire:troll_weapon_axe",
                    "iceandfire:troll_weapon_hammer");

    private PoiseWeapon() {}

    /** Called at combo commit, after Epic Fight has already advanced its counter. */
    public static InteractionHand hand(ServerPlayer player) {
        var patch = patch(player);
        if (patch == null) return InteractionHand.MAIN_HAND;
        InteractionHand primary = patch.getPrimaryHand();
        var cap = patch.getPrimaryItemCapability();
        if (primary == InteractionHand.OFF_HAND || cap.isEmpty()) return primary;
        var combo = cap.getAutoAttackMotion(patch);
        if (combo == null || combo.size() <= 2) return primary;
        int previous = Math.floorMod(PoiseHits.nextAttack(patch) - 1, combo.size() - 2);
        var attack = combo.get(previous).get();
        if (attack == null || attack.phases.length == 0) return primary;
        if (attack.phases[0].hand == InteractionHand.OFF_HAND
                && patch.isOffhandItemValid()
                && !player.getOffhandItem().isEmpty()) {
            // A shield or an item used with an unarmed animation is never the executing weapon.
            var secondary = EpicFightCapabilities.getItemStackCapability(player.getOffhandItem());
            if (secondary.getWeaponCategory() == cap.getWeaponCategory())
                return InteractionHand.OFF_HAND;
        }
        return primary;
    }

    /** Execution animation key, or null for unsupported items and ranged-only equipment. */
    public static String kind(ServerPlayer player) {
        return execution(player, patch(player), hand(player));
    }

    private static String execution(Player player, PlayerPatch<?> patch, InteractionHand lead) {
        var blade = player.getItemInHand(lead);
        var type = profile(patch, blade);
        if (type != PoisePower.ENERGY) return type.execution;
        var light = SaberLight.of(blade);
        if (light == null) return type.execution;
        var other =
                player.getItemInHand(
                        lead == InteractionHand.MAIN_HAND
                                ? InteractionHand.OFF_HAND
                                : InteractionHand.MAIN_HAND);
        return patch != null
                        && patch.isOffhandItemValid()
                        && SaberLight.of(other) != null
                        && PoiseHits.powered(other)
                ? "dual_quantum"
                : light == SaberLight.RED ? "energy_red" : "quantum";
    }

    static ServerPlayerPatch patch(ServerPlayer player) {
        return EpicFightCapabilities.getEntityPatch(player, ServerPlayerPatch.class);
    }

    static boolean battle(ServerPlayer player) {
        var patch = patch(player);
        return patch != null && patch.isEpicFightMode();
    }

    static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    static PoisePower profile(ServerPlayer player, ItemStack stack) {
        return profile(patch(player), stack);
    }

    // Preview does not advance the combo. The server always resolves the committed attack hand.
    static String preview(Player player) {
        if (player instanceof ServerPlayer server) return kind(server);
        PlayerPatch<?> patch = EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class);
        return patch == null ? null : execution(player, patch, patch.getPrimaryHand());
    }

    static PoisePower profile(PlayerPatch<?> patch, ItemStack stack) {
        if (stack.isEmpty()) return PoisePower.BARE;
        String key = id(stack);
        if ("twilightforest:glass_sword".equals(key)) return PoisePower.GLASS;
        if (HAMMERS.contains(key)) return PoisePower.HAMMER;
        if ("mhera:nano_saber".equals(key) || "mhera:quantum_saber".equals(key))
            return PoiseHits.powered(stack) ? PoisePower.ENERGY : PoisePower.TOOL;

        var cap = EpicFightCapabilities.getItemStackCapability(stack);
        if (cap.isEmpty()) return PoisePower.OTHER;
        boolean two = patch != null && cap.getStyle(patch) == CapabilityItem.Styles.TWO_HAND;
        boolean dual = two && !patch.isMirrorMode();
        return switch (cap.getWeaponCategory().toString().toUpperCase(Locale.ROOT)) {
            case "FIST" -> PoisePower.FIST;
            case "DAGGER" -> dual ? PoisePower.DUAL_DAGGER : PoisePower.DAGGER;
            case "SWORD" -> dual ? PoisePower.DUAL_SWORD : PoisePower.SWORD;
            case "UCHIGATANA" -> PoisePower.KATANA;
            case "TACHI" -> PoisePower.TACHI;
            case "LONGSWORD" -> PoisePower.LONGSWORD;
            case "GREATSWORD" -> PoisePower.GREATSWORD;
            case "AXE" -> PoisePower.AXE;
            case "HAMMER", "MACE" -> PoisePower.HAMMER;
            case "TRIDENT" -> PoisePower.TRIDENT;
            case "SPEAR" -> two ? PoisePower.TWO_HAND_SPEAR : PoisePower.SPEAR;
            case "PICKAXE", "SHOVEL", "HOE" -> PoisePower.TOOL;
            default -> PoisePower.OTHER;
        };
    }
}
