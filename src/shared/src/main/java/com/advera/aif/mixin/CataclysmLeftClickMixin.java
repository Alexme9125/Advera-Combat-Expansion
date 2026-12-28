package com.advera.aif.mixin;

import com.advera.aif.WeaponStrikes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Cataclysm is optional. Both supported versions publish ILeftClick with this signature. */
@Pseudo
@Mixin(
        targets = {
            "com.github.L_Ender.cataclysm.items.Tidal_Claws",
            "com.github.L_Ender.cataclysm.items.Ancient_Spear"
        },
        remap = false)
abstract class CataclysmLeftClickMixin implements WeaponStrikes.LeftClick {}
