package com.advera.aif;

import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Test-only isolated arena. Never included in the player jars. */
final class CatStudioProbe {
    static final int START = 32;

    record Trial(String path, int duration, double range, float pitch, boolean alt) {}

    static final Trial[] TRIALS = {
        /* 0 */ new Trial("mhera:quantum_saber", 0, 2.14, 4, false),
        /* 1 */ new Trial("the_incinerator", 67, 3.55, 3, false),
        /* 2 */ new Trial("the_annihilator", 49, 2.5, 5, false),
        /* 3 */ new Trial("the_immolator", 54, 1.91, 4, false),
        /* 4 */ new Trial("void_forge", -1, 3.55, 25, false),
        /* 5 */ new Trial("infernal_forge", -1, 2.18, 25, false),
        /* 6 */ new Trial("void_core", 2, 3.68, 3, false),
        /* 7 */ new Trial("void_core", 2, 2.5, 79, false),
        /* 8 */ new Trial("soul_render", 22, 5.12, 2, false),
        /* 9 */ new Trial("soul_render", 33, 1.04, 6, true),
        /* 10 */ new Trial("gauntlet_of_guard", 37, 5.5, 4, false),
        /* 11 */ new Trial("gauntlet_of_bulwark", 25, 4.4, 3, false),
        /* 12 */ new Trial("gauntlet_of_bulwark", 28, 2.74, 4, true),
        /* 13 */ new Trial("gauntlet_of_maelstrom", 23, 4.4, 20, false),
        /* 14 */ new Trial("meat_shredder", 38, 1.45, 9, false),
        /* 15 */ new Trial("tidal_claws", 0, 5, 4, false),
        /* 16 */ new Trial("tidal_claws", 26, 4.4, 13, false),
        /* 17 */ new Trial("ancient_spear", 0, 7.6, 3, false),
        /* 18 */ new Trial("coral_spear", 22, 4.65, 5, false),
        /* 19 */ new Trial("coral_bardiche", 24, 4.32, 6, false),
        /* 20 */ new Trial("brontes", 27, 4.15, 4, false),
        /* 21 */ new Trial("astrape", 28, 4.25, 4, false),
        /* 22 */ new Trial("ceraunus", 27, 4.5, 5, false),
        /* 23 */ new Trial("ceraunus", 26, 4.5, 6, true),
        /* 24 */ new Trial("cursed_bow", 28, 5.24, 5, false),
        /* 25 */ new Trial("wrath_of_the_desert", 28, 5.35, 5, false),
        /* 26 */ new Trial("wither_assault_shoulder_weapon", 30, 5.1, 3, false),
        /* 27 */ new Trial("wither_assault_shoulder_weapon", 28, 5.2, 1, true),
        /* 28 */ new Trial("void_assault_shoulder_weapon", 30, 5.3, 4, false),
        /* 29 */ new Trial("laser_gatling", 40, 5, 4, false),
        /* 30 */ new Trial("azure_sea_shield", 23, 1.62, 3, false),
        /* 31 */ new Trial("bulwark_of_the_flame", 23, 1.69, 4, false),
        /* 32 */ new Trial("bulwark_of_the_flame", 27, 3, 4, true),
        /* 33 */ new Trial("black_steel_targe", 18, 1.65, 3, false),
        /* 34 */ new Trial("the_annihilator", 22, 2.5, 6, false),
        /* 35 */ new Trial("the_incinerator", 29, 2.5, 5, false),
        /* 36 */ new Trial("the_immolator", 21, 2.5, 3, false),
        /* 37 */ new Trial("azure_sea_shield", 24, 1.61, 4, false),
        /* 38 */ new Trial("coral_spear", 5, 4, 5, false),
        /* 39 */ new Trial("gauntlet_of_maelstrom", 22, 4.2, -45, false),
        /* 40 */ new Trial("brontes", 7, 3.7, 1, false),
        /* 41 */ new Trial("the_annihilator", 52, 2.5, 5, false),
        /* 42 */ new Trial("astrape", 26, 4.2, 4, false),
        /* 43 */ new Trial("laser_gatling", 46, 4.15, 6, false),
        /* 44 */ new Trial("azure_sea_shield", 25, 1.6, 6, false),
        /* 45 */ new Trial("bulwark_of_the_flame", 25, 1.62, 4, false),
        /* 46 */ new Trial("the_annihilator", 52, 2.5, 6, false),
        /* 47 */ new Trial("the_immolator", 55, 1.5, 5, false),
        /* 48 */ new Trial("soul_render", 23, 2.0, 3, true),
        /* 49 */ new Trial("ceraunus", 26, 3.4, 3, true),
        /* 50 */ new Trial("gauntlet_of_bulwark", 32, 2.65, 6, false),
        /* 51 */ new Trial("void_assault_shoulder_weapon", 28, 3.6, 2, false),
        /* 52 */ new Trial("void_core", 2, 1.5, 79, false),
        /* 53 */ new Trial("wither_assault_shoulder_weapon", 29, 4.75, 9, true),
        /* 54 */ new Trial("tidal_claws", 28, 4.45, 22, false),
        /* 55 */ new Trial("the_incinerator", 69, 1.95, 2, false),
        /* 56 */ new Trial("brontes", 31, 3.75, 6, false),
        /* 57 */ new Trial("tidal_claws", 0, 2.05, 4, false),
        /* 58 */ new Trial("ancient_spear", 0, 2, 5, false),
        /* 59 */ new Trial("mhera:quantum_saber", 0, 2.02, 3, false),
        /* 60 */ new Trial("soul_render", 16, 4.85, 2, false),
        /* 61 */ new Trial("soul_render", 26, 6.75, 2, false),
        /* 62 */ new Trial("soul_render", 16, 3.55, 2, false),
        /* 63 */ new Trial("ancient_spear", 0, 6.85, 5, false),
        /* 64 */ new Trial("laser_gatling", 42, 6, -15, false), // sweep across the target
        /* 65 */ new Trial("laser_gatling", 36, 4.6, 0, false), // off hand
        /* 66 */ new Trial("mhera:nano_saber", 0, 2.1, 4, false), // powered
        /* 67 */ new Trial("mhera:nano_saber", 0, 2.1, 4, false), // off
        /* 68 */ new Trial("avera:radiant_copper_sword", 0, 2.1, 4, false),
        /* 69 */ new Trial("aether:lightning_knife", 0, 5, 4, false),
        /* 70 */ new Trial("coral_bardiche", 0, 2.1, 4, false),
        /* 71 */ new Trial("brontes", 0, 2.1, 4, false),
        /* 72 */ new Trial("iceandfire:troll_weapon_column_frost", 0, 2.1, 4, false),
        /* 73 */ new Trial("iceandfire:fishing_spear", 0, 2.1, 4, false),
        /* 74 */ new Trial("mhera:chainsaw", 0, 2.1, 4, false),
        /* 75 */ new Trial("twilightforest:ironwood_hoe", 0, 2.1, 4, false),
        /* 76 */ new Trial("tidal_claws", 0, 1.85, 4, false),
        /* 77 */ new Trial("avera:radiant_copper_trident", 0, 2.1, 4, false),
        /* 78 */ new Trial("mhera:nano_saber", 0, 2.1, 4, false), // mixed pair
        /* 79 */ new Trial("twilightforest:ice_sword", 0, 2.1, 4, false), // existing trail
        /* 80 */ new Trial("mhera:diamond_drill", 0, 2.1, 4, false),
        /* 81 */ new Trial("aether:zanite_shovel", 0, 2.1, 4, false),
        /* 82 */ new Trial("mhera:bronze_sword", 0, 3, 8, false),
        /* 83 */ new Trial("avera:radiant_copper_axe", 0, 2.1, 8, false),
        /* 84 */ new Trial("twilightforest:ice_sword", 0, 2.1, 8, false),
        /* 85 */ new Trial("athame", 0, 2, 8, false),
        /* 86 */ new Trial("minecraft:iron_sword", 0, 3, 8, false)
    };
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND,
            OFF = InteractionHand.OFF_HAND;
    private static CatStudioProbe run;
    private final ServerPlayer actor;
    private final ServerPlayerPatch patch;
    private final Vec3 home;
    private final GameType mode;
    private final boolean battle;
    private final float yaw, pitch;
    private final ItemStack main, off, arrows;
    private final List<Entity> created = new ArrayList<>();
    private final Map<String, Integer> effects = new LinkedHashMap<>();
    private final int[] order;
    private int tick, index, maxHeld, delay;
    private Mob victim;
    private boolean footing;
    private boolean counter;

