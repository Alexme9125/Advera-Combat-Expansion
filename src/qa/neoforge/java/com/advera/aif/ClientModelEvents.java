package com.advera.aif;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = "aif", value = Dist.CLIENT)
public final class ClientModelEvents {
    private ClientModelEvents() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        {
            ModelProbe.tick();
            ManualClientProbe.tick();
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            ModelProbe.capture(event.getCamera(), event.getFrustum());
        }
    }
}
