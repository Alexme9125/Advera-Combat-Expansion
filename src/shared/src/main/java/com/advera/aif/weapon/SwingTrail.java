package com.advera.aif.weapon;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.client.animation.property.ClientAnimationProperties;
import yesman.epicfight.api.client.animation.property.TrailInfo;
import yesman.epicfight.client.particle.AnimationTrailParticle;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/** Use Epic Fight's joint sampling for ordinary strikes that have no authored trail window. */
public final class SwingTrail extends AnimationTrailParticle {
    private static final ResourceLocation RADIANT_TRIDENT =
            ResourceLocation.parse("avera:radiant_copper_trident");

    private SwingTrail(
            ClientLevel level,
            PlayerPatch<?> actor,
            Joint joint,
            AttackAnimation attack,
            TrailInfo info) {
        super(level, actor, joint, attack.getAccessor(), info);
    }

    @Override
    protected boolean canContinue() {
        // The link into trident_auto1 lasts 0.30 s. The actual strike ends at 0.16 s
        // on a separate clock. Keep sampling through the link, without drawing it.
        var playback = owner.getAnimator().getPlayerFor(animation);
        return owner.getOriginal().isAlive()
                && playback != null
                && playback.getRealAnimation() == animation
                && (playback.getAnimation().get().isLinkAnimation()
                        || playback.getElapsedTime() <= trailInfo.endTime());
    }

    /** Fill only unannotated basic moves. Never change a shared animation or a skill. */
    public static void begin(PlayerPatch<?> actor, AttackAnimation attack) {
        if (attack.getProperty(ClientAnimationProperties.TRAIL_EFFECT).isPresent()
                || attack.phases.length != 1
                || attack.getAccessor() == null) return;
        var id = attack.getAccessor().registryName();
        if (id == null
                || !id.getNamespace().equals("epicfight")
                || !id.getPath().startsWith("biped/combat/")) return;
        String name = id.getPath().substring("biped/combat/".length());
        if (!name.contains("_auto")
                && !name.endsWith("_airslash")
                && !name.endsWith("_dash")
                && !name.endsWith("_mount_attack")) return;
        var player = actor.getOriginal();
        var mc = Minecraft.getInstance();
        if (mc.level == null
                || player.level() != mc.level
                || player.isSpectator()
                || player.isInvisible()) return;
        var phase = attack.phases[0];
        if (phase.contact <= 0 || phase.contact < phase.preDelay) return;
        draw(mc, actor, attack, phase.hand);
        // These aerial attacks use one torso collider for two blades.
        if (name.equals("sword_dual_airslash") || name.equals("dagger_dual_airslash"))
            draw(mc, actor, attack, InteractionHand.OFF_HAND);
    }

    private static void draw(
            Minecraft mc, PlayerPatch<?> actor, AttackAnimation attack, InteractionHand logical) {
        if (logical == InteractionHand.OFF_HAND && !actor.isOffhandItemValid()) return;
        boolean left = (logical == InteractionHand.OFF_HAND) != actor.isMirrorMode();
        var hand = left ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var stack = actor.getOriginal().getItemInHand(hand);
        if (stack.isEmpty()) return;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var skin =
                mc.getResourceManager()
                        .getResource(id.withPath("item_skins/" + id.getPath() + ".json"));
        // Respect higher-priority packs. The radiant trident uses the inherited trident renderer.
        if (!skin.map(resource -> resource.sourcePackId().equals("aif_skins"))
                .orElseGet(() -> RADIANT_TRIDENT.equals(id))) return;
        var renderer = ShootingPose.renderEngine().getItemRenderer(stack);
        if (renderer == null || renderer.trailInfo() == null) return;
        var joint = actor.getArmature().searchJointByName(left ? "Tool_L" : "Tool_R");
        if (joint == null) return;
        var phase = attack.phases[0];
        // Include the acceleration immediately before the collision window.
        var window =
                TrailInfo.builder()
                        .joint(joint.getName())
                        .itemSkinHand(hand)
                        .time(Math.max(phase.start, phase.preDelay - .05f), phase.contact)
                        .create();
        var info =
                actor.getEntityDecorations()
                        .getModifiedTrailInfo(
                                renderer.trailInfo().overwrite(window),
                                EpicFightCapabilities.getItemStackCapability(stack));
        if (!info.playable()) return;
        mc.particleEngine.add(new SwingTrail(mc.level, actor, joint, attack, info));
        if (Boolean.getBoolean("aif.auditWeapons"))
            LogUtils.getLogger()
                    .info(
                            "[AIF_SWING] item={} hand={} animation={} window={}-{}",
                            id,
                            hand,
                            attack.getAccessor().registryName(),
                            info.startTime(),
                            info.endTime());
    }
}
