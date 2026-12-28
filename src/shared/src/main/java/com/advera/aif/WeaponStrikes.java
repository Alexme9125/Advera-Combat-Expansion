package com.advera.aif;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import yesman.epicfight.api.animation.types.AttackAnimation;
import yesman.epicfight.api.animation.types.DynamicAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Resolve actions per attack phase. A sword swing does not depend on how many targets it hits. */
public final class WeaponStrikes {
    /** Implemented by the two optional Cataclysm items that provide a left-click callback. */
    public interface LeftClick {
        /** Delegate targeting, charge, durability and projectile creation to the installed item. */
        boolean onLeftClick(ItemStack stack, LivingEntity player);
    }

    private record Miss(AttackAnimation attack, InteractionHand hand, ItemStack item) {}

    private static final Map<ServerPlayer, Miss> MISSES = new WeakHashMap<>();

    private WeaponStrikes() {}

    /** Forget a candidate if its last animation was interrupted by a different attack. */
    public static void begin(ServerPlayer player) {
        MISSES.remove(player);
    }

    static void clear() {
        MISSES.clear();
        CatActions.clear();
    }

    static void leave(ServerPlayer player) {
        CatActions.leave(player);
        MISSES.remove(player);
    }

    /** Epic Fight sends a logical hand on Forge and an already mirrored hand on NeoForge. */
    public static void strike(
            ServerPlayerPatch patch, AttackAnimation attack, InteractionHand logical) {
        var player = patch.getOriginal();
        if (!patch.isEpicFightMode() || PoiseCombat.held(player)) return;
        var hand = PoisePlatform.animationHand(patch, logical);
        BossReturn.strike(player);
        RadiantWaves.strike(patch, attack, hand);
        ItemStack stack = player.getItemInHand(hand);
        // Single-claw boxing opens with the empty hand. The equipped claw still owns an air
        // click. An actual hit is left entirely to the hand that made contact.
        if (stack.isEmpty()
                && hand != patch.getPrimaryHand()
                && PoiseWeapon.id(player.getItemInHand(patch.getPrimaryHand()))
                        .equals("cataclysm:tidal_claws")) {
            hand = patch.getPrimaryHand();
            stack = player.getItemInHand(hand);
        }
        if (!(stack.getItem() instanceof LeftClick)) return;
        var id = attack.getAccessor().registryName();
        if (id == null || !id.getNamespace().equals("epicfight")) return;
        String path = id.getPath();
        boolean basic =
                switch (PoiseWeapon.id(stack)) {
                    case "cataclysm:ancient_spear" ->
                            path.startsWith("biped/combat/spear_onehand_auto")
                                    || path.startsWith("biped/combat/spear_twohand_auto");
                    case "cataclysm:tidal_claws" -> path.startsWith("biped/combat/fist_auto");
                    default -> false;
                };
        if (basic) MISSES.put(player, new Miss(attack, hand, stack));
    }

    /** Wait for the entire collision window. Normal hits already have the item's hurtEnemy path. */
    public static void afterCollisions(
            ServerPlayer player,
            LivingEntityPatch<?> patch,
            AttackAnimation attack,
            AssetAccessor<? extends DynamicAnimation> playing) {
        Miss pending = MISSES.get(player);
        if (pending == null || pending.attack() != attack) return;
        if (!patch.getCurrentlyAttackTriedEntities().isEmpty()) {
            MISSES.remove(player);
            return;
        }
        var playback = patch.getAnimator().getPlayerFor(playing);
        if (playback == null
                || playing.get().getState(patch, playback.getElapsedTime()).attacking()) return;
        MISSES.remove(player);
        ItemStack stack = pending.item();
        if (player.getItemInHand(pending.hand()) != stack
                || stack.isEmpty()
                || player.isSpectator()
                || !player.isAlive()
                || !PoiseWeapon.battle(player)
                || player.isUsingItem()
                || PoiseCombat.held(player)
                || player.getCooldowns().isOnCooldown(stack.getItem())
                || player.pick(PoisePlatform.reach(player), 1, false).getType()
                        != HitResult.Type.MISS) return;
        boolean used = ((LeftClick) stack.getItem()).onLeftClick(stack, player);
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_NATIVE] miss={} hand={} used={}",
                    PoiseWeapon.id(stack),
                    pending.hand(),
                    used);
    }
}
