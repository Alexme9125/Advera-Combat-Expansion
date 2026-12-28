package com.advera.aif;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import org.slf4j.Logger;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.damagesource.StunType;

/** Compiled only with -PaifProbe. Use a disposable flat test world. */
final class ArenaProbe {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<Pair> pairs = new ArrayList<>();

    private record Pair(Mob mob, IronGolem dummy, FightMob patch, int index) {}

    private static int round, tick;
    private static boolean frames, portraits, spacing;
    private static final List<String> EXHIBIT =
            List.of(
                    "twilightforest:minotaur", "twilightforest:blockchain_goblin",
                    "aether:valkyrie", "aether:zephyr",
                    "cataclysm:draugr", "cataclysm:deepling_brute",
                    "iceandfire:dread_knight", "iceandfire:dread_ghoul");
    private static MinecraftServer server;

    private record Entry(EntityType<?> type, Fighters.Spec spec) {}

    private static final List<Entry> entries = new ArrayList<>();

    static void register(
            com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>
                    dispatcher) {
        dispatcher.register(
                Commands.literal("aifqa")
                        .requires(s -> s.hasPermission(4))
                        .then(
                                Commands.literal("manuals")
                                        .executes(
                                                c -> ManualProbe.begin(c.getSource().getServer())))
                        .then(
                                Commands.literal("distance")
                                        .executes(
                                                c ->
                                                        BossDistanceProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("choreography")
                                        .executes(
                                                c ->
                                                        BossAttackProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("party")
                                        .executes(
                                                c ->
                                                        BossPartyProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("mechanics")
                                        .executes(
                                                c ->
                                                        BossMechanicsProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("hunt")
                                        .executes(
                                                c ->
                                                        BossHuntProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("motion")
                                        .executes(
                                                c ->
                                                        BossArenaProbe.movement(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("bosses")
                                        .executes(
                                                c ->
                                                        BossArenaProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("skills")
                                        .executes(
                                                c ->
                                                        CatStudioProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("native")
                                        .executes(
                                                c ->
                                                        NativeWeaponProbe.start(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("radiant")
                                        .executes(
                                                c -> RadiantProbe.begin(c.getSource().getServer())))
                        .then(
                                Commands.literal("sources")
                                        .executes(
                                                c -> {
                                                    if (!Boolean.getBoolean("aif.poiseTest"))
                                                        return 0;
                                                    var p =
                                                            c.getSource()
                                                                    .getServer()
                                                                    .getPlayerList()
                                                                    .getPlayerByName("AifTester");
                                                    if (p == null) return 0;
                                                    PoiseSourceProbe.run(
                                                            p,
                                                            EpicFightCapabilities.getEntityPatch(
                                                                    p,
                                                                    yesman.epicfight.world
                                                                            .capabilities
                                                                            .entitypatch.player
                                                                            .ServerPlayerPatch
                                                                            .class));
                                                    return 1;
                                                }))
                        .then(
                                Commands.literal("team")
                                        .executes(
                                                c ->
                                                        PoiseTeamProbe.begin(
                                                                c.getSource().getServer())))
                        .then(
                                Commands.literal("poise")
                                        .executes(c -> PoiseProbe.begin(c.getSource().getServer())))
                        .then(
                                Commands.literal("contact")
                                        .executes(c -> ContactProbe.run(c.getSource().getServer())))
                        .then(
                                Commands.literal("scan")
                                        .executes(c -> scan(c.getSource().getServer())))
                        .then(
                                Commands.literal("duel")
                                        .executes(c -> start(c.getSource().getServer(), false)))
                        .then(
                                Commands.literal("spacing")
                                        .executes(
                                                c -> {
                                                    start(c.getSource().getServer(), false);
                                                    entries.removeIf(
                                                            e -> !"melee".equals(e.spec.mode));
                                                    spacing = true;
                                                    return 1;
                                                }))
                        .then(
                                Commands.literal("frames")
                                        .executes(c -> start(c.getSource().getServer(), true)))
                        .then(
                                Commands.literal("portraits")
                                        .executes(
                                                c -> {
                                                    start(c.getSource().getServer(), true);
                                                    portraits = true;
                                                    entries.removeIf(
                                                            e -> !EXHIBIT.contains(e.spec.key()));
                                                    entries.sort(
                                                            java.util.Comparator.comparingInt(
                                                                    e ->
                                                                            EXHIBIT.indexOf(
                                                                                    e.spec.key())));
                                                    return 1;
                                                }))
                        .then(
                                Commands.literal("clear")
                                        .executes(
                                                c -> {
                                                    RadiantProbe.cancel();
                                                    BossMechanicsProbe.cancel();
                                                    BossAttackProbe.cancel();
                                                    BossDistanceProbe.cancel();
                                                    clear();
                                                    server = null;
                                                    return 1;
                                                })));
    }

    private static int scan(MinecraftServer current) {
        var level = current.overworld();
        int[] stats = new int[6];
        Fighters.installed(
                (type, spec) -> {
                    Mob mob = null;
                    try {
                        mob = (Mob) type.create(level);
                        mob.moveTo(0.5, 85, .5, 0, 0);
                        level.addFreshEntity(mob);
                        var patch = EpicFightCapabilities.getEntityPatch(mob, FightMob.class);
                        if (patch == null || patch.getArmature() == null)
                            throw new AssertionError("unpatched");
                        for (Fighters.Move m : spec.attacks()) {
                            float duration = m.clip.get().getTotalTime();
                            if (Math.abs(duration * 20 - m.duration()) > .01)
                                throw new AssertionError(m.name + " duration " + duration);
                            if (m.warning
                                    && (!(m.prepare.get() instanceof BattleClips.Choreography cue)
                                            || !cue.warning()
                                            || cue.move() != m
                                            || Math.abs(m.prepare.get().getTotalTime() * 20 - 9)
                                                    > .01))
                                throw new AssertionError(m.name + " warning");
                            ++stats[1];
                        }
                        if (spec.bridged()) {
                            NativeSignals.of(mob.getClass(), spec).poll(mob, spec);
                            ++stats[2];
                            if (patch.hasCombatGoal()) ++stats[5];
                        } else if (!patch.hasCombatGoal())
                            throw new AssertionError("attack goal not replaced");
                        else ++stats[3];
                        if (patch.getHitAnimation(StunType.SHORT).get().getTotalTime() <= 0)
                            throw new AssertionError("no recoil");
                        ++stats[0];
                    } catch (Throwable t) {
                        LOG.error("[AIF_PROBE] scan failed for {}", spec.key(), t);
                        ++stats[4];
                    } finally {
                        if (mob != null) mob.discard();
                    }
                });
        LOG.info(
                "[AIF_PROBE] scanned={} moves={} native={} meleeOrRanged={} failures={}"
                        + " nativeGoals={}",
                stats[0],
                stats[1],
                stats[2],
                stats[3],
                stats[4],
                stats[5]);
        return stats[0];
    }

    private static void clear() {
        for (var p : pairs) {
            p.mob.discard();
            p.dummy.discard();
        }
        pairs.clear();
    }

    private static int start(MinecraftServer s, boolean display) {
        clear();
        server = s;
        round = 0;
        tick = 0;
        frames = display;
        portraits = spacing = false;
        entries.clear();
        Fighters.installed((type, spec) -> entries.add(new Entry(type, spec)));
        return 1;
    }

    static void equip(Mob mob, Fighters.Spec spec, ServerLevel level)
            throws ReflectiveOperationException {
        // This minion removes itself immediately without an owner. The test owner
        // is never added to the level, never ticks, and receives no combat patch.
        if (spec.id.equals("lich_minion")) {
            var type =
                    net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(
                            net.minecraft.resources.ResourceLocation.parse("twilightforest:lich"));
            mob.getClass().getField("master").set(mob, type.create(level));
        }
        String item =
                switch (spec.key()) {
                    case "twilightforest:skeleton_druid" -> "minecraft:golden_hoe";
                    case "twilightforest:minotaur" -> "minecraft:golden_axe";
                    case "twilightforest:giant_miner" -> "twilightforest:giant_pickaxe";
                    case "twilightforest:armored_giant" -> "twilightforest:giant_sword";
                    case "twilightforest:redcap", "twilightforest:redcap_sapper" ->
                            "minecraft:iron_pickaxe";
                    case "aether:valkyrie" -> "aether:valkyrie_lance";
                    case "cataclysm:draugr" -> "cataclysm:black_steel_sword";
                    case "cataclysm:deepling_brute" -> "cataclysm:coral_bardiche";
                    case "cataclysm:elite_draugr" -> "minecraft:crossbow";
                    case "iceandfire:dread_lich" -> "iceandfire:lich_staff";
                    case "iceandfire:dread_knight" -> "iceandfire:dread_knight_sword";
                    case "iceandfire:dread_thrall" -> "iceandfire:dread_sword";
                    default -> null;
                };
        if (item != null)
            mob.setItemSlot(
                    net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new net.minecraft.world.item.ItemStack(
                            net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                    net.minecraft.resources.ResourceLocation.parse(item))));
    }

    static void tick(MinecraftServer s) {
        ManualProbe.tick(s);
        BossAttackProbe.tick(s);
        BossDistanceProbe.tick(s);
        BossPartyProbe.tick(s);
        BossMechanicsProbe.tick(s);
        BossHuntProbe.tick(s);
        BossArenaProbe.tick(s);
        CatStudioProbe.tick(s);
        NativeWeaponProbe.tick(s);
        RadiantProbe.tick(s);
        PoiseProbe.tick(s);
        PoiseTeamProbe.tick(s);
        ContactProbe.tick();
        if (s != server) return;
        var level = s.overworld();
        int batch = portraits ? 1 : frames ? 4 : 8;
        int start = round * batch;
        if (tick == 0) {
            clear();
            if (start >= entries.size()) {
                LOG.info(
                        "[AIF_PROBE] finished {} {}",
                        frames ? "frames" : spacing ? "spacing" : "duel",
                        entries.size());
                server = null;
                return;
            }
            for (int n = start; n < Math.min(entries.size(), start + batch); n++) {
                var e = entries.get(n);
                var spec = e.spec;
                try {
                    double x = frames ? ((n % batch) - 1.5) * 2.8 : ((n % 4) - 1.5) * 12;
                    double z = frames ? 0 : ((n % 8) / 4) * 16 - 8;
                    var mob = (Mob) e.type.create(level);
                    if (portraits) {
                        x = .5;
                        z = .5;
                        float distance =
                                (float)
                                        Math.max(
                                                2.3,
                                                Math.max(
                                                        mob.getBbWidth() * 1.8,
                                                        mob.getBbHeight() * 1.38));
                        float pitch =
                                (float)
                                        Math.toDegrees(
                                                Math.atan2(
                                                        1.62 - mob.getBbHeight() * .52, distance));
                        for (var player : level.players())
                            player.connection.teleport(.5, 85, .5 + distance, 180, pitch);
                    }
                    float yaw = portraits ? -24 : 0;
                    mob.moveTo(x, 85, z, yaw, 0);
                    mob.setYBodyRot(yaw);
                    mob.setYHeadRot(yaw);
                    equip(mob, spec, level);
                    if (spec.id.equals("aechor_plant")) {
                        var grass =
                                net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                                        net.minecraft.resources.ResourceLocation.parse(
                                                "aether:aether_grass_block"));
                        level.setBlockAndUpdate(
                                mob.blockPosition().below(), grass.defaultBlockState());
                    }
                    mob.setPersistenceRequired();
                    mob.setInvulnerable(true);
                    level.addFreshEntity(mob);
                    var patch = EpicFightCapabilities.getEntityPatch(mob, FightMob.class);
                    if (frames) mob.setNoAi(true);
                    IronGolem dummy = EntityType.IRON_GOLEM.create(level);
                    boolean far =
                            spec.ranged()
                                    || spec.id.equals("skeleton_druid")
                                    || spec.id.equals("dread_lich")
                                    || spec.id.equals("stymphalian_bird")
                                    || spec.id.equals("elite_draugr");
                    dummy.moveTo(
                            x,
                            85,
                            z
                                    + (far
                                            ? 4
                                            : spacing
                                                    ? spec.reach * .95
                                                    : Math.min(1.15, spec.reach * .78)),
                            180,
                            0);
                    dummy.setNoAi(true);
                    dummy.setPersistenceRequired();
                    if (!frames) {
                        level.addFreshEntity(dummy);
                        mob.setTarget(dummy);
                    }
                    pairs.add(new Pair(mob, dummy, patch, n));
                } catch (Throwable t) {
                    LOG.error("[AIF_PROBE] spawn failed for {}", spec.key(), t);
                }
            }
        }
        for (var p : pairs) {
            if (!p.mob.isAlive() || p.patch == null) continue;
            if (frames) {
                if (tick == 13 || tick == 41) {
                    var list = p.patch.spec.attacks();
                    p.patch.playAnimationSynchronized(
                            list.get(tick == 13 ? 0 : list.size() - 1).clip, 0);
                }
            } else if (p.dummy.isAlive() && tick % 8 == 0) {
                p.mob.setTarget(p.dummy);
            }
        }
        if (++tick >= (portraits ? 38 : frames ? 75 : 136)) {
            if (!frames)
                for (var p : pairs)
                    LOG.info(
                            "[AIF_PROBE] duel {} remaining={} attackerAlive={} goal={}",
                            entries.get(p.index).spec.key(),
                            p.dummy.getHealth(),
                            p.mob.isAlive(),
                            p.patch != null && p.patch.hasCombatGoal());
            clear();
            round++;
            tick = 0;
        }
    }
}
