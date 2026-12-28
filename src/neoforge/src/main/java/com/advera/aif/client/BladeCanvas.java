package com.advera.aif.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Use the same full-bright, depth-tested batch as Machinera's native saber halo. */
record BladeCanvas(VertexConsumer buffer, Matrix4f view) {
    static final RenderType LIGHT =
            RenderType.beaconBeam(ResourceLocation.parse("neoforge:textures/white.png"), true);

    static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }

    static boolean barrelTurning(ItemStack item) {
        var component = BuiltInRegistries.DATA_COMPONENT_TYPE.get(CAT_BARREL);
        return component == null || !Boolean.FALSE.equals(item.get(component));
    }

    private static final ResourceLocation CAT_BARREL =
            ResourceLocation.parse("cataclysm:laser_gatling");

    void point(Vec3 v, int color) {
        buffer.addVertex(view, (float) v.x, (float) v.y, (float) v.z)
                .setColor(color)
                .setUv(.5f, .5f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xf000f0)
                .setNormal(0, 1, 0);
    }
}
