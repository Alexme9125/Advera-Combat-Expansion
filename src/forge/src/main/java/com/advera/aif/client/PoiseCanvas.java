package com.advera.aif.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import yesman.epicfight.client.gui.EntityUI;

/** Draw in the same camera space and render pass as Epic Fight's entity health bars. */
@Mod.EventBusSubscriber(modid = "aif", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PoiseCanvas {
    private PoiseCanvas() {}

    static void vertex(VertexConsumer buffer, Vec3 at, float u, float v, int argb) {
        buffer.vertex(at.x, at.y, at.z).uv(u, v).color(argb).uv2(0xf000f0).endVertex();
    }

    /** The EntityUI constructor installs each overlay once, on the client thread. */
    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(
                () -> {
                    new PoiseOverlay();
                });
    }

    static PoiseOverlay.Ink align(
            PoseStack pose,
            LivingEntity entity,
            MultiBufferSource buffers,
            float partial,
            PoiseOverlay.Anchor point) {
        float size = point.scale();
        var matrix =
                EntityUI.HEALTH_BAR.getModelViewMatrixAlignedToCamera(
                        pose, entity, point.x(), point.y(), point.z(), true, partial);
        return (x1, y1, x2, y2, color) ->
                EntityUI.drawColoredQuadAsLevelModel(
                        matrix, buffers, x1 * size, y1 * size, x2 * size, y2 * size, color);
    }
}
