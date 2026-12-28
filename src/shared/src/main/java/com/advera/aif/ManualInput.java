package com.advera.aif;

import net.minecraft.network.FriendlyByteBuf;

/**
 * A key press and two ternary movement axes. Targets, slots, costs and timers belong to the server.
 */
public record ManualInput(int key, int forward, int left) {
    public static final int STEP = 1, MOVE = 2, ART = 3, COUNTER = 4;

    void write(FriendlyByteBuf buf) {
        buf.writeByte(key);
        buf.writeByte(forward);
        buf.writeByte(left);
    }

    static ManualInput read(FriendlyByteBuf buf) {
        return new ManualInput(buf.readUnsignedByte(), buf.readByte(), buf.readByte());
    }

    boolean valid() {
        return key >= STEP && key <= COUNTER && Math.abs(forward) <= 1 && Math.abs(left) <= 1;
    }
}
