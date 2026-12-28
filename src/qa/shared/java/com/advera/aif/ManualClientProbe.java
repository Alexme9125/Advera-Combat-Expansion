package com.advera.aif;

import com.advera.aif.client.BossHudEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.InteractionHand;
import yesman.epicfight.client.gui.screen.SkillBookScreen;

/**
 * Runs only in a disposable explicit -PaifProbe client. Exercise EF's real book UI and wire path.
 */
final class ManualClientProbe {
    private static int level, time;

    static void tick() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (!Boolean.getBoolean("aif.manualTest")
                || p == null
                || !p.getGameProfile().getName().equals("AifTester")
                || p.experienceLevel < 111
                || p.experienceLevel > 135) return;
        if (level != p.experienceLevel) {
            level = p.experienceLevel;
            time = 0;
        }
        try {
            int t = time++;
            if (level >= 120) {
                if (t == 3) {
                    mc.setScreen(null);
                    mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
                }
                if (t == 7) grab(mc, "lesson-" + level);
                if (t == 10) {
                    if (!(mc.screen instanceof SkillBookScreen page))
                        throw new AssertionError("no EF page " + level);
                    var button = page.getLearnButton();
                    if (level < 122) {
                        if (button.active)
                            throw new AssertionError("missing prerequisite not blocked");
                        mc.setScreen(null);
                    } else if (!button.active) throw new AssertionError("disabled " + level);
                    else button.onPress();
                }
                if (t == 13 && level >= 124 && mc.screen != null) {
                    var button =
                            mc.screen.children().stream()
                                    .filter(
                                            net.minecraft.client.gui.components.Button.class
                                                    ::isInstance)
                                    .map(net.minecraft.client.gui.components.Button.class::cast)
                                    .filter(b -> b.active && b.visible && b.getWidth() == 48)
                                    .findFirst()
                                    .orElseThrow();
                    button.onPress();
                }
            } else if (level == 111) {
                if (t == 3) {
                    for (int i = 0; i < 12; i++) {
                        var book = p.getInventory().getItem(i);
                        var m = Manual.inBook(book);
                        if (m == null
                                || !mc.getResourceManager()
                                        .getResource(m.skill().getSkillTexture())
                                        .isPresent()
                                || BossHudEvents.cover(book) == null)
                            throw new AssertionError("client book " + i + " " + m);
                    }
                    Fighters.LOG.info(
                            "[AIF_MANUAL] client received 12 books, covers and skill textures");
                    mc.setScreen(new InventoryScreen(p));
                }
                if (t == 10) grab(mc, "inventory");
                if (t == 15) {
                    mc.setScreen(null);
                    mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
                }
                if (t == 26) grab(mc, "page");
                if (t == 33) {
                    if (!(mc.screen instanceof SkillBookScreen page)
                            || !page.getLearnButton().active)
                        throw new AssertionError("learn button " + mc.screen);
                    page.getLearnButton().onPress();
                    Fighters.LOG.info("[AIF_MANUAL] native book learn pressed");
                }
            } else if (level == 116 && t == 1) {
                net.minecraft.client.KeyMapping.click(
                        com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(
                                org.lwjgl.glfw.GLFW.GLFW_KEY_V));
            } else if (level == 112) {
                if (t == 2) PoiseSync.input(new ManualInput(ManualInput.STEP, 0, 1));
                if (t == 11) PoiseSync.input(new ManualInput(ManualInput.STEP, 1, 0));
            } else if (level == 113 && t == 3) grab(mc, "poise");
            else if (level == 114 && t == 3) grab(mc, "cadence");
            else if (level == 115 && t == 3) grab(mc, "arc");
        } catch (Throwable ex) {
            Fighters.LOG.error("[AIF_MANUAL] FAIL client", ex);
        }
    }

    static void grab(Minecraft mc, String name) {
        Screenshot.grab(
                mc.gameDirectory,
                "manual-" + name + ".png",
                mc.getMainRenderTarget(),
                c -> Fighters.LOG.info("[AIF_MANUAL] {}", c.getString()));
    }
}
