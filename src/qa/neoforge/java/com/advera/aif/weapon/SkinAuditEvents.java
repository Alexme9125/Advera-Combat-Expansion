package com.advera.aif.weapon;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Client checks for the optional weapon probe run. */
@EventBusSubscriber(modid = "aif", value = Dist.CLIENT)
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