    private CatStudioProbe(ServerPlayer player) throws Exception {
        actor = player;
        patch = PoiseWeapon.patch(actor);
        home = actor.position();
        yaw = actor.getYRot();
        pitch = actor.getXRot();
        mode = actor.gameMode.getGameModeForPlayer();
        battle = patch.isEpicFightMode();
        main = actor.getMainHandItem();
        off = actor.getOffhandItem();
        arrows = actor.getInventory().getItem(26);
        var cfg = new Properties();
        if (System.getProperty("film.root") != null) {
            try (var input =
                    Files.newBufferedReader(
                            Path.of(System.getProperty("film.root"), "scene.txt"))) {
                cfg.load(input);
            }
        }
        if (System.getProperty("aif.skills") != null)
            cfg.setProperty("order", System.getProperty("aif.skills"));
        order =
                cfg.containsKey("order")
                        ? Arrays.stream(cfg.getProperty("order").split(","))
                                .mapToInt(Integer::parseInt)
                                .toArray()
                        : java.util.stream.IntStream.range(0, 47).toArray();
        delay = Integer.parseInt(cfg.getProperty("extra", "0"));
    }

    static int begin(MinecraftServer server) {
        if (!Boolean.getBoolean("aif.poiseTest") || run != null) return 0;
        var p = server.getPlayerList().getPlayerByName("AifTester");
        if (p == null || PoiseWeapon.patch(p) == null) return 0;
        try {
            run = new CatStudioProbe(p);
            return 1;
        } catch (Exception ex) {
            Fighters.LOG.error("[AIF_STUDIO] start", ex);
            return 0;
        }
    }

