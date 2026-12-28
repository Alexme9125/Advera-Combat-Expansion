package com.advera.aif.weapon;

import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "aif")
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
