package com.advera.aif.mixin;

import com.advera.aif.SaberLight;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;

/** A charge update fires an equipment change even when the player never switched weapons. */
@Mixin(value = ServerPlayerPatch.class, remap = false)
abstract class SaberEquipmentMixin {
    @Unique private ItemStack aif$mainSaber;
    @Unique private ItemStack aif$offSaber;

    // Skip only the guard cancellation. Epic Fight still refreshes attributes and motions.
    @Redirect(
            method = "updateHeldItem",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lyesman/epicfight/world/capabilities/entitypatch/player/ServerPlayerPatch;isHoldingAny()Z"))
    private boolean aif$interruptHold(
            ServerPlayerPatch patch,
            CapabilityItem fromCap,
            CapabilityItem toCap,
            ItemStack from,
            ItemStack to,
            InteractionHand hand) {
        boolean main = hand == InteractionHand.MAIN_HAND;
        var last = main ? aif$mainSaber : aif$offSaber;
        var current = SaberLight.isSaber(to) ? patch.getOriginal().getItemInHand(hand) : null;
        if (main) aif$mainSaber = current;
        else aif$offSaber = current;
        if (current != null
                && current == last
                && patch.isEpicFightMode()
                && patch.getHoldingSkill() instanceof GuardSkill
                && SaberLight.chargeOnly(from, to)) return false;
        return patch.isHoldingAny();
    }

    // A switch to vanilla mode can precede the key-up event, including on a server-driven switch.
    @Inject(method = "toVanillaMode", at = @At("RETURN"))
    private void aif$releaseGuard(boolean synchronize, CallbackInfo ci) {
        var patch = (ServerPlayerPatch) (Object) this;
        if (!patch.isVanillaMode() || !(patch.getHoldingSkill() instanceof GuardSkill guard))
            return;
        var player = patch.getOriginal();
        if (SaberLight.isSaber(player.getMainHandItem())
                || SaberLight.isSaber(player.getOffhandItem()))
            guard.cancelOnServer(patch.getSkill(SkillSlots.GUARD), null);
    }
}
