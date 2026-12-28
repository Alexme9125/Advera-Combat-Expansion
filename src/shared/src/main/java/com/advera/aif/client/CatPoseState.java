package com.advera.aif.client;

import com.advera.aif.CatCue;
import com.advera.aif.CatSkill;
import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Read-only animation view. Nothing in this class fires an item or modifies its use clock. */
public record CatPoseState(
        String weapon,
        InteractionHand hand,
        float ticks,
        float progress,
        boolean releasing,
        boolean alternate) {
    private record Release(CatCue cue, long start) {}

    private static final Map<Player, Release> ACTIVE = new WeakHashMap<>();

    /** Start on receipt so interpolation is independent of client clock drift. */
    public static void receive(CatCue cue) {
        var level = Minecraft.getInstance().level;
        if (level == null
                || !(level.getEntity(cue.actor()) instanceof Player p)
                || !cue.uuid().equals(p.getUUID())) return;
        ACTIVE.put(p, new Release(cue, level.getGameTime()));
        if (Boolean.getBoolean("aif.audit"))
            LogUtils.getLogger()
                    .info(
                            "[AIF_CAST_CLIENT] player={} release={} hand={} alt={}",
                            cue.actor(),
                            cue.skill().path,
                            cue.hand(),
                            cue.alternate());
    }

    /** The next real attack takes precedence over a cosmetic recovery animation. */
    public static void cancel(Player player) {
        ACTIVE.remove(player);
    }

    /** Inspect the native use hand and elapsed ticks or the committed release for this player. */
    public static CatPoseState sample(Player player, float partialTick) {
        if (!player.isAlive()
                || player.isSpectator()
                || player.isRemoved()
                || PoiseClient.isExecuting(player)) {
            ACTIVE.remove(player);
            return null;
        }
        var r = ACTIVE.get(player);
        if (r != null) {
            var cue = r.cue();
            var skill = cue.skill();
            float t = player.level().getGameTime() - r.start() + partialTick;
            ItemStack stack = player.getItemInHand(cue.hand());
            // A legitimately thrown spear may already have left the hand.
            if (t >= 0
                    && t < skill.recovery
                    && (CatSkill.of(stack) == skill
                            || stack.isEmpty()
                                    && (skill == CatSkill.CORAL_SPEAR
                                            || skill == CatSkill.CORAL_BARDICHE))
                    && (!player.isUsingItem()
                            || player.getUsedItemHand() == cue.hand()
                                    && (t < 2 || player.getTicksUsingItem() > t))) {
                return new CatPoseState(
                        skill.path, cue.hand(), t, t / skill.recovery, true, cue.alternate());
            }
            ACTIVE.remove(player);
        }
        if (!player.isUsingItem()) return null;
        var skill = CatSkill.of(player.getUseItem());
        if (skill == null || skill.full <= 0) return null;
        var hand = player.getUsedItemHand();
        if (skill.paired()
                && (CatSkill.of(player.getMainHandItem()) != skill
                        || CatSkill.of(player.getOffhandItem()) != skill)) return null;
        float t = Math.max(0, player.getTicksUsingItem() + partialTick);
        return new CatPoseState(
                skill.path,
                hand,
                t,
                Math.min(1, t / skill.full),
                false,
                skill.alternate(player.isShiftKeyDown(), player.getXRot()));
    }
}
