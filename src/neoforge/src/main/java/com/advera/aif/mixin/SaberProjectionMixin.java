package com.advera.aif.mixin;

import com.advera.aif.client.BladeTrail;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the equipped red blade contracts. No change to the actual stack, switch or charge. */
@Pseudo
@Mixin(targets = "com.machinera.mhera.gameplay.SaberRenderer", remap = false)
abstract class SaberProjectionMixin {
    @Inject(
            method = "renderByItem",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/machinera/mhera/equipment/QuantumSaber;blade(Lnet/minecraft/world/item/ItemStack;)Lcom/machinera/mhera/content/SaberMesh$Blade;"),
            require = 0)
    private void aif$project(
            ItemStack item,
            net.minecraft.world.item.ItemDisplayContext display,
            PoseStack poses,
            MultiBufferSource buffers,
            int light,
            int overlay,
            CallbackInfo ci) {
        if (display == net.minecraft.world.item.ItemDisplayContext.GUI) return;
        BladeTrail.project(item, poses, display.firstPerson());
    }
}
