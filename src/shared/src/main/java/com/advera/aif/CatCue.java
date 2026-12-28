package com.advera.aif;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;

/**
 * A server-confirmed release, instant cast or shield counter. Holding is already synchronized by
 * the game.
 */
public record CatCue(
        int actor, UUID uuid, CatSkill skill, InteractionHand hand, boolean alternate) {
    void write(FriendlyByteBuf b) {
        b.writeVarInt(actor);
        b.writeUUID(uuid);
        b.writeEnum(skill);
        b.writeEnum(hand);
        b.writeBoolean(alternate);
    }

    static CatCue read(FriendlyByteBuf b) {
        return new CatCue(
                b.readVarInt(),
                b.readUUID(),
                b.readEnum(CatSkill.class),
                b.readEnum(InteractionHand.class),
                b.readBoolean());
    }
}
