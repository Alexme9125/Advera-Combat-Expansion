package com.advera.aif.mixin;

import com.advera.aif.client.BossHudEvents;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ItemRenderer.class, remap = false)
abstract class ManualCoverMixin {
    @Inject(
            method = {
                "getModel(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;I)Lnet/minecraft/client/resources/model/BakedModel;",
                "m_174264_"
            },
            at = @At("HEAD"),
            cancellable = true)
    private void aif$cover(
            ItemStack stack,
            Level world,
            LivingEntity owner,
            int seed,
            CallbackInfoReturnable<BakedModel> ci) {
        if (stack.getItem() instanceof yesman.epicfight.world.item.SkillBookItem) {
            var model = BossHudEvents.cover(stack);
            if (model != null) ci.setReturnValue(model);
        }
    }
}
