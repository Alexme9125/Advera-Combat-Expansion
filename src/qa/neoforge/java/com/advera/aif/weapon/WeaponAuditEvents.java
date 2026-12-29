package com.advera.aif.weapon;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = "aif")
public final class WeaponAuditEvents {
    private WeaponAuditEvents() {}

    @SubscribeEvent
    public static void start(ServerStartedEvent event) {
        WeaponAudit.inspect(event.getServer(), "start");
    }

    @SubscribeEvent
    public static void reload(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            WeaponAudit.inspect(event.getPlayerList().getServer(), "reload");
        }
    }
}
