package com.advera.aif.weapon;

import com.advera.aif.client.GatlingMuzzle;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.UseAnim;
import yesman.epicfight.api.animation.LivingMotion;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

/** Client-only presentation. The owning mod remains responsible for every item use and payload. */
final class LauncherMotions {
    private static final Set<ResourceLocation> CHANNELLED =
            Set.of(
                    ResourceLocation.parse("mhera:high_pressure_flamethrower"),
                    ResourceLocation.parse("mhera:chemical_sprayer"),
                    ResourceLocation.parse("aether:golden_dart_shooter"),
                    ResourceLocation.parse("aether:poison_dart_shooter"),
                    ResourceLocation.parse("aether:enchanted_dart_shooter"),
                    ResourceLocation.parse("cataclysm:laser_gatling"),
                    ResourceLocation.parse("cataclysm:wither_assault_shoulder_weapon"),
                    ResourceLocation.parse("cataclysm:void_assault_shoulder_weapon"));

    // These projectiles bypass the normal ArrowLoose hook. Darts already call
    // that hook and continuous beams keep their own spinning or spraying animation.
    private static final Map<ResourceLocation, ResourceLocation> SHOTS =
            Map.of(
                    ResourceLocation.parse("mhera:laser_bullet"),
                    ResourceLocation.parse("mhera:mining_laser"),
                    ResourceLocation.parse("cataclysm:wither_howitzer"),
                    ResourceLocation.parse("cataclysm:wither_assault_shoulder_weapon"),
                    ResourceLocation.parse("cataclysm:wither_missile"),
                    ResourceLocation.parse("cataclysm:wither_assault_shoulder_weapon"),
                    ResourceLocation.parse("cataclysm:void_howitzer"),
                    ResourceLocation.parse("cataclysm:void_assault_shoulder_weapon"));

    private static final Map<Player, Integer> LAST_SHOT = new WeakHashMap<>();

    private LauncherMotions() {}

    static boolean needsAim(PlayerPatch<?> patch, LivingMotion current) {
        Player player = patch.getOriginal();
        if (!player.isUsingItem()
                || current != patch.currentLivingMotion
                || !patch.isEpicFightMode()) {
            return false;
        }
        var stack = player.getUseItem();
        return stack.getUseAnimation() == UseAnim.BOW
                && CHANNELLED.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static void projectileAdded(Entity entity) {
        if (!(entity instanceof Projectile projectile)) return;
        var type = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType());
        if (type != null
                && type.getNamespace().equals("cataclysm")
                && type.getPath().equals("laser_beam")) {
            GatlingMuzzle.spawn(projectile);
            return;
        }
        var item = SHOTS.get(type);
        if (item == null || !(projectile.getOwner() instanceof Player player)) return;
        if (!item.equals(BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()))) return;
        PlayerPatch<?> patch = EpicFightCapabilities.getEntityPatch(player, PlayerPatch.class);
        if (patch == null || !patch.isEpicFightMode() || !patch.getEntityState().canUseItem())
            return;
        // Never cut short an item's own swing, aim, recoil or a mod-specific pose.
        if (player.swinging
                || player.isUsingItem()
                || patch.currentCompositeMotion != patch.currentLivingMotion) return;
        // A scatter laser spawns several bolts together. Play one visual recoil,
        // with no packet, item use, extra projectile, or client-side charge deduction.
        if (LAST_SHOT.getOrDefault(player, -1) == player.tickCount) return;
        LAST_SHOT.put(player, player.tickCount);
        patch.getAnimator().playShootingAnimation();
    }
}
