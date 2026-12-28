package com.advera.aif;

import java.util.Locale;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** A single clientbound cue per confirmed strike. All debris and waves are local visuals. */
public final class ExecutionEffects {
    private ExecutionEffects() {}

    /** Fixed wire order and weapon-specific visual palette, reach, recoil and ground radius. */
    public enum Weapon {
        DAGGER(0xffc364, .65, .63, 0),
        DUAL_DAGGER(0xff9772, .68, .68, 0),
        SWORD(0xffcf69, .95, .91, 0),
        DUAL_SWORD(0xffb853, .87, .98, 0),
        KATANA(0x9bdcff, 1.27, .94, 0),
        LONGSWORD(0xffdb83, 1.09, 1.09, 1.65),
        SPEAR(0xbdebf8, 1.19, 1, 0),
        AXE(0xff9143, 1.04, 1.18, 2.06),
        GREATSWORD(0xffbe55, 1.34, 1.36, 2.87),
        HAMMER(0xffab42, 1.07, 1.5, 3.27),
        FIST(0xffab6b, .64, .89, 1.22),
        TOOL(0xf3c070, .81, .94, 1.48),
        ENERGY(0x62dcff, 1.18, .97, 0),
        GLASS(0x95eaff, .77, .97, 0),
        QUANTUM(0x53caff, 1.18, 1.12, 0),
        DUAL_QUANTUM(0x53caff, 1.18, 1.12, 0),
        ENERGY_RED(0xff4538, 1.18, 1.14, 0);

        /** Only quantum blades have independent dyes. */
        public boolean quantum() {
            return this == QUANTUM || this == DUAL_QUANTUM || this == ENERGY_RED;
        }

        public final int color;
        public final float reach, impulse, radius;

        Weapon(int color, double reach, double impulse, double radius) {
            this.color = color;
            this.reach = (float) reach;
            this.impulse = (float) impulse;
            this.radius = (float) radius;
        }
    }

    /** IDs refer only to existing entities on the same tracking connection. */
    public record Contact(
            int attacker,
            int victim,
            Weapon weapon,
            int index,
            boolean last,
            boolean redBlade,
            boolean otherRed,
            boolean leftLead) {
        /** Preserve the default palette for existing senders. */
        public Contact(int attacker, int victim, Weapon weapon, int index, boolean last) {
            this(attacker, victim, weapon, index, last, false, false, false);
        }

        /** Single-blade contact with a saved dye. */
        public Contact(
                int attacker,
                int victim,
                Weapon weapon,
                int index,
                boolean last,
                boolean redBlade) {
            this(attacker, victim, weapon, index, last, redBlade, false, false);
        }

        /** Tint only the weapon streak and sparks, leaving the target's effects unchanged. */
        public int color() {
            return redBlade ? SaberLight.RED.middle : weapon.color;
        }

        /** Direction follows the committed hand and changes on the return cut. */
        public int side() {
            // The fourth dagger beat drives the same wrist forward after the third hook.
            int direction =
                    weapon == Weapon.DUAL_DAGGER && index == 3 ? 1 : (index & 1) == 0 ? 1 : -1;
            return leftLead ? -direction : direction;
        }

        /** The impact mark follows the plane of the authored cut, even on an early kill. */
        public int cutAngle() {
            if (weapon == Weapon.ENERGY_RED) return 16;
            if (index == 2) return weapon == Weapon.DUAL_QUANTUM ? 59 : 61;
            if (weapon == Weapon.DUAL_QUANTUM) return -33;
            return (index == 0) == redBlade ? -37 : -4;
        }

        /** A lethal intermediate contact uses the existing last bit and its original index. */
        public int earlyKillTick() {
            if (!last) return -1;
            var hits = ExecutionBeats.forWeapon(weapon.name().toLowerCase(Locale.ROOT)).contacts();
            return index >= 0 && index + 1 < hits.size() ? hits.get(index).tick() : -1;
        }

        /** True only for the authored finishing blow, never an early lethal hit. */
        public boolean finisher() {
            return last && earlyKillTick() < 0;
        }

        /** Directional compression of this contact, independent of ground particle radius. */
        public float compression() {
            if (!finisher()) return 0;
            return switch (weapon) {
                case HAMMER -> 1f;
                case GREATSWORD -> .94f;
                case AXE -> .8f;
                case TOOL -> .73f;
                case LONGSWORD -> .5f;
                case DAGGER, DUAL_DAGGER -> .32f;
                case DUAL_SWORD -> .51f;
                case GLASS -> .42f;
                case QUANTUM, DUAL_QUANTUM -> -.46f;
                default -> 0;
            };
        }

        /** Resolve the contact in the shared beat table instead of sending another animation ID. */
        public boolean piercing() {
            if (weapon == Weapon.ENERGY_RED) return index < 2;
            if (weapon == Weapon.GLASS && !last) return true;
            var sequence = ExecutionBeats.forWeapon(weapon.name().toLowerCase(Locale.ROOT));
            return sequence != null
                    && index >= 0
                    && index < sequence.contacts().size()
                    && "pierce".equals(sequence.contacts().get(index).cue());
        }

        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(attacker);
            buf.writeVarInt(victim);
            buf.writeEnum(weapon);
            // Low nibble is the contact index. The flags are snapshotted on the server so
            // a discharged or swapped weapon cannot recolor the last blow on a remote client.
            buf.writeByte(
                    index
                            | (last ? 128 : 0)
                            | (redBlade ? 64 : 0)
                            | (otherRed ? 32 : 0)
                            | (leftLead ? 16 : 0));
        }

        static Contact read(FriendlyByteBuf buf) {
            int attacker = buf.readVarInt(), victim = buf.readVarInt();
            Weapon weapon = buf.readEnum(Weapon.class);
            int flags = buf.readUnsignedByte();
            return new Contact(
                    attacker,
                    victim,
                    weapon,
                    flags & 15,
                    (flags & 128) != 0,
                    (flags & 64) != 0,
                    (flags & 32) != 0,
                    (flags & 16) != 0);
        }
    }

    /**
     * Send an impact on a confirmed contact, including the glass sword planting before it snaps.
     */
    public static void hit(ServerPlayer player, Mob target, String kind, int index, boolean last) {
        hit(player, target, kind, index, last, false, false, false);
    }

    static void hit(
            ServerPlayer player,
            Mob target,
            String kind,
            int index,
            boolean last,
            boolean redBlade,
            boolean otherRed,
            boolean leftLead) {
        var level = player.serverLevel();
        if (target.level() != level) return;
        Weapon weapon;
        try {
            weapon = Weapon.valueOf(kind.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unsupported) {
            return;
        }
        var message =
                new Contact(
                        player.getId(),
                        target.getId(),
                        weapon,
                        index,
                        last,
                        redBlade,
                        otherRed,
                        leftLead);
        for (var viewer :
                level.getChunkSource().chunkMap.getPlayers(target.chunkPosition(), false)) {
            if (viewer.connection != null && viewer.distanceToSqr(target) <= 1024)
                PoiseSync.impact(viewer, message);
        }
    }
}