    static void tick(MinecraftServer server) {
        if (run == null) return;
        if (run.actor.isRemoved() || run.actor.getServer() != server) {
            run.stop();
            return;
        }
        try {
            run.next();
        } catch (Throwable ex) {
            Fighters.LOG.error("[AIF_STUDIO] failed", ex);
            run.stop();
        }
    }

    static void spawned(Entity e) {
        if (run == null || e.level() != run.actor.level() || e.distanceToSqr(run.actor) > 2500)
            return;
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (id.getNamespace().equals("cataclysm")
                || e instanceof net.minecraft.world.entity.projectile.Projectile
                || e instanceof net.minecraft.world.entity.item.ItemEntity) {
            run.created.add(e);
            run.effects.merge(id.getPath(), 1, Integer::sum);
        }
    }

    private void cleanup() {
        actor.stopUsingItem();
        if (footing) {
            actor.serverLevel().removeBlock(new BlockPos(0, 83, 2), false);
            footing = false;
        }
        actor.getCooldowns().removeCooldown(actor.getMainHandItem().getItem());
        actor.getCooldowns().removeCooldown(actor.getOffhandItem().getItem());
        actor.clearFire();
        actor.removeAllEffects();
        patch.setAttackTarget(null);
        if (victim != null) victim.discard();
        for (var e : new ArrayList<>(created)) e.discard();
        created.clear();
        effects.clear();
    }

