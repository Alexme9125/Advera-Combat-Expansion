package com.advera.aif.weapon;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import org.slf4j.Logger;
import yesman.epicfight.api.client.animation.property.TrailInfo;
import yesman.epicfight.client.events.engine.RenderEngine;
import yesman.epicfight.client.renderer.patched.item.RenderShield;
import yesman.epicfight.client.renderer.patched.item.RenderTrident;
import yesman.epicfight.client.renderer.patched.item.RenderTwoHandedRangedWeapon;

/** Read the client renderer selected by Epic Fight, including the native first-person flag. */
final class SkinAudit {
    private static final Logger LOG = LogUtils.getLogger();

    private SkinAudit() {}

    static void inspect(RenderEngine engine) {
        try (var reader =
                new InputStreamReader(
                        Objects.requireNonNull(
                                SkinAudit.class.getResourceAsStream("/aif_skins/index.json")),
                        StandardCharsets.UTF_8)) {
            var index = JsonParser.parseReader(reader).getAsJsonObject();
            var manager = Minecraft.getInstance().getResourceManager();
            int active = 0;
            int trails = 0;
            int launchers = 0;
            int mismatches = 0;
            for (var entry : index.entrySet()) {
                var id = ResourceLocation.parse(entry.getKey());
                var resource =
                        manager.getResource(id.withPath("item_skins/" + id.getPath() + ".json"));
                if (!BuiltInRegistries.ITEM.containsKey(id)) {
                    if (resource.isPresent() && resource.get().sourcePackId().equals("aif_skins")) {
                        LOG.warn("[AIF_SKINS] leaked absent item {}", id);
                        mismatches++;
                    }
                    continue;
                }
                active++;
                String style = entry.getValue().getAsString();
                var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
                var renderer = engine.getItemRenderer(stack);
                boolean playable =
                        renderer != null
                                && renderer.trailInfo() != null
                                && renderer.trailInfo()
                                        .overwrite(TrailInfo.ANIMATION_DEFAULT_TRAIL)
                                        .playable();
                if (playable) trails++;
                boolean correct =
                        resource.isPresent()
                                && renderer != null
                                && switch (style.split("\\+", 2)[0]) {
                                    case "beam", "gun" ->
                                            renderer instanceof RenderTwoHandedRangedWeapon
                                                    && renderer.forceVanillaFirstPerson()
                                                    && (style.equals("beam")
                                                            || stack.getUseAnimation()
                                                                    == UseAnim.BOW);
                                    case "native" ->
                                            renderer.forceVanillaFirstPerson()
                                                    && (style.equals("native") || playable);
                                    case "throw" ->
                                            renderer instanceof RenderTrident
                                                    && renderer.forceVanillaFirstPerson()
                                                    && playable;
                                    case "bow" -> renderer instanceof RenderTwoHandedRangedWeapon;
                                    case "shield" -> renderer instanceof RenderShield;
                                    default -> playable;
                                };
                if (!correct) {
                    mismatches++;
                    LOG.warn(
                            "[AIF_SKINS] {} expected={} renderer={} use={}",
                            id,
                            style,
                            renderer,
                            stack.getUseAnimation());
                } else if (style.equals("beam") || style.equals("gun")) {
                    launchers++;
                }
            }
            LOG.info(
                    "[AIF_SKINS] active={} candidates={} launchers={} mismatches={} trails={}",
                    active,
                    index.size(),
                    launchers,
                    mismatches,
                    trails);
        } catch (IOException | RuntimeException ex) {
            LOG.error("[AIF_SKINS] audit failed", ex);
        }
    }
}
