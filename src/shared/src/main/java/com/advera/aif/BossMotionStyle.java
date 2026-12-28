package com.advera.aif;

/**
 * Presentation in encounter order. Rotations are local degrees, sink is a fraction of standing
 * height. The final angle is a separate buoyant roll for submerged creatures.
 */
public enum BossMotionStyle {
    NAGA(Stroke.SLICE, 0xb4ef76, 12, 45, 23, 18, 0),
    LICH(Stroke.BIND, 0xb58dff, 19, -11, 10, 19, 0),
    MINOSHROOM(Stroke.LIFT, 0xffa474, 24, -14, -12, 12, 0),
    FOREST_HYDRA(Stroke.JAW, 0xe7b568, 3, 0, 0, 2, 0),
    PHANTOM(Stroke.BREACH, 0x8eeae0, 15, 13, -15, 15, 0),
    GHAST(Stroke.RISE, 0xeea6ae, 8, -3, 11, 7, 0),
    YETI(Stroke.LIFT, 0xbcf4ff, 27, 7, -6, 16, 0),
    SNOW_QUEEN(Stroke.BIND, 0x77dfff, 12, -14, 19, 7, 0),
    SLIDER(Stroke.DRIVE, 0xffda72, 3, 3, -4, 10, 0),
    VALKYRIE(Stroke.BIND, 0xffdf84, 18, 15, 9, 19, 0),
    SUN(Stroke.DRIVE, 0x71eafa, 5, -7, -7, 5, 0),
    MONSTROSITY(Stroke.HEAVE, 0xff7d37, 18, 4, -4, 12, 0),
    GUARDIAN(Stroke.LIFT, 0xba80f7, 20, -10, 16, 14, 0),
    IGNIS(Stroke.REVERSE, 0xff7930, 19, 15, -12, 16, 0),
    HARBINGER(Stroke.RISE, 0xff795b, 18, 5, 19, 16, 0),
    LEVIATHAN(Stroke.JAW, 0x6dd6ff, 6, -12, 35, 4, 69),
    REMNANT(Stroke.HOOK, 0xfdcc79, 11, 12, -14, 11, 0),
    MALEDICTUS(Stroke.BIND, 0x9decf5, 17, -18, 23, 13, 0),
    SCYLLA(Stroke.HOOK, 0x85e0fe, 14, 14, -14, 13, -44),
    ENDER_GOLEM(Stroke.LIFT, 0xd282ff, 21, 14, 8, 17, 0),
    REVENANT(Stroke.HOOK, 0xffba42, 9, 21, -18, 8, 0),
    BERSERKER(Stroke.REVERSE, 0xff7141, 24, 6, -7, 13, 0),
    CRAB(Stroke.HEAVE, 0xe5a0ff, 4, -9, 23, 4, 38),
    CORAL_GOLEM(Stroke.SLICE, 0xffa685, 16, -17, 9, 13, 38),
    CORALSSUS(Stroke.LIFT, 0xff8a82, 21, 16, -11, 18, -47),
    PROWLER(Stroke.HEAVE, 0xea7164, 15, -7, -12, 8, 0),
    KOBOLEDIATOR(Stroke.BIND, 0xffca57, 18, -19, 15, 18, 0),
    WADJET(Stroke.REVERSE, 0xf3da71, 16, 19, -19, 12, 0),
    APTRGANGR(Stroke.BREACH, 0x96c7ea, 14, -14, 31, 15, 0),
    CLAWDIAN(Stroke.HOOK, 0xeb7859, 12, 7, -31, 8, -62),
    FIRE_DRAGON(Stroke.HOOK, 0xff753c, 8, -9, -10, 9, 0),
    ICE_DRAGON(Stroke.JAW, 0x91e5ff, 7, 12, 13, 11, 42),
    LIGHTNING_DRAGON(Stroke.REVERSE, 0xc092ff, 8, 14, -13, 10, 0),
    CYCLOPS(Stroke.LIFT, 0xffbc73, 23, 8, 13, 18, 0),
    GORGON(Stroke.REVERSE, 0x85ef9d, 15, -19, -9, 14, 0),
    SERPENT(Stroke.JAW, 0x5ddbbd, 9, -12, 41, 7, 79),
    HYDRA(Stroke.JAW, 0x95dc78, 9, 7, 8, 8, 0),
    QUEEN(Stroke.SLICE, 0xe2ad5a, 11, 16, -18, 10, 0);

    public enum Stroke {
        SLICE,
        BIND,
        LIFT,
        JAW,
        BREACH,
        RISE,
        DRIVE,
        HEAVE,
        REVERSE,
        HOOK
    }

    private static final BossMotionStyle[] ORDER = values();
    public final Stroke stroke;
    public final int color, pitch, turn, bank, sink, roll;

    BossMotionStyle(Stroke stroke, int color, int pitch, int turn, int bank, int sink, int roll) {
        this.stroke = stroke;
        this.color = color;
        this.pitch = pitch;
        this.turn = turn;
        this.bank = bank;
        this.sink = sink;
        this.roll = roll;
    }

    /** Resolve only a supported boss snapshot. Ordinary mobs never enter this layer. */
    public static BossMotionStyle of(int number) {
        return number > 0 && number <= ORDER.length ? ORDER[number - 1] : null;
    }
}
