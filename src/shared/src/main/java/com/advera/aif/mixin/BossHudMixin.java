package com.advera.aif.mixin;

import com.advera.aif.client.BossHud;
import com.advera.aif.client.BossHudLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BossHealthOverlay.class, remap = false)
abstract class BossHudMixin {
    @Inject(
            method = {
                "render(Lnet/minecraft/client/gui/GuiGraphics;)V",
                "m_280652_(Lnet/minecraft/client/gui/GuiGraphics;)V"
            },
            at = @At("HEAD"))
    private void aif$beginBossBars(GuiGraphics g, CallbackInfo ci) {
        BossHudLayout.begin(g);
    }

    @Inject(
            method = {
                "render(Lnet/minecraft/client/gui/GuiGraphics;)V",
                "m_280652_(Lnet/minecraft/client/gui/GuiGraphics;)V"
            },
            at = @At("RETURN"))
    private void aif$bossBar(GuiGraphics g, CallbackInfo ci) {
        BossHud.draw(g);
    }
}
