package com.advera.aif.weapon;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * Epic Fight looks up the item before it reads its capability JSON. Standard loader conditions
 * therefore cannot suppress a missing item. Filter when the pack is read, including on reload, and
 * let Epic Fight sync its own capability data to clients.
 */
@Mod.EventBusSubscriber(modid = "aif", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WeaponPacks extends PathPackResources {
    private static final String WEAPONS = "capabilities/weapons/";
    private static final String SKINS = "item_skins/";

    private WeaponPacks(String id, Path root) {
        super(id, root, true);
    }

    @SubscribeEvent
    public static void addWeapons(AddPackFindersEvent event) {
        PackType type = event.getPackType();
        String pack = type == PackType.SERVER_DATA ? "aif_weapons" : "aif_skins";
        Path root = ModList.get().getModFileById("aif").getFile().findResource(pack);
        Component title = Component.literal("Advera Combat Expansion");
        event.addRepositorySource(
                accept ->
                        accept.accept(
                                Objects.requireNonNull(
                                        Pack.readMetaAndCreate(
                                                pack,
                                                title,
                                                true,
                                                id -> new WeaponPacks(id, root),
                                                type,
                                                Pack.Position.BOTTOM,
                                                PackSource.BUILT_IN))));
    }

    private static boolean registered(PackType type, ResourceLocation resource) {
        String prefix = type == PackType.SERVER_DATA ? WEAPONS : SKINS;
        String path = resource.getPath();
        if (!path.startsWith(prefix) || !path.endsWith(".json")) return false;
        String item = path.substring(prefix.length(), path.length() - ".json".length());
        return BuiltInRegistries.ITEM.containsKey(resource.withPath(item));
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation resource) {
        return registered(type, resource) ? super.getResource(type, resource) : null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        super.listResources(
                type,
                namespace,
                path,
                (resource, source) -> {
                    if (registered(type, resource)) output.accept(resource, source);
                });
    }
}
