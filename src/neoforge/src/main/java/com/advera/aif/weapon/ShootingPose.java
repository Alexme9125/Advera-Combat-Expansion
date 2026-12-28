package com.advera.aif.weapon;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;
import yesman.epicfight.api.client.event.types.entity.ModifyPlayerLivingMotionEvent;
import yesman.epicfight.client.events.engine.RenderEngine;

/**
 * These launchers call startUsingItem with BOW, not CROSSBOW. Keep their own first-person
 * animations, use callbacks and projectiles. Only fill in the missing third-person aim while Epic
 * Fight is showing its default locomotion layer.
 */
@EventBusSubscriber(modid = "aif", value = Dist.CLIENT)
public final class ShootingPose {
    private ShootingPose() {}

    static RenderEngine renderEngine() {
        return RenderEngine.getInstance();
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(
                () -> {
                    EpicFightClientEventHooks.Entity.MODIFY_PLAYER_LIVING_MOTION_COMPOSITE
                            .registerEvent(ShootingPose::aim);
                });
    }

    private static void aim(ModifyPlayerLivingMotionEvent.CompositeLayer event) {
        if (LauncherMotions.needsAim(event.getPlayerPatch(), event.getMotion())) {
            event.setMotion(LivingMotions.AIM);
        }
    }

    @SubscribeEvent
    public static void onShot(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) LauncherMotions.projectileAdded(event.getEntity());
    }

    @SubscribeEvent
    public static void audit(ClientPlayerNetworkEvent.LoggingIn event) {
        if (Boolean.getBoolean("aif.auditWeapons")) {
            SkinAudit.inspect(renderEngine());
        }
    }
}
