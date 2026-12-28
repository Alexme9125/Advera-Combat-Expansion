package com.advera.aif.client;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Read the actual post-customization boss row, even when a mod replaced its vanilla rendering. */
@Mod.EventBusSubscriber(modid = "aif", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class BossHudEvents {
    private BossHudEvents() {}

    private static final java.util.Map<
                    com.advera.aif.Manual, net.minecraft.resources.ResourceLocation>
            COVERS = new java.util.EnumMap<>(com.advera.aif.Manual.class);

    /** Bake only this extension's cover models. */
    @SubscribeEvent
    public static void covers(net.minecraftforge.client.event.ModelEvent.RegisterAdditional e) {
        for (var m : com.advera.aif.Manual.values()) {
            var id = net.minecraft.resources.ResourceLocation.parse("aif:item/" + m.path());
            var key = id;
            COVERS.put(m, key);
            e.register(key);
        }
    }

    /** Resolve a custom cover for an actual Epic Fight manual. */
    public static net.minecraft.client.resources.model.BakedModel cover(
            net.minecraft.world.item.ItemStack book) {
        var m = com.advera.aif.Manual.inBook(book);
        if (m == null || !COVERS.containsKey(m)) return null;
        var manager = net.minecraft.client.Minecraft.getInstance().getModelManager();
        var model = manager.getModel(COVERS.get(m));
        return model == manager.getMissingModel() ? null : model;
    }

    /** Register the extra active skill key only on the physical client. */
    @SubscribeEvent
    public static void keys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(ManualKeys.ART);
    }

    private static void input(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
        SaberInput.tick();
        ManualKeys.tick();
    }

    /** Recalculate sprite bounds when the resource pack selection changes. */
    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) BossHudLayout::reload);
    }

    /** The progress event is on the game bus, independent of the mod setup bus. */
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MinecraftForge.EVENT_BUS.addListener(BossHudEvents::input));
        event.enqueueWork(
                () ->
                        MinecraftForge.EVENT_BUS.addListener(
                                EventPriority.LOWEST, true, BossHudEvents::row));
    }

    private static void row(CustomizeGuiOverlayEvent.BossEventProgress event) {
        BossHudLayout.row(
                event.getGuiGraphics(),
                event,
                event.getY(),
                event.getIncrement(),
                event.isCanceled());
    }
}
