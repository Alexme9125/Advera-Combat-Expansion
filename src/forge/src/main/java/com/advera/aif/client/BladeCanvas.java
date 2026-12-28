package com.advera.aif.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Use the same full-bright, depth-tested batch as Machinera's native saber halo. */
record BladeCanvas(VertexConsumer buffer, Matrix4f view) {
    static final RenderType LIGHT =
            RenderType.beaconBeam(ResourceLocation.parse("forge:textures/white.png"), true);

    static float partial() {
        return Minecraft.getInstance().getFrameTime();
    }

    static boolean barrelTurning(ItemStack item) {
        return item.hasTag() && item.getTag().getBoolean("Charged");
    }

    void point(Vec3 v, int color) {
        buffer.vertex(view, (float) v.x, (float) v.y, (float) v.z)
                .color(color)
                .uv(.5f, .5f)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(0xf000f0)
                .normal(0, 1, 0)
                .endVertex();
    }
}
