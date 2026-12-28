package com.advera.aif.client;

import com.advera.aif.CatSkill;
import com.advera.aif.SaberLight;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ShieldItem;
import yesman.epicfight.api.client.input.InputManager;
import yesman.epicfight.api.client.input.action.MinecraftInputAction;

/** One decision per shared use/guard press, even when the blade changes state during the press. */
public final class SaberInput {
    private enum Press {
        RELEASED,
        GUARD,
        SWITCH,
        SWITCHED
    }

    private static Press press = Press.RELEASED;

    private SaberInput() {}

    static void tick() {
        if (press == Press.RELEASED) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || mc.screen != null
                || !InputManager.isActionActive(MinecraftInputAction.USE)) press = Press.RELEASED;
    }

    // The guard check and the vanilla use event can arrive in either order.
    static boolean switching(boolean canUse) {
        if (press == Press.RELEASED) {
            press =
                    canUse && InputManager.isActionActive(MinecraftInputAction.SNEAK)
                            ? Press.SWITCH
                            : Press.GUARD;
        }
        return press == Press.SWITCH || press == Press.SWITCHED;
    }

    /** A null result leaves the native use and all charge checks to Machinera. */
    public static InteractionResult filter(Player player, InteractionHand hand) {
        if (press == Press.RELEASED
                || player != Minecraft.getInstance().player
                || !SaberLight.isSaber(player.getItemInHand(hand))) return null;
        if (press == Press.SWITCH) {
            press = Press.SWITCHED;
            return null;
        }
        // Guard may belong to the shield or an existing offhand weapon action. Never let
        // an auto-repeat after a switch start another use, such as eating or throwing a pearl.
        if (press == Press.GUARD && hand == InteractionHand.MAIN_HAND) {
            var off = player.getOffhandItem();
            if (off.getItem() instanceof ShieldItem || CatSkill.of(off) != null)
                return InteractionResult.PASS;
        }
        return InteractionResult.CONSUME;
    }
}
