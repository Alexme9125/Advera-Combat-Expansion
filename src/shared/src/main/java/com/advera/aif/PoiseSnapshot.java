package com.advera.aif;

import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** Clientbound data for one viewer's rendering of a single ordinary mob. */
public record PoiseSnapshot(
        int id,
        UUID uuid,
        int current,
        int maximum,
        int phase,
        int ticksLeft,
        int priorityPlayerId,
        int priorityTicks,
        boolean spent,
        int executionPlayerId,
        boolean recent,
        int boss,
        int duration,
        int nodes,
        int part,
        Vec3 point,
        int hint,
        int shields,
        int layers) {
    public static final int WAITING = 5;

    /** Hints for an actual measured approach. A pending native move may still be playing. */
    public static final int DESCENDING = 7, TURN_LEFT = 8, TURN_RIGHT = 9, LOWER_HEAD = 10;

    public PoiseSnapshot(
            int id,
            UUID uuid,
            int current,
            int maximum,
            int phase,
            int ticksLeft,
            int priorityPlayerId,
            int priorityTicks,
            boolean spent,
            int executionPlayerId,
            boolean recent) {
        this(
                id,
                uuid,
                current,
                maximum,
                phase,
                ticksLeft,
                priorityPlayerId,
                priorityTicks,
                spent,
                executionPlayerId,
                recent,
                0,
                0,
                0,
                -1,
                Vec3.ZERO,
                0,
                0,
                0);
    }

    public static final int STAGGER = 1, BROKEN = 2, PROTECTED = 3, CLEAR = 4;

    /** Which mobs should show a poise bar in the client's world view. */
    public enum Visibility {
        COMBAT,
        TARGET,
        HEALTH,
        OFF
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeUUID(uuid);
        buf.writeVarInt(current);
        buf.writeVarInt(maximum);
        buf.writeByte(phase);
        buf.writeVarInt(ticksLeft);
        buf.writeVarInt(priorityPlayerId + 1);
        buf.writeVarInt(priorityTicks);
        buf.writeVarInt(executionPlayerId + 1);
        buf.writeByte((spent ? 1 : 0) | (recent ? 2 : 0));
        buf.writeVarInt(boss);
        if (boss != 0) {
            buf.writeVarInt(duration);
            buf.writeVarInt(nodes);
            buf.writeVarInt(part + 1);
            buf.writeDouble(point.x);
            buf.writeDouble(point.y);
            buf.writeDouble(point.z);
            buf.writeVarInt(hint);
            buf.writeVarInt(shields);
            buf.writeVarInt(layers);
        }
    }

    static PoiseSnapshot read(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        UUID uuid = buf.readUUID();
        int current = buf.readVarInt(), maximum = buf.readVarInt(), phase = buf.readUnsignedByte();
        int left = buf.readVarInt(), priority = buf.readVarInt() - 1, reserve = buf.readVarInt();
        int exec = buf.readVarInt() - 1, flags = buf.readUnsignedByte();
        int boss = buf.readVarInt();
        if (boss > 0)
            return new PoiseSnapshot(
                    id,
                    uuid,
                    current,
                    maximum,
                    phase,
                    left,
                    priority,
                    reserve,
                    (flags & 1) != 0,
                    exec,
                    (flags & 2) != 0,
                    boss,
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt() - 1,
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt());
        return new PoiseSnapshot(
                id,
                uuid,
                current,
                maximum,
                phase,
                left,
                priority,
                reserve,
                (flags & 1) != 0,
                exec,
                (flags & 2) != 0);
    }
}