    private void stop() {
        run = null;
        cleanup();
        if (actor.isRemoved()) return;
        actor.setItemInHand(MAIN, main);
        actor.setItemInHand(OFF, off);
        actor.getInventory().setItem(26, arrows);
        actor.setGameMode(mode);
        if (!battle) patch.toVanillaMode(true);
        actor.connection.teleport(home.x, home.y, home.z, yaw, pitch);
    }

    private void prepare(int id, Trial test) throws Exception {
        var level = actor.serverLevel();
        actor.setGameMode(GameType.SURVIVAL);
        actor.setHealth(actor.getMaxHealth());
        actor.connection.teleport(
                .5, 85, -1.5, 0, Boolean.getBoolean("aif.trailTest") ? 22 : test.pitch());
        actor.setDeltaMovement(Vec3.ZERO);
        actor.setSprinting(false);
        actor.setShiftKeyDown(false);
        actor.getFoodData().setFoodLevel(20);
        var witness = actor.getServer().getPlayerList().getPlayerByName("AifWitness");
        if (witness != null) {
            witness.setGameMode(GameType.CREATIVE);
            witness.connection.teleport(-6.5, 85, .5, -90, 0);
        }
        String path = test.path();
        // A floating one-block arena has no supporting layer for the native vortex.
        BlockPos support = new BlockPos(0, 83, 2);
        if (id == 13 && level.isEmptyBlock(support))
            footing =
                    level.setBlockAndUpdate(
                            support,
                            net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var item =
                new ItemStack(
                        BuiltInRegistries.ITEM.get(
                                ResourceLocation.parse(
                                        path.contains(":") ? path : "cataclysm:" + path)));
        if (item.isEmpty()) throw new IllegalStateException(path);
        boolean dual =
                id != 41
                        && (id == 59
                                || id == 84
                                || id == 85
                                || CatSkill.of(item) != null && CatSkill.of(item).paired());
        boolean shield = id == 44 || id == 45;
        actor.setItemInHand(
                MAIN, id == 65 ? ItemStack.EMPTY : shield ? new ItemStack(Items.IRON_SWORD) : item);
        actor.setItemInHand(OFF, dual ? item.copy() : shield || id == 65 ? item : ItemStack.EMPTY);
        actor.getInventory().setItem(26, new ItemStack(Items.ARROW, 64));
        actor.getCooldowns().removeCooldown(item.getItem());
        if (id == 0 || id == 59 || id == 66 || id == 78) {
            var charge =
                    Class.forName("com.machinera.mhera.power.FeItems")
                            .getMethod("charge", ItemStack.class, long.class);
            for (int i = 0; i < 20; i++) charge.invoke(null, item, 100000L);
            actor.gameMode.useItem(actor, level, item, MAIN);
            if (dual) actor.setItemInHand(OFF, item.copy());
            if (id == 66 || id == 78) {
                if (SaberLight.forTrail(item) != SaberLight.NANO || SaberLight.of(item) != null)
                    throw new AssertionError("Nano saber activation or execution type");
                if (id == 78)
                    actor.setItemInHand(
                            OFF,
                            new ItemStack(
                                    BuiltInRegistries.ITEM.get(
                                            ResourceLocation.parse("avera:radiant_copper_sword"))));
            } else if (Boolean.getBoolean("aif.redSaber"))
                actor.setItemInHand(MAIN, redSaber(actor, item));
        }
        if (id == 67 && SaberLight.forTrail(item) != null)
            throw new AssertionError("Unpowered nano saber emitted light");
        if (id == 46 || id == 43) patch.toVanillaMode(true);
        else patch.toEpicFightMode(true);
        victim = EntityType.HUSK.create(level);
        if (id == 10 || id == 12 || id == 13 || id == 5 || id == 45 || id == 44) {
            victim.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
            victim.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        } else victim.setNoAi(true);
        victim.setPersistenceRequired();
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400 + id);
        victim.setHealth(400 + id);
        victim.moveTo(.5, 85, -1.5 + test.range(), 180, 0);
        victim.yHeadRot =
                victim.yBodyRot = victim.yRotO = victim.yHeadRotO = victim.yBodyRotO = 180;
        level.addFreshEntity(victim);
        maxHeld = 0;
        counter = false;
        Fighters.LOG.info(
                "[AIF_STUDIO] start={} {} actor={} target={}",
                id,
                path,
                actor.getId(),
                victim.getId());
    }

