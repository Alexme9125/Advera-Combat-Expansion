package com.advera.aif;

import com.advera.aif.ExecutionEffects.Contact;
import com.advera.aif.PoiseSnapshot.Visibility;
import com.advera.aif.client.BossAttackScene;
import com.advera.aif.client.CatPoseState;
import com.advera.aif.client.PoiseClient;
import com.advera.aif.client.PoiseImpact;
import com.advera.aif.client.RadiantTrail;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Server-authored combat cues and a payload-free input request. */
public final class PoiseSync {
    private static final ResourceLocation ID = ResourceLocation.parse("aif:poise");
    private static final String PROTOCOL = "10";
    private static ForgeConfigSpec.EnumValue<Visibility> visibility;
    private static final SimpleChannel CHANNEL =
            NetworkRegistry.newSimpleChannel(
                    ID, () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private PoiseSync() {}

    /** Submit a combat key press from the local client. */
    public static void input(ManualInput input) {
        CHANNEL.sendToServer(input);
    }

    private record Progress(int bits) {}

    static void progress(ServerPlayer p, int bits) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Progress(bits));
    }

    private record AirSwing() {}

    /** Install during mod construction on both physical sides. */
    public static void init(IEventBus bus) {
        var config = new ForgeConfigSpec.Builder();
        visibility =
                config.comment(
                                "Poise bars: COMBAT (target, recent opponents and breaks), TARGET, HEALTH (Epic Fight health bars), OFF.")
                        .defineEnum("poiseBars", Visibility.COMBAT);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, config.build());
        CHANNEL.messageBuilder(PoiseSnapshot.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PoiseSnapshot::write)
                .decoder(PoiseSnapshot::read)
                .consumerMainThread((msg, context) -> PoiseClient.receive(msg))
                .add();
        CHANNEL.messageBuilder(Contact.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Contact::write)
                .decoder(Contact::read)
                .consumerMainThread((msg, context) -> PoiseImpact.receive(msg))
                .add();
        CHANNEL.messageBuilder(WaveCue.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(WaveCue::write)
                .decoder(WaveCue::read)
                .consumerMainThread((msg, context) -> RadiantTrail.receive(msg))
                .add();
        CHANNEL.messageBuilder(CatCue.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CatCue::write)
                .decoder(CatCue::read)
                .consumerMainThread((msg, ctx) -> CatPoseState.receive(msg))
                .add();
        CHANNEL.messageBuilder(BossAction.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(BossAction::write)
                .decoder(BossAction::read)
                .consumerMainThread((msg, ctx) -> BossAttackScene.receive(msg))
                .add();
        CHANNEL.messageBuilder(Progress.class, 7, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeVarInt(msg.bits()))
                .decoder(buf -> new Progress(buf.readVarInt()))
                .consumerMainThread(
                        (msg, ctx) -> com.advera.aif.client.ManualKeys.progress(msg.bits()))
                .add();
        CHANNEL.messageBuilder(ManualInput.class, 6, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ManualInput::write)
                .decoder(ManualInput::read)
                .consumerMainThread(
                        (msg, context) -> {
                            var player = context.get().getSender();
                            if (player != null) ManualCombat.press(player, msg);
                        })
                .add();
        CHANNEL.messageBuilder(AirSwing.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder((msg, buf) -> {})
                .decoder(buf -> new AirSwing())
                .consumerMainThread(
                        (msg, context) -> {
                            ServerPlayer player = context.get().getSender();
                            if (player != null) RadiantWaves.swingInAir(player);
                        })
                .add();
    }

    /** Send one launch or contact to a nearby observer. */
    public static void wave(ServerPlayer viewer, WaveCue cue) {
        if (viewer.connection != null)
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), cue);
    }

    /**
     * Report an ordinary-mode air swing. The server resolves the weapon, direction and cooldown.
     */
    public static void swingInAir() {
        CHANNEL.sendToServer(new AirSwing());
    }

    static void attack(ServerPlayer viewer, BossAction cue) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), cue);
    }

    static void cast(ServerPlayer viewer, CatCue cue) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), cue);
    }

    static void impact(ServerPlayer viewer, Contact hit) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), hit);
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
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), snapshot);
    }
}
