package com.advera.aif;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.monster.Husk;

/** In a private test save, press and release real client keybindings for the current trial. */
final class CatStudioKeys {
    private static int last = -1, age;

    static void tick() {
        var mc = Minecraft.getInstance();
        if (!Boolean.getBoolean("aif.poiseTest")
                || mc.level == null
                || mc.player == null
                || !mc.player.getScoreboardName().equals("AifTester")) return;
        if (mc.screen == null)
            for (var e : mc.level.entitiesForRendering()) {
                if (!(e instanceof Husk h) || !h.isAlive() || h.distanceToSqr(mc.player) > 1600)
                    continue;
                int id = (int) h.getMaxHealth() - 400;
                if (id < 0 || id >= CatStudioProbe.TRIALS.length) continue;
                var trial = CatStudioProbe.TRIALS[id];
                if (last != h.getId()) {
                    last = h.getId();
                    age = 0;
                }
                age++;
                int elapsed = age - CatStudioProbe.START;
                if (id == 64 && elapsed >= 0 && elapsed < trial.duration()) {
                    float progress = (float) elapsed / (trial.duration() - 1);
                    mc.player.setXRot(-15 + 34 * progress);
                    mc.player.setYRot(-16 + 32 * progress);
                }
                mc.options.keyShift.setDown(
                        trial.alt() && elapsed >= -6 && elapsed < trial.duration() + 6);
                mc.options.keyUse.setDown(elapsed >= 0 && elapsed < trial.duration());
                return;
            }
        if (last >= 0) {
            last = -1;
            mc.options.keyUse.setDown(false);
            mc.options.keyShift.setDown(false);
        }
    }
}