    static ItemStack redSaber(ServerPlayer actor, ItemStack blue) {
        var before = blue.copy();
        var red = ProbeEvents.dye(actor, blue, new ItemStack(Items.RED_DYE));
        var restored = ProbeEvents.dye(actor, red, new ItemStack(Items.BLUE_DYE));
        if (!ItemStack.matches(blue, before)
                || !ItemStack.matches(restored, before)
                || SaberLight.of(blue) != SaberLight.BLUE
                || SaberLight.of(red) != SaberLight.RED)
            throw new AssertionError("Quantum saber dye round trip");
        Fighters.LOG.info("[AIF_STUDIO] blue -> red -> blue preserved the original saber");
        return red;
    }

    private void next() throws Exception {
        int id = order[index];
        Trial test = TRIALS[id];
        if (tick == 0) prepare(id, test);
        int t = tick - START;
        if (t == 0 && test.duration() < 0) {
            var hit =
                    new BlockHitResult(
                            new Vec3(.5, 85, -.5), Direction.UP, new BlockPos(0, 84, -1), false);
            actor.gameMode.useItemOn(
                    actor, actor.serverLevel(), actor.getMainHandItem(), MAIN, hit);
        }
        if (test.duration() == 0
                && (t == 0
                        || (id == 0 || id == 59) && (t == 15 || t == 30 || t == 45)
                        || (id == 75 || id == 76 || id == 77 || id == 78) && t == 13
                        || id == 78 && t == 26
                        || id == 70 && (t == 16 || t == 32)
                        || id == 57 && t == 13)) {
            patch.setAttackTarget(victim);
            switch (id) {
                case 69 ->
                        actor.gameMode.useItem(
                                actor, actor.serverLevel(), actor.getMainHandItem(), MAIN);
                case 82, 86 -> patch.playAnimationSynchronized(Animations.SWORD_DASH, 0);
                case 83 -> patch.playAnimationSynchronized(Animations.AXE_AIRSLASH, 0);
                case 84 -> patch.playAnimationSynchronized(Animations.SWORD_DUAL_AIR_SLASH, 0);
                case 85 -> patch.playAnimationSynchronized(Animations.DAGGER_DUAL_AIR_SLASH, 0);
                default -> ProbeEvents.basic(patch);
            }
        }
        if (actor.isUsingItem()) {
            maxHeld = Math.max(maxHeld, actor.getTicksUsingItem());
            if (!counter
                    && maxHeld >= (id == 37 ? 17 : 6)
                    && (id == 30 || id == 31 || id == 33 || id == 37 || id == 44 || id == 45)) {
                actor.invulnerableTime = 0;
                victim.swing(MAIN);
                actor.hurt(actor.damageSources().mobAttack(victim), 4);
                counter = true;
            }
        }
        if (tick++
                < START
                        + Math.max(0, test.duration())
                        + delay
                        + switch (id) {
                            case 0, 59 -> 82;
                            case 13 -> 182;
                            case 1, 3, 47, 55 -> 68;
                            default -> 49;
                        }) return;
        var st = PoiseCombat.state(victim);
        Fighters.LOG.info(
                "[AIF_STUDIO] done={} {} held={} dmg={} poise={} mode={} range={} hp={} effects={}",
                id,
                test.path(),
                maxHeld,
                victim.getMaxHealth() - victim.getHealth(),
                st == null ? 100 : st.current,
                patch.isEpicFightMode(),
                actor.distanceTo(victim),
                actor.getHealth(),
                effects);
        cleanup();
        tick = 0;
        if (++index == order.length) {
            Fighters.LOG.info("[AIF_STUDIO] finished {}", index);
            stop();
        }
    }
}
