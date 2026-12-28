package com.advera.aif.client;

import com.advera.aif.CatSkill;
import com.advera.aif.SaberLight;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import yesman.epicfight.api.client.input.InputManager;
import yesman.epicfight.api.client.input.action.EpicFightInputAction;
import yesman.epicfight.api.client.input.action.MinecraftInputAction;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Resolve the shared guard/use binding without invoking an item's use method twice. */
public final class CatInput {
    private CatInput() {}

    /** Only yield guard when a native weapon action is available to this hand. */
    public static boolean preferUse() {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || player.isSpectator() || !player.isAlive()) return false;
        CatSkill main = CatSkill.of(player.getMainHandItem()),
                off = CatSkill.of(player.getOffhandItem());
        boolean saber =
                SaberLight.isSaber(player.getMainHandItem())
                        || SaberLight.isSaber(player.getOffhandItem());
        if (main == null && off == null && !saber
                || !InputManager.isBoundToSamePhysicalInput(
                        MinecraftInputAction.USE, EpicFightInputAction.GUARD)) return false;
        var patch = EpicFightCapabilities.getEntityPatch(player, LocalPlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode()) return false;
        boolean canUse =
                patch.getEntityState().canUseItem()
                        && !patch.getEntityState().movementLocked()
                        && !PoiseClient.isExecuting(player);
        if (saber && SaberInput.switching(canUse)) return true;
        if (!canUse || main == null && off == null) return false;
        if (player.isUsingItem()) return CatSkill.of(player.getUseItem()) != null;
        if (main != null && main.paired())
            return main == off
                    && !player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem());
        if (available(mc, main, InteractionHand.MAIN_HAND)) return true;
        return off != null
                && !off.paired()
                && patch.getHoldingItemCapability(InteractionHand.MAIN_HAND).canUseOffhand(patch)
                && available(mc, off, InteractionHand.OFF_HAND);
    }

    private static boolean available(Minecraft mc, CatSkill skill, InteractionHand hand) {
        if (skill == null
                || skill == CatSkill.ANCIENT_SPEAR
                || mc.player.getCooldowns().isOnCooldown(mc.player.getItemInHand(hand).getItem()))
            return false;
        if (skill == CatSkill.INFERNAL_FORGE || skill == CatSkill.VOID_FORGE)
            return hand == InteractionHand.MAIN_HAND
                    && mc.hitResult != null
                    && mc.hitResult.getType() == HitResult.Type.BLOCK;
        return true;
    }
}
