package com.advera.aif;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Server-triggered execution sounds. The original weapon still owns its normal item callbacks. */
public final class ExecutionSounds {
    private static final ResourceLocation FOREST_BREAK =
            ResourceLocation.parse("twilightforest:item.twilightforest.glass_sword.break");
    private static final ResourceLocation GLASS_BREAK =
            ResourceLocation.parse("minecraft:block.glass.break");
    private static final Map<String, Supplier<SoundEvent>> EVENTS = new HashMap<>();
    private static final ThreadLocal<ServerPlayer> GLASS_STRIKE = new ThreadLocal<>();

    private ExecutionSounds() {}

    static void register(BiFunction<String, Supplier<SoundEvent>, Supplier<SoundEvent>> register) {
        for (String cue :
                List.of(
                        "shatter",
                        "slash",
                        "slam",
                        "pierce",
                        "saber.hit",
                        "saber.guard",
                        "saber.fold",
                        "saber.thrust",
                        "saber.bind",
                        "saber.release")) {
            String name = cue.startsWith("saber.") ? cue : "execution." + cue;
            ResourceLocation id = ResourceLocation.parse("aif:" + name);
            EVENTS.put(cue, register.apply(name, () -> SoundEvent.createVariableRangeEvent(id)));
        }
    }

    /** Resolve the sound only for a player holding a lit quantum saber in this hand. */
    public static SoundEvent impact(
            ServerPlayer player,
            net.minecraft.world.InteractionHand hand,
            boolean guard,
            SoundEvent original) {
        if (original == null || SaberLight.of(player.getItemInHand(hand)) == null) return original;
        var name = guard ? "saber.guard" : "saber.hit";
        var sound = EVENTS.get(name).get();
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info(
                    "[AIF_SABER] contact={} player={} hand={} replaced={}",
                    name,
                    player.getId(),
                    hand,
                    original.getLocation());
        return sound;
    }

    static void play(ServerPlayer player, Mob target, String cue, float volume, float pitch) {
        var sound = EVENTS.get(cue);
        if (sound == null) throw new IllegalArgumentException("Unknown execution sound " + cue);
        Vec3 point = BossBattle.anchor(target);
        if (point == null) point = ExecutionReach.point(player, target);
        player.serverLevel()
                .playSound(
                        null,
                        point.x,
                        point.y,
                        point.z,
                        sound.get(),
                        player.getSoundSource(),
                        volume,
                        pitch);
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info("[AIF_POISE] execution sound={} player={}", cue, player.getId());
    }

    // Only the synchronous weapon callback is in scope, never an entire animation or game tick.
    static void glassStrike(ServerPlayer player, Runnable strike) {
        ServerPlayer previous = GLASS_STRIKE.get();
        GLASS_STRIKE.set(player);
        try {
            strike.run();
        } finally {
            if (previous == null) GLASS_STRIKE.remove();
            else GLASS_STRIKE.set(previous);
        }
    }

    static boolean suppress(Level level, Vec3 position, Holder<SoundEvent> sound) {
        ServerPlayer player = GLASS_STRIKE.get();
        if (player == null
                || level != player.level()
                || sound == null
                || position.distanceToSqr(player.position()) > 1.0E-6) return false;
        ResourceLocation id = sound.value().getLocation();
        if (!FOREST_BREAK.equals(id) && !GLASS_BREAK.equals(id)) return false;
        if (Boolean.getBoolean("aif.audit"))
            Fighters.LOG.info("[AIF_POISE] muted glass callback={} player={}", id, player.getId());
        return true;
    }
}
