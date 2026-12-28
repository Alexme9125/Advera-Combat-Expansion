package com.advera.aif;

import java.nio.file.*;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Scripted encounter calibration. Test-only and restricted to the disposable offline arena. */
final class BossArenaProbe {
    static final String[] TYPES = {
        "",
        "twilightforest:naga",
        "twilightforest:lich",
        "twilightforest:minoshroom",
        "twilightforest:hydra",
        "twilightforest:knight_phantom",
        "twilightforest:ur_ghast",
        "twilightforest:alpha_yeti",
        "twilightforest:snow_queen",
        "aether:slider",
        "aether:valkyrie_queen",
        "aether:sun_spirit",
        "cataclysm:netherite_monstrosity",
        "cataclysm:ender_guardian",
        "cataclysm:ignis",
        "cataclysm:the_harbinger",
        "cataclysm:the_leviathan",
        "cataclysm:ancient_remnant",
        "cataclysm:maledictus",
        "cataclysm:scylla",
        "cataclysm:ender_golem",
        "cataclysm:ignited_revenant",
        "cataclysm:ignited_berserker",
        "cataclysm:amethyst_crab",
        "cataclysm:coral_golem",
        "cataclysm:coralssus",
        "cataclysm:the_prowler",
        "cataclysm:kobolediator",
        "cataclysm:wadjet",
        "cataclysm:aptrgangr",
        "cataclysm:clawdian",
        "iceandfire:fire_dragon",
        "iceandfire:ice_dragon",
        "iceandfire:lightning_dragon",
        "iceandfire:cyclops",
        "iceandfire:gorgon",
        "iceandfire:sea_serpent",
        "iceandfire:hydra",
        "iceandfire:myrmex_queen"
    };
    private static BossArenaProbe run;
    private final ServerPlayer p;
    private final ServerPlayerPatch patch;
    private final int[] order;
    private final Properties cfg = new Properties();
    private final boolean filming;
    private final boolean movement;
    private boolean evidence;
    private float previousYaw;
    private int pivotTicks;
    private final Vec3 home;
    private final ItemStack main, off;
    private final GameType mode;
    private final boolean battle;
    private final float yaw, pitch;
    private int idx, t, id, opened, claim, passed, released;
    private boolean began, immune;
    private Mob m;
    private float before;
    private final Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState>
            basin = new HashMap<>();

    private void restoreBasin() {
        restoreBasin(p.serverLevel(), basin);
    }

    static void restoreBasin(
            net.minecraft.server.level.ServerLevel level,
            Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState>
                    basin) {
        for (var e : basin.entrySet()) level.setBlock(e.getKey(), e.getValue(), 2);
        basin.clear();
    }

