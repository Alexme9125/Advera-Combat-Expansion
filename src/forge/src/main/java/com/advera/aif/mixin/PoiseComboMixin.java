package com.advera.aif.mixin;

import com.advera.aif.PoiseCombat;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.skill.SkillContainer;

/** The ordinary attack is already validated and paid for. Replace only its playback. */
@Mixin(value = yesman.epicfight.skill.BasicAttack.class, remap = false)
abstract class PoiseComboMixin {
    @Inject(
            method = "executeOnServer",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lyesman/epicfight/api/animation/Animator;playAnimation(Lyesman/epicfight/api/asset/AssetAccessor;F)V"),
            cancellable = true)
    private void aif$replace(SkillContainer container, FriendlyByteBuf args, CallbackInfo ci) {
        var patch = container.getServerExecutor();
        if (PoiseCombat.replaceAttack(patch)) {
            patch.updateEntityState();
            ci.cancel();
        }
    }
}
