package com.advera.aif.weapon;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.client.forgeevent.UpdatePlayerMotionEvent;
import yesman.epicfight.client.ClientEngine;
import yesman.epicfight.client.events.engine.RenderEngine;

/**
 * These launchers call startUsingItem with BOW, not CROSSBOW. Keep their own first-person
 * animations, use callbacks and projectiles. Only fill in the missing third-person aim while Epic
 * Fight is showing its default locomotion layer.
 */
@Mod.EventBusSubscriber(modid = "aif", value = Dist.CLIENT)
public final class ShootingPose {
    private ShootingPose() {}

    static RenderEngine renderEngine() {
        return ClientEngine.getInstance().renderEngine;
    }

    @SubscribeEvent
    public static void aim(UpdatePlayerMotionEvent.CompositeLayer event) {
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
