package com.advera.aif.mixin;

import com.advera.aif.client.ManualKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.client.gui.screen.SkillBookScreen;
import yesman.epicfight.skill.Skill;

@Mixin(value = SkillBookScreen.class, remap = false)
abstract class ManualPageMixin {
    @Shadow @Final protected Skill skill;

    @org.spongepowered.asm.mixin.injection.Redirect(
            method = {"init()V", "m_7856_()V"},
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lyesman/epicfight/skill/Skill;getPriorSkill()Lyesman/epicfight/skill/Skill;"))
    private Skill aif$prior(Skill book) {
        Skill required = book.getPriorSkill();
        if (required != null
                && "aif".equals(book.getRegistryName().getNamespace())
                && com.advera.aif.Manual.knows(Minecraft.getInstance().player, required))
            return null;
        return required;
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIFZ)V", at = @At("TAIL"))
    private void aif$mark(
            GuiGraphics gui, int x, int y, float dt, boolean background, CallbackInfo ci) {
        if (!background && ManualKeys.marked(skill))
            gui.drawCenteredString(
                    Minecraft.getInstance().font,
                    Component.translatable("message.aif.mastered"),
                    gui.guiWidth() / 2,
                    Math.max(3, gui.guiHeight() / 2 - 112),
                    0xff83ed9c);
    }
}
