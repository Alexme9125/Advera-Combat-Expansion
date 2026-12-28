package com.advera.aif;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** One server-authored slash. Zero remaining ticks marks its exact contact point. */
public record WaveCue(int id, Vec3 origin, Vec3 step, float tilt, int ticks) {
    void write(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
        buf.writeDouble(origin.x);
        buf.writeDouble(origin.y);
        buf.writeDouble(origin.z);
        buf.writeDouble(step.x);
        buf.writeDouble(step.y);
        buf.writeDouble(step.z);
        buf.writeFloat(tilt);
        buf.writeByte(ticks);
    }

    static WaveCue read(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        var origin = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        var step = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        return new WaveCue(id, origin, step, buf.readFloat(), buf.readUnsignedByte());
    }
}