    static void fillBasin(
            net.minecraft.server.level.ServerLevel level,
            Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState>
                    basin) {
        var blocks = net.minecraft.world.level.block.Blocks.WATER;
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(23, 84, -10, 41, 97, 13)) {
            var loc = pos.immutable();
            if (!level.isEmptyBlock(loc)) continue;
            basin.put(loc, level.getBlockState(loc));
            boolean side =
                    pos.getX() == 23
                            || pos.getX() == 41
                            || pos.getZ() == -10
                            || pos.getZ() == 13
                            || pos.getY() == 84;
            level.setBlock(
                    loc,
                    side
                            ? net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState()
                            : blocks.defaultBlockState(),
                    2);
        }
    }

    static int begin(MinecraftServer s) {
        return begin(s, false);
    }

    static int movement(MinecraftServer s) {
        return begin(s, true);
    }

    private static int begin(MinecraftServer s, boolean movement) {
        if (!Boolean.getBoolean("aif.poiseTest") || run != null) return 0;
        var p = s.getPlayerList().getPlayerByName("AifTester");
        if (p == null) return 0;
        try {
            run = new BossArenaProbe(p, movement);
            return 1;
        } catch (Exception ex) {
            Fighters.LOG.error("[AIF_ARENA] prepare", ex);
            return 0;
        }
    }

    private BossArenaProbe(ServerPlayer player, boolean movement) throws Exception {
        this.movement = movement;
        p = player;
        patch = PoiseWeapon.patch(p);
        home = p.position();
        main = p.getMainHandItem();
        off = p.getOffhandItem();
        mode = p.gameMode.getGameModeForPlayer();
        battle = patch.isEpicFightMode();
        yaw = p.getYRot();
        pitch = p.getXRot();
        filming = System.getProperty("film.root") != null;
        if (filming)
            try (var in =
                    Files.newBufferedReader(
                            Path.of(System.getProperty("film.root"), "scene.txt"))) {
                cfg.load(in);
            }
        String ids = cfg.getProperty("order", System.getProperty("aif.bosses", ""));
        order =
                movement
                        ? new int[] {31, 32, 33, 6, 4, 21, 35, 23, 31, 32, 33, 14}
                        : ids.isEmpty()
                                ? java.util.stream.IntStream.rangeClosed(1, 38)
                                        .filter(
                                                i ->
                                                        i != 11
                                                                && BuiltInRegistries.ENTITY_TYPE
                                                                        .containsKey(
                                                                                ResourceLocation
                                                                                        .parse(
                                                                                                TYPES[
                                                                                                        i])))
                                        .toArray()
                                : Arrays.stream(ids.split(","))
                                        .mapToInt(Integer::parseInt)
                                        .toArray();
    }

    static void tick(MinecraftServer s) {
        if (run == null) return;
        if (run.p.isRemoved() || run.p.getServer() != s) {
            run.stop();
            return;
        }
        try {
            run.step();
        } catch (Throwable ex) {
            Fighters.LOG.error("[AIF_ARENA] aborted id=" + run.id, ex);
            run.stop();
        }
    }

    private void set(String name, Object value) {
        try {
            m.getClass()
                    .getMethod(name, value instanceof Boolean ? boolean.class : int.class)
                    .invoke(m, value);
        } catch (NoSuchMethodException ignored) {
        } catch (Exception err) {
            throw new IllegalStateException(err);
        }
    }

    private void equip(String id) throws Exception {
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        if (id.equals("mhera:quantum_saber")) {
            var charge =
                    Class.forName("com.machinera.mhera.power.FeItems")
                            .getMethod("charge", ItemStack.class, long.class);
            for (int i = 0; i < 20; i++) charge.invoke(null, stack, 100000L);
            p.gameMode.useItem(p, p.serverLevel(), stack, InteractionHand.MAIN_HAND);
        }
    }

    private void groundAttack(String name) throws Exception {
        var attack = m.getClass().getField("groundAttack");
        attack.set(m, attack.getType().getField(name).get(null));
        m.getClass().getField("usingGroundAttack").setBoolean(m, true);
    }

    private void prepare() throws Exception {
        id = order[idx];
        evidence = true;
        pivotTicks = 0;
        claim = -1;
        opened = -1;
        released = -1;
        began = false;
        immune = false;
        p.setGameMode(GameType.SURVIVAL);
        p.clearFire();
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        if (filming) p.setAbsorptionAmount(180f);
        p.getFoodData().setFoodLevel(20);
        p.setSprinting(false);
        p.setShiftKeyDown(false);
        p.stopUsingItem();
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(.5, 85, -1.55, 0, 3);
        var witness = p.getServer().getPlayerList().getPlayerByName("AifWitness");
        if (witness != null) {
            witness.setGameMode(GameType.CREATIVE);
            witness.connection.teleport(-6.5, 85, .5, -90, 0);
        }
        m =
                (Mob)
                        BuiltInRegistries.ENTITY_TYPE
                                .get(ResourceLocation.parse(TYPES[id]))
                                .create(p.serverLevel());
        m.setNoAi(true);
        m.setPersistenceRequired();
        if (id >= 31 && id <= 33) set("setAgeInDays", 82);
        if (movement && id >= 31 && id <= 33) groundAttack("WING_BLAST");
        if (id == 38) {
            set("setGrowthStage", 2);
            set("setMadeHome", true);
            for (var c : net.minecraft.core.BlockPos.betweenClosed(-3, 92, -3, 4, 92, 5)) {
                var pos = c.immutable();
                if (!p.level().isEmptyBlock(pos)) continue;
                basin.put(pos, p.level().getBlockState(pos));
                p.serverLevel()
                        .setBlock(
                                pos,
                                net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),
                                2);
            }
        }
        if (id == 35)
            m.addEffect(
                    new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.BLINDNESS, 300));
        if (id == 16 || movement && id == 23) {
            fillBasin(p.serverLevel(), basin);
            p.connection.teleport(32.5, 85, -1.55, 0, 0);
            p.addEffect(
                    new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.WATER_BREATHING, 300));
        }
        if (id == 2) set("setShieldStrength", 0);
        if (id == 9) set("setAwake", true);
        if (id == 10) set("setReady", true);
        if (id >= 9 && id <= 11) set("setBossFight", true);
        if (id == 12 || id == 20) set("setIsAwaken", true);
        if (id == 15) set("setIsAct", true);
        if (id == 17) set("setNecklace", true);
        if (id == 19) set("setAct", true);
        if (id == 27 || id == 28) {
            set("setAwaken", true);
            set("setSleep", false);
        }
        if (id >= 12 && id <= 30) set("setAttackState", 0);
        if (id == 36) set("setSeaSerpentScale", 3);
        double z = .5 + Math.max(0, m.getBbWidth() * .5 - .5);
        if (id == 11) {
            z = 3.8;
            m.setNoGravity(true);
        }
        m.moveTo(id == 16 ? 32.5 : .5, id == 11 ? 85.72 : 85, z, 180, 0);
        if (movement && (id == 6 || id == 23)) {
            m.moveTo(id == 23 ? 32.5 : .5, id == 23 ? 89 : 117, z, 180, 0);
            m.setNoGravity(true);
        }
        previousYaw = 180;
        m.yBodyRot = m.yBodyRotO = m.yHeadRot = m.yHeadRotO = m.yRotO = 180;
        m.setHealth(m.getMaxHealth());
        m.setTarget(p);
        p.serverLevel().addFreshEntity(m);
        String weapon =
                cfg.getProperty(
                        "b" + id + "Weapon",
                        id == 9 ? "minecraft:iron_pickaxe" : "minecraft:iron_sword");
        equip(weapon);
        patch.toEpicFightMode(true);
        BossBattle.watch(m, p);
        Fighters.LOG.info(
                "[AIF_ARENA] start={} mob={} hp={} anchorZ={} width={} item={}",
                id,
                m.getId(),
                m.getHealth(),
                z,
                m.getBbWidth(),
                weapon);
    }

    private void aim(Vec3 target, double separation) {
        double x = target.x, z = target.z - separation;
        double facing = Math.toDegrees(Math.atan2(86.55 - target.y, separation));
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(
                x, movement && id == 23 ? 89 : 85, z, 0, movement && id == 23 ? 8 : (float) facing);
    }

    private final Map<net.minecraft.world.entity.projectile.Projectile, Integer> iceShots =
            new IdentityHashMap<>();
    private final List<net.minecraft.world.entity.Entity> stageEntities = new ArrayList<>();

    private void crystals() {
        for (var e : m.level().getEntities(m, m.getBoundingBox().inflate(12))) {
            String key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
            if (key.equals("aether:fire_minion") && e instanceof Mob minion) {
                minion.setNoAi(true);
                if (!stageEntities.contains(e)) stageEntities.add(e);
            }
            if (!(e instanceof net.minecraft.world.entity.projectile.Projectile shot)
                    || shot.getOwner() != m) continue;
            if (!stageEntities.contains(e)) stageEntities.add(e);
            if (!key.equals("aether:ice_crystal")) continue;
            if (!iceShots.containsKey(shot)) {
                iceShots.put(shot, t);
                // Reproducible lane instead of a randomly chosen wall bounce.
                shot.setPos(.5, 86.05, 3.6);
                shot.setDeltaMovement(0, 0, -.2);
                shot.hurtMarked = true;
            }
            int age = t - iceShots.get(shot);
            if (age == 9) {
                p.setDeltaMovement(Vec3.ZERO);
                p.connection.teleport(.5, 85, -1.55, 0, 7);
                patch.setAttackTarget(null);
            }
            if (age == 12) {
                patch.setAttackTarget(null);
                ProbeEvents.basic(patch);
            }
        }
        if (opened < 0 && t > 0 && t % 60 == 18) patch.setAttackTarget(null);
    }

    private void clearStage() {
        for (var e : stageEntities) if (!e.isRemoved()) e.discard();
        stageEntities.clear();
        iceShots.clear();
        if (filming) p.setAbsorptionAmount(0);
    }

    private void step() throws Exception {
        if (t == 0) prepare();
        if (id == 38) m.setTarget(p);
        int warm = filming ? 27 : 10;
        if (movement && id >= 31 && id <= 33 && t == 3) {
            groundAttack("WING_BLAST");
            Object action = Objects.requireNonNull(BossAccess.get(m, "ANIMATION_WINGBLAST"));
            var setter =
                    Arrays.stream(m.getClass().getMethods())
                            .filter(
                                    f ->
                                            f.getName().equals("setAnimation")
                                                    && f.getParameterCount() == 1
                                                    && f.getParameterTypes()[0].isInstance(action))
                            .findFirst()
                            .orElseThrow();
            setter.invoke(m, action);
            set("setAnimationTick", 3);
        }
        if (movement && t == warm && id >= 31 && id <= 33)
            evidence =
                    BossAccess.get(m, "getAnimation") == BossAccess.get(m, "ANIMATION_WINGBLAST");
        if (movement && t > warm && opened < 0 && (id == 35 || id == 21 || id == 14)) {
            float turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(m.yBodyRot - previousYaw));
            if (turn > .01f) pivotTicks++;
            evidence &= turn <= 31;
            previousYaw = m.yBodyRot;
        }
        if (id == 11 && filming) crystals();
        if (filming && id == 14 && t <= 60) {
            set("setIsBlocking", false);
            set("setIsShield", false);
        }
        if (id == 37 && t == 12) m.setTarget(null);
        if (id >= 31 && id <= 33 && t == 3) {
            m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                    .setBaseValue(350);
            m.setHealth(m.getMaxHealth());
        }
        if (t == warm) {
            m.setTarget(p);
            if (id == 15) {
                try {
                    var f = m.getClass().getField("deactivateProgress");
                    f.set(m, 0f);
                } catch (Exception ignored) {
                }
            }
            BossBattle.watch(m, p);
            int max = BossBattle.maximum(m);
            if (id != 11) {
                if (filming) {
                    double remaining =
                            Double.parseDouble(cfg.getProperty("b" + id + "Remaining", "26"));
                    if (max > 0) BossBattle.bonus(m, p, 0, (float) (max - remaining));
                } else BossBattle.bonus(m, p, 0, max + 20);
            }
        }
        int swing = t - warm - 21;
        if (filming
                && !began
                && id != 11
                && opened < 0
                && swing >= 0
                && swing <= 54
                && swing % 16 == 0
                && BossBattle.current(m) > 0) {
            patch.setAttackTarget(m);
            ProbeEvents.basic(patch);
        }
        if (BossBattle.open(m) && opened < 0) {
            opened = t;
            if (movement) {
                // Second pass deliberately requests a competing native cast during the hold.
                if (idx >= 8 && id >= 31 && id <= 33) groundAttack("FIRE");
                if (id == 6) evidence &= t > warm + 20 && m.getY() < 85.4;
                if (id == 4) evidence &= t >= warm + 10;
                if (id == 35 || id == 21 || id == 14) evidence &= pivotTicks >= 5;
            }
            if (id == 9) equip("minecraft:iron_sword");
            Vec3 pt = BossBattle.anchor(m);
            if (pt != null
                    && (!filming
                            || p.getEyePosition().distanceToSqr(pt) > 6
                            || p.getEyePosition().distanceToSqr(pt) < .60
                            || p.getLookAngle().dot(pt.subtract(p.getEyePosition()).normalize())
                                    < .65)) aim(pt, id == 37 ? 1.89 : 1.48);
            before = m.getHealth();
        }
        if (opened >= 0 && t == opened + (filming ? 13 : 6)) {

            if (movement) {
                if (id == 23) evidence &= p.isInWater() && !p.onGround() && m.isInWater();
                if (id >= 31 && id <= 33)
                    evidence &=
                            BossAccess.num(m, "getAnimationTick") >= 15
                                    && !BossAccess.bool(m, "isBreathingFire")
                                    && BossAccess.get(m, "getAnimation")
                                            == BossAccess.get(m, "ANIMATION_WINGBLAST");
                Fighters.LOG.info(
                        "[AIF_MOTION] id={} t={} turn={} anim={} position={} player={} wet={} ground={} evidence={}",
                        id,
                        t,
                        pivotTicks,
                        BossAccess.num(m, "getAnimationTick"),
                        m.position(),
                        p.position(),
                        p.isInWater(),
                        p.onGround(),
                        evidence);
            }
            patch.setAttackTarget(m);
            ProbeEvents.basic(patch);
            began = BossBattle.performer(m) == p;
            claim = t;
        }
        if (began && t == claim + 2) {
            p.invulnerableTime = 0;
            float hp = p.getHealth();
            immune = !p.hurt(p.damageSources().generic(), 1) && p.getHealth() == hp;
        }
        if (began && released < 0 && t > claim && !PoiseCombat.held(p)) released = t;
        t++;
        if ((claim >= 0 && (!began || released >= 0 && t - released > (filming ? 24 : 3)))
                || t > (filming ? (id == 11 ? 282 : 166) : movement ? 145 : 96)
                || m.isRemoved() && !PoiseCombat.held(p)) {
            boolean success =
                    evidence && began && immune && before > m.getHealth() && released > claim;
            if (success) passed++;
            var adapter = BossBattle.adapter(m);
            Fighters.LOG.info(
                    "[AIF_ARENA] done={} hp={} loss={} max={} left={} down={} claim={} active={} immune={} duration={} reset={} busy={} phase={} success={}",
                    id,
                    m.getHealth(),
                    before - m.getHealth(),
                    BossBattle.maximum(m),
                    BossBattle.current(m),
                    opened,
                    claim,
                    began,
                    immune,
                    released - claim,
                    adapter != null && adapter.reset(m),
                    adapter != null && adapter.busy(m),
                    adapter != null && adapter.transition(m),
                    success);
            patch.setAttackTarget(null);
            m.discard();
            clearStage();
            restoreBasin();
            m = null;
            t = 0;
            if (++idx == order.length) {
                Fighters.LOG.info(
                        movement ? "[AIF_MOTION] finished {}/{}" : "[AIF_ARENA] finished {}/{}",
                        passed,
                        order.length);
                stop();
            }
        }
    }

    private void stop() {
        run = null;
        if (m != null) m.discard();
        clearStage();
        restoreBasin();
        if (p.isRemoved()) return;
        patch.setAttackTarget(null);
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        p.setItemInHand(InteractionHand.OFF_HAND, off);
        p.setGameMode(mode);
        if (!battle) patch.toVanillaMode(true);
        p.connection.teleport(home.x, home.y, home.z, yaw, pitch);
    }
}
