package com.advera.aif.mixin;

import com.advera.aif.client.BossHudLayout;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The custom bar can draw beyond the increment reserved for the next title. */
@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.client.gui.CustomBossBar", remap = false)
abstract class BossHudCatMixin {
    @Inject(method = "renderBossBar", at = @At("RETURN"), require = 0)
    private void aif$measured(
            CustomizeGuiOverlayEvent.BossEventProgress event, int remainLife, CallbackInfo ci) {
        BossHudLayout.custom(
                event.getGuiGraphics(),
                event,
                event.getY(),
                event.getIncrement(),
                this,
                remainLife > 0);
    }
}
