package com.advera.aif.mixin;

import com.advera.aif.CatPoise;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.items.Bulwark_of_the_flame",
            "com.github.L_Ender.cataclysm.items.Wrath_of_the_desert",
            "com.github.L_Ender.cataclysm.items.Coral_Spear",
            "com.github.L_Ender.cataclysm.items.Wither_Assault_SHoulder_Weapon",
            "com.github.L_Ender.cataclysm.items.Soul_Render",
            "com.github.L_Ender.cataclysm.items.Coral_Bardiche",
            "com.github.L_Ender.cataclysm.items.Gauntlet_of_Bulwark",
            "com.github.L_Ender.cataclysm.items.Gauntlet_of_Maelstrom",
            "com.github.L_Ender.cataclysm.items.The_Annihilator",
            "com.github.L_Ender.cataclysm.items.Cursed_bow",
            "com.github.L_Ender.cataclysm.items.Void_Assault_SHoulder_Weapon",
            "com.github.L_Ender.cataclysm.items.Brontes",
            "com.github.L_Ender.cataclysm.items.The_Incinerator",
            "com.github.L_Ender.cataclysm.items.Ceraunus",
            "com.github.L_Ender.cataclysm.items.The_Immolator",
            "com.github.L_Ender.cataclysm.items.Astrape"
        },
        remap = false)
abstract class CatReleaseMixin {
    @Inject(
            method = {"releaseUsing", "m_5551_"},
            at = @At("HEAD"),
            require = 0)
    private void aif$start(
            ItemStack stack, Level level, LivingEntity actor, int remaining, CallbackInfo ci) {
        CatPoise.begin(actor, stack, remaining);
    }

    @Inject(
            method = {"releaseUsing", "m_5551_"},
            at = @At("RETURN"),
            require = 0)
    private void aif$finish(
            ItemStack stack, Level level, LivingEntity actor, int remaining, CallbackInfo ci) {
        CatPoise.end(actor);
    }
}
