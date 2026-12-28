package com.advera.aif;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Observes Cataclysm's item calls. The client cue never performs an attack or moves a player. */
public final class CatActions {
    private CatActions() {}

    private record Use(
            CatSkill skill, InteractionHand hand, boolean alternate, int ticks, long time) {}

    private static final class Release {
        final Use use;
        boolean effect;

        Release(Use use) {
            this.use = use;
        }
    }

    private static final Map<ServerPlayer, Release> RELEASING = new WeakHashMap<>();
    private static final Map<ServerPlayer, Use> SENT = new WeakHashMap<>();

    /** Capture hand and held time before the original item can be thrown or exhausted. */
    public static void beginRelease(ServerPlayer player, ItemStack held) {
        RELEASING.remove(player);
        CatSkill skill = CatSkill.of(held);
        if (skill == null
                || skill.full == 0
                || held != player.getUseItem()
                || !player.isUsingItem()) return;
        int elapsed = player.getTicksUsingItem();
        if (elapsed < skill.minimum) return;
        if (skill.paired()
                && (CatSkill.of(player.getMainHandItem()) != skill
                        || CatSkill.of(player.getOffhandItem()) != skill)) return;
        boolean alt = skill.alternate(player.isShiftKeyDown(), player.getXRot());
        // Ordinary lowering isn't a successful timed block. A sneaking flame shield can charge.
        if (skill == CatSkill.AZURE_SEA_SHIELD
                || skill == CatSkill.BULWARK_OF_THE_FLAME && (!alt || player.isFallFlying()))
            return;
        RELEASING.put(
                player,
                new Release(
                        new Use(
                                skill,
                                player.getUsedItemHand(),
                                alt,
                                elapsed,
                                player.level().getGameTime())));
    }

    // An accepted entity is reliable even if the server has set the native cooldown to zero.
    static void spawned(ServerPlayer owner, CatPoisePower power) {
        var release = RELEASING.get(owner);
        if (release == null) return;
        var use = release.use;
        if (CatPoisePower.action(use.skill().path, use.alternate(), 0) == power)
            release.effect = true;
    }

    /** Called only on normal return from ItemStack.releaseUsing. */
    public static void endRelease(ServerPlayer player) {
        var release = RELEASING.remove(player);
        if (release == null || release.use.time() != player.level().getGameTime()) return;
        boolean needsEffect =
                switch (release.use.skill()) {
                    case THE_INCINERATOR,
                            THE_IMMOLATOR,
                            GAUNTLET_OF_MAELSTROM,
                            BRONTES,
                            ASTRAPE,
                            CERAUNUS,
                            CURSED_BOW,
                            WRATH_OF_THE_DESERT,
                            WITHER_ASSAULT_SHOULDER_WEAPON,
                            VOID_ASSAULT_SHOULDER_WEAPON ->
                            true;
                    default -> false;
                };
        if (!needsEffect || release.effect) send(player, release.use);
    }

    /** A shield counter is driven by a real block, not the end of a use animation. */
    public static void counter(ServerPlayer player, String path) {
        if (player == null || !player.isUsingItem()) return;
        var stack = player.getUseItem();
        var skill = CatSkill.of(stack);
        if ((skill == CatSkill.AZURE_SEA_SHIELD || skill == CatSkill.BULWARK_OF_THE_FLAME)
                && skill.path.equals(path))
            send(
                    player,
                    new Use(
                            skill,
                            player.getUsedItemHand(),
                            false,
                            player.getTicksUsingItem(),
                            player.level().getGameTime()));
    }

    /** A successful native use or useOn. Do not turn right-clicking air into a block cast. */
    public static void instant(ServerPlayer player, InteractionHand hand, String path) {
        if (player == null || hand == null) return;
        ItemStack held = player.getItemInHand(hand);
        var skill = CatSkill.of(held);
        if (skill == null || !skill.path.equals(path)) return;
        send(
                player,
                new Use(
                        skill,
                        hand,
                        skill.alternate(player.isShiftKeyDown(), player.getXRot()),
                        0,
                        player.level().getGameTime()));
    }

    /** Cataclysm has committed one of its two left-click effects. */
    public static void left(ServerPlayer player, ItemStack stack) {
        var skill = CatSkill.of(stack);
        if (player == null || skill == null) return;
        var hand =
                stack == player.getOffhandItem()
                        ? InteractionHand.OFF_HAND
                        : InteractionHand.MAIN_HAND;
        send(
                player,
                new Use(
                        skill,
                        hand,
                        skill == CatSkill.TIDAL_CLAWS,
                        0,
                        player.level().getGameTime()));
    }

    static void leave(ServerPlayer player) {
        RELEASING.remove(player);
        SENT.remove(player);
    }

    static void clear() {
        RELEASING.clear();
        SENT.clear();
    }

    private static void send(ServerPlayer p, Use use) {
        if (!p.isAlive() || p.isRemoved() || p.isSpectator() || PoiseCombat.held(p)) return;
        Use last = SENT.put(p, use);
        if (last != null
                && last.time() == use.time()
                && last.skill() == use.skill()
                && last.hand() == use.hand()) return;
        CatCue cue = new CatCue(p.getId(), p.getUUID(), use.skill(), use.hand(), use.alternate());
        if (p.connection != null) PoiseSync.cast(p, cue);
        for (ServerPlayer other :
                p.serverLevel().getChunkSource().chunkMap.getPlayers(p.chunkPosition(), false))
            if (other != p && other.connection != null && other.distanceToSqr(p) < 96 * 96)
                PoiseSync.cast(other, cue);
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_CAST] player={} release={} hand={} alt={} held={}",
                    p.getId(),
                    use.skill().path,
                    use.hand(),
                    use.alternate(),
                    use.ticks());
    }
}
