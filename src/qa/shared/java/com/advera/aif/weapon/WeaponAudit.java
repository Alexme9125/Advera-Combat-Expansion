package com.advera.aif.weapon;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Optional read-only check of pack filtering and live item capabilities. */
final class WeaponAudit {
    private static final Logger LOG = LogUtils.getLogger();

    private WeaponAudit() {}

    static void inspect(MinecraftServer server, String stage) {
        if (!Boolean.getBoolean("aif.auditWeapons")) return;
        try (var reader =
                new InputStreamReader(
                        Objects.requireNonNull(
                                WeaponAudit.class.getResourceAsStream("/aif_weapons/index.json")),
                        StandardCharsets.UTF_8)) {
            var index = JsonParser.parseReader(reader).getAsJsonObject();
            var manager = server.getResourceManager();
            Map<String, Integer> counts = new TreeMap<>();
            int active = 0;
            int matched = 0;
            int mismatches = 0;
            for (var entry : index.entrySet()) {
                var id = ResourceLocation.parse(entry.getKey());
                var path = id.withPath("capabilities/weapons/" + id.getPath() + ".json");
                var resource = manager.getResource(path);
                boolean enabled = BuiltInRegistries.ITEM.containsKey(id);
                if (!enabled) {
                    if (resource.isPresent()
                            && resource.get().sourcePackId().equals("aif_weapons")) {
                        LOG.warn("[AIF_WEAPONS] leaked absent item {}", id);
                        mismatches++;
                    }
                    continue;
                }

                active++;
                counts.merge(id.getNamespace(), 1, Integer::sum);
                var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
                String actual =
                        EpicFightCapabilities.getItemStackCapability(stack)
                                .getWeaponCategory()
                                .toString();
                String preset = entry.getValue().getAsString();
                String expected = ResourceLocation.parse(preset).getPath();
                // 20.15.5 uses category BOW for both launchers; 21.18 uses RANGED.
                boolean rightType =
                        actual.equalsIgnoreCase(expected)
                                || ((expected.equals("bow") || expected.equals("crossbow"))
                                        && (actual.equals("BOW") || actual.equals("RANGED")));
                String provided = "<missing>";
                if (resource.isPresent()) {
                    try (var data = resource.get().openAsReader()) {
                        provided =
                                JsonParser.parseReader(data)
                                        .getAsJsonObject()
                                        .get("type")
                                        .getAsString();
                    }
                }
                if (rightType && preset.equals(provided)) {
                    matched++;
                } else {
                    mismatches++;
                    LOG.warn(
                            "[AIF_WEAPONS] {} expected={} data={} category={}",
                            id,
                            preset,
                            provided,
                            actual);
                }
            }
            LOG.info(
                    "[AIF_WEAPONS] stage={} active={} candidates={} matched={} mismatches={} byMod={}",
                    stage,
                    active,
                    index.size(),
                    matched,
                    mismatches,
                    counts);
        } catch (IOException | RuntimeException ex) {
            LOG.error("[AIF_WEAPONS] audit failed during {}", stage, ex);
        }
    }
}
