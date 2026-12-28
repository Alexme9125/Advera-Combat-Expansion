package com.advera.aif;

import com.advera.aif.ExecutionEffects.Contact;
import com.advera.aif.PoiseSnapshot.Visibility;
import com.advera.aif.client.BossAttackScene;
import com.advera.aif.client.CatPoseState;
import com.advera.aif.client.PoiseClient;
import com.advera.aif.client.PoiseImpact;
import com.advera.aif.client.RadiantTrail;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server-authored combat cues and a payload-free input request. */
public final class PoiseSync {
    private static final ResourceLocation ID = ResourceLocation.parse("aif:poise");
    private static final String PROTOCOL = "10";
    private static ModConfigSpec.EnumValue<Visibility> visibility;

    private record Press(ManualInput input) implements CustomPacketPayload {
        static final Type<Press> TYPE = new Type<>(ResourceLocation.parse("aif:manual_input"));
        static final StreamCodec<RegistryFriendlyByteBuf, Press> CODEC =
                StreamCodec.of(
                        (buf, msg) -> msg.input.write(buf),
                        buf -> new Press(ManualInput.read(buf)));

        @Override
        public Type<Press> type() {
            return TYPE;
        }
    }

    /** Submit a combat key press from the local client. */
    public static void input(ManualInput input) {
        PacketDistributor.sendToServer(new Press(input));
    }

    private record Progress(int bits) implements CustomPacketPayload {
        static final Type<Progress> TYPE =
                new Type<>(ResourceLocation.parse("aif:manual_progress"));
        static final StreamCodec<RegistryFriendlyByteBuf, Progress> CODEC =
                StreamCodec.of(
                        (buf, msg) -> buf.writeVarInt(msg.bits()),
                        buf -> new Progress(buf.readVarInt()));

        @Override
        public Type<Progress> type() {
            return TYPE;
        }
    }

    static void progress(ServerPlayer p, int bits) {
        PacketDistributor.sendToPlayer(p, new Progress(bits));
    }

    private record Update(PoiseSnapshot state) implements CustomPacketPayload {
        private static final Type<Update> TYPE = new Type<>(ID);
        private static final StreamCodec<RegistryFriendlyByteBuf, Update> CODEC =
                StreamCodec.of(
                        (buf, msg) -> msg.state.write(buf),
                        buf -> new Update(PoiseSnapshot.read(buf)));

        @Override
        public Type<Update> type() {
            return TYPE;
        }
    }

