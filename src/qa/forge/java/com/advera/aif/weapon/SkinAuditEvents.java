package com.advera.aif.weapon;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client checks for the optional weapon probe run. */
@Mod.EventBusSubscriber(modid = "aif", value = Dist.CLIENT)
public final class SkinAuditEvents {
    private SkinAuditEvents() {}

    /** Compares installed item skins with their expected renderers on login. */
    @SubscribeEvent
    public static void audit(ClientPlayerNetworkEvent.LoggingIn event) {
        if (Boolean.getBoolean("aif.auditWeapons")) {
            SkinAudit.inspect(ShootingPose.renderEngine());
        }
    }
}
