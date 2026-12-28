package com.advera.aif;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/** Shared reach test for attack admission, client prompts and the visual step. */
public final class ExecutionReach {
    private ExecutionReach() {}

    static boolean shield(ItemStack stack) {
        return !stack.isEmpty()
                && (stack.getItem() instanceof ShieldItem
                        || "SHIELD"
                                .equalsIgnoreCase(
                                        String.valueOf(
                                                EpicFightCapabilities.getItemStackCapability(stack)
                                                        .getWeaponCategory())));
    }

    static boolean shield(Player actor) {
        return shield(actor.getOffhandItem()) || shield(actor.getMainHandItem());
    }

    /** Surface of the standing box facing the actor, also used for ordinary contact particles. */
    public static Vec3 point(Player player, Mob mob) {
        Vec3 toward = player.position().subtract(mob.position()).multiply(1, 0, 1);
        double major = Math.max(Math.abs(toward.x), Math.abs(toward.z));
        double fraction = major < .01 ? 0 : Math.min(1, mob.getBbWidth() * .5 / major);
        return mob.position()
                .add(toward.scale(fraction))
                .add(0, Math.min(1.25, Math.max(.19, mob.getBbHeight() * .52)), 0);
    }

    /** Keep the vanilla look, line-of-sight and interaction-range checks at the call site. */
    public static boolean ordinary(Player player, Mob mob) {
        return fits(
                player,
                point(player, mob),
                PoiseWeapon.preview(player),
                player.isInWater() && mob.isInWater());
    }

    /** Use the same anchor for the prompt and the accepted attack, including swimming attacks. */
    public static boolean boss(Player player, Vec3 point, String kind) {
        return fits(
                player,
                point,
                kind == null ? PoiseWeapon.preview(player) : kind,
                player.isInWater());
    }

    private static boolean fits(Player actor, Vec3 point, String kind, boolean wet) {
        if (kind == null || point == null) return false;
        double x = point.x - actor.getX(), z = point.z - actor.getZ();
        double distance = Math.hypot(x, z);
        float reach = reach(actor, kind);
        double gap = distance - reach;
        if (gap <= 0) return true;
        return gap <= ExecutionFootwork.advance(wet)
                && clear(actor, new Vec3(x * gap / distance, 0, z * gap / distance), wet);
    }

    /** Preferred distance for the first contact. */
    public static float reach(Player actor, String kind) {
        return ExecutionFootwork.reach(kind, kind.equals("spear") && shield(actor));
    }

    static boolean clear(Player player, Vec3 delta, boolean wet) {
        var body = player.getBoundingBox();
        return player.level().noCollision(player, body.expandTowards(delta))
                && (wet || !player.level().noCollision(player, body.move(delta).move(0, -.12, 0)));
    }

    /** Move the presentation only within the room tested for the attack. */
    public static float step(Player actor, String kind, Vec3 point, boolean wet) {
        double x = point.x - actor.getX(), z = point.z - actor.getZ();
        double distance = Math.hypot(x, z);
        if (distance < .01) return 0;
        float reach = reach(actor, kind);
        // Leave room for the kneeling target. The paired dagger clip already
        // advances the hips during its thrust. Do not add a second step on top.
        if (kind.equals("dual_dagger")) reach += .23f;
        float near =
                switch (kind) {
                    case "quantum", "dual_quantum", "energy_red", "dual_dagger" -> reach;
                    default -> reach - .25f;
                };
        double gap = distance - Math.max(near, Math.min(distance, reach));
        float step = (float) Math.max(-.36, Math.min(ExecutionFootwork.advance(wet), gap));
        return step == 0 || clear(actor, new Vec3(x * step / distance, 0, z * step / distance), wet)
                ? step
                : 0;
    }
}