    private record Impact(Contact hit) implements CustomPacketPayload {
        private static final Type<Impact> TYPE = new Type<>(ResourceLocation.parse("aif:impact"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Impact> CODEC =
                StreamCodec.of(
                        (buf, msg) -> msg.hit.write(buf), buf -> new Impact(Contact.read(buf)));

        @Override
        public Type<Impact> type() {
            return TYPE;
        }
    }

    private record Wave(WaveCue cue) implements CustomPacketPayload {
        private static final Type<Wave> TYPE = new Type<>(ResourceLocation.parse("aif:wave"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Wave> CODEC =
                StreamCodec.of(
                        (buf, msg) -> msg.cue.write(buf), buf -> new Wave(WaveCue.read(buf)));

        @Override
        public Type<Wave> type() {
            return TYPE;
        }
    }

    private record Cast(CatCue cue) implements CustomPacketPayload {
        private static final Type<Cast> TYPE = new Type<>(ResourceLocation.parse("aif:cast"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Cast> CODEC =
                StreamCodec.of((buf, msg) -> msg.cue.write(buf), buf -> new Cast(CatCue.read(buf)));

        @Override
        public Type<Cast> type() {
            return TYPE;
        }
    }

    private record Attack(BossAction cue) implements CustomPacketPayload {
        private static final Type<Attack> TYPE =
                new Type<>(ResourceLocation.parse("aif:boss_attack"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Attack> CODEC =
                StreamCodec.of(
                        (buf, msg) -> msg.cue.write(buf), buf -> new Attack(BossAction.read(buf)));

        @Override
        public Type<Attack> type() {
            return TYPE;
        }
    }

    static void attack(ServerPlayer viewer, BossAction cue) {
        PacketDistributor.sendToPlayer(viewer, new Attack(cue));
    }

    static void cast(ServerPlayer viewer, CatCue cue) {
        PacketDistributor.sendToPlayer(viewer, new Cast(cue));
    }

    private record AirSwing() implements CustomPacketPayload {
        private static final Type<AirSwing> TYPE =
                new Type<>(ResourceLocation.parse("aif:air_swing"));
        private static final StreamCodec<RegistryFriendlyByteBuf, AirSwing> CODEC =
                StreamCodec.unit(new AirSwing());

        @Override
        public Type<AirSwing> type() {
            return TYPE;
        }
    }

    /** Send one launch or contact to a nearby observer. */
    public static void wave(ServerPlayer viewer, WaveCue cue) {
        if (viewer.connection != null) PacketDistributor.sendToPlayer(viewer, new Wave(cue));
    }

    /**
     * Report an ordinary-mode air swing. The server resolves the weapon, direction and cooldown.
     */
    public static void swingInAir() {
        PacketDistributor.sendToServer(new AirSwing());
    }

    static void impact(ServerPlayer viewer, Contact hit) {
        PacketDistributor.sendToPlayer(viewer, new Impact(hit));
    }

    private PoiseSync() {}

    /** Install during mod construction on both physical sides. */
    public static void init(IEventBus bus) {
        var config = new ModConfigSpec.Builder();
        visibility =
                config.comment(
                                "Poise bars: COMBAT (target, recent opponents and breaks), TARGET, HEALTH (Epic Fight health bars), OFF.")
                        .defineEnum("poiseBars", Visibility.COMBAT);
        ModLoadingContext.get()
                .getActiveContainer()
                .registerConfig(ModConfig.Type.CLIENT, config.build());
        bus.addListener(PoiseSync::register);
    }

    private static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL)
                .playToClient(
                        Progress.TYPE,
                        Progress.CODEC,
                        (msg, ctx) -> com.advera.aif.client.ManualKeys.progress(msg.bits()))
                .playToServer(
                        Press.TYPE,
                        Press.CODEC,
                        (msg, ctx) -> {
                            if (ctx.player() instanceof ServerPlayer player)
                                ManualCombat.press(player, msg.input);
                        })
                .playToClient(
                        Update.TYPE, Update.CODEC, (msg, ctx) -> PoiseClient.receive(msg.state))
                .playToClient(Impact.TYPE, Impact.CODEC, (msg, ctx) -> PoiseImpact.receive(msg.hit))
                .playToClient(Wave.TYPE, Wave.CODEC, (msg, ctx) -> RadiantTrail.receive(msg.cue))
                .playToClient(Cast.TYPE, Cast.CODEC, (msg, ctx) -> CatPoseState.receive(msg.cue))
                .playToClient(
                        Attack.TYPE, Attack.CODEC, (msg, ctx) -> BossAttackScene.receive(msg.cue))
                .playToServer(
                        AirSwing.TYPE,
                        AirSwing.CODEC,
                        (msg, ctx) -> {
                            if (ctx.player() instanceof ServerPlayer player)
                                RadiantWaves.swingInAir(player);
                        });
    }

    /** Read the local player's HUD preference. */
    public static Visibility visibility() {
        return visibility.get();
    }

    /** Synchronize a tracking player's bar, lockout and remaining animation times in game ticks. */
    public static void send(
            ServerPlayer viewer,
            Mob mob,
            int current,
            int maximum,
            int phase,
            int ticksLeft,
            int priorityPlayerId,
            int priorityTicks,
            boolean spent,
            int executionPlayerId,
            boolean recent) {
        if (viewer.connection == null) return;
        var snapshot =
                new PoiseSnapshot(
                        mob.getId(),
                        mob.getUUID(),
                        current,
                        maximum,
                        phase,
                        ticksLeft,
                        priorityPlayerId,
                        priorityTicks,
                        spent,
                        executionPlayerId,
                        recent);
        sync(viewer, snapshot);
    }

    static void sync(ServerPlayer viewer, PoiseSnapshot snapshot) {
        if (viewer.connection == null) return;
        PacketDistributor.sendToPlayer(viewer, new Update(snapshot));
    }
}
