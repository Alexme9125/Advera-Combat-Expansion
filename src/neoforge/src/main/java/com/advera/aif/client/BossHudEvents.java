package com.advera.aif.client;

import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Read the actual post-customization boss row, even when a mod replaced its vanilla rendering. */
@EventBusSubscriber(modid = "aif", value = Dist.CLIENT)
public final class BossHudEvents {
    private BossHudEvents() {}

    private static final java.util.Map<
                    com.advera.aif.Manual,
                    net.minecraft.client.resources.model.ModelResourceLocation>
            COVERS = new java.util.EnumMap<>(com.advera.aif.Manual.class);

    /** Bake only this extension's cover models. */
    @SubscribeEvent
    public static void covers(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional e) {
        for (var m : com.advera.aif.Manual.values()) {
            var id = net.minecraft.resources.ResourceLocation.parse("aif:item/" + m.path());
            var key = net.minecraft.client.resources.model.ModelResourceLocation.standalone(id);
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
    public static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(ManualKeys.ART);
    }

    private static void input(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {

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
        event.enqueueWork(() -> NeoForge.EVENT_BUS.addListener(BossHudEvents::input));
        event.enqueueWork(
                () ->
                        NeoForge.EVENT_BUS.addListener(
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
