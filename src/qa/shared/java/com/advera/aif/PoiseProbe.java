package com.advera.aif;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Temporary isolated world, opt-in test account, dedicated server command. */
final class PoiseProbe {
    private static final boolean RED_SABER = Boolean.getBoolean("aif.redSaber");
    private static final boolean PAIRED_TRIALS = Boolean.getBoolean("aif.pairedTrials");
    private static final boolean SABER_TRIALS =
            PAIRED_TRIALS || Boolean.getBoolean("aif.saberTrials");
    private static final String[][] CASES =
            SABER_TRIALS
                    ? new String[][] {
                        {"quantum", "mhera:quantum_saber", "blue"},
                        {"energy_red", "mhera:quantum_saber", "red"},
                        {"dual_quantum", "mhera:quantum_saber", "red", "blue"},
                        {"dual_quantum", "mhera:quantum_saber", "blue", "red"},
                        {"dual_quantum", "mhera:quantum_saber", "blue", "blue"},
                        {"dual_quantum", "mhera:quantum_saber", "red", "red"},
                        // Lethal on the first and second beats respectively.
                        {"energy_red", "mhera:quantum_saber", "red"},
                        {"dual_quantum", "mhera:quantum_saber", "blue", "red"},
                        {"dual_sword", "minecraft:iron_sword"},
                        {"dual_dagger", "cataclysm:athame"},
                    }
                    : new String[][] {
                        {"sword", "minecraft:iron_sword"},
                        {"dagger", "cataclysm:athame"},
                        {"dual_dagger", "cataclysm:athame"},
                        {"dual_sword", "minecraft:iron_sword"},
                        {"katana", "epicfight:uchigatana"},
                        {"longsword", "epicfight:iron_longsword"},
                        {"spear", "aether:valkyrie_lance"},
                        {"axe", "minecraft:iron_axe"},
                        {"greatsword", "epicfight:iron_greatsword"},
                        {"hammer", "cataclysm:infernal_forge"},
                        {"fist", "minecraft:air"},
                        {"tool", "minecraft:iron_pickaxe"},
                        {RED_SABER ? "energy_red" : "quantum", "mhera:quantum_saber"},
                        {"glass", "twilightforest:glass_sword"}
                    };
    // Saber-only worlds do not require Cataclysm or the Aether.
    private static final int TRIAL_COUNT = SABER_TRIALS && !PAIRED_TRIALS ? 8 : CASES.length;
    private static int elapsed = -1, pass;
    private static boolean testingKnife, testingSound;

    // Test the native item in combat mode. Spawning our own projectile would hide a broken use.
    private static void throwKnife(ServerPlayer player, ServerPlayerPatch patch, int tick) {
        if (tick == 0) {
            player.setGameMode(GameType.SURVIVAL);
            player.connection.teleport(.5, 85, .5, 0, -12);
            patch.toEpicFightMode(true);
            var knife =
                    BuiltInRegistries.ITEM.get(ResourceLocation.parse("aether:lightning_knife"));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(knife));
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
        if (tick != 13) return;
        ItemStack stack = player.getMainHandItem();
        int count = stack.getCount();
        String kind = PoiseWeapon.kind(player);
        var result =
                player.gameMode.useItem(
                        player, player.serverLevel(), stack, InteractionHand.MAIN_HAND);
        var shots =
                player.serverLevel()
                        .getEntitiesOfClass(
                                Projectile.class,
                                player.getBoundingBox().inflate(5),
                                entity ->
                                        entity.getOwner() == player
                                                && BuiltInRegistries.ENTITY_TYPE
                                                        .getKey(entity.getType())
                                                        .equals(
                                                                ResourceLocation.parse(
                                                                        "aether:lightning_knife")));
        int used = count - player.getMainHandItem().getCount();
        var types =
                shots.stream()
                        .map(shot -> BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()))
                        .toList();
        Fighters.LOG.info(
                "[AIF_TRIAL] knife use={} projectiles={} consumed={} execution={}",
                result,
                types,
                used,
                kind);
        if (kind != null || !result.consumesAction() || shots.size() != 1 || used != 1)
            throw new AssertionError("Lightning knife use, projectile, count or execution");
        shots.forEach(Projectile::discard);
        testingKnife = false;
        elapsed = 0;
    }

    private static boolean earlySaberKill() {
        return SABER_TRIALS && (pass == 6 || pass == 7);
    }

    private static Mob victim;
    private static boolean active, guarded;
    private static float first, lastHealth;
    private static int landed;
    private static int good;
    private static long energy, ignitionTick;
    private static final float[] strikes = new float[3];

    private static long combinedEnergy(ServerPlayer player) throws ReflectiveOperationException {
        return stored(player.getMainHandItem())
                + (player.getOffhandItem().isEmpty() ? 0 : stored(player.getOffhandItem()));
    }

    private static long stored(ItemStack stack) throws ReflectiveOperationException {
        return (long)
                Class.forName("com.machinera.mhera.power.FeItems")
                        .getMethod("stored", ItemStack.class)
                        .invoke(null, stack);
    }

    static int begin(MinecraftServer s) {
        if (!Boolean.getBoolean("aif.poiseTest")
                || elapsed >= 0
                || s.getPlayerList().getPlayerByName("AifTester") == null) return 0;
        elapsed = 0;
        testingKnife = PAIRED_TRIALS;
        testingSound = Boolean.getBoolean("aif.saberSoundTest");
        pass = SABER_TRIALS ? 0 : RED_SABER ? 12 : -1;
        good = 0;
        return 1;
    }

    private static void setup(ServerPlayer p, ServerPlayerPatch patch) throws Exception {
        var level = p.serverLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.connection.teleport(.5, 85, .5, pass < 0 ? 0 : -19, 6);
        var witness = level.getServer().getPlayerList().getPlayerByName("AifWitness");
        if (witness != null) {
            witness.setGameMode(GameType.CREATIVE);
            // Film the weapon hand. Leave extra headroom for jumps and the giant.
            if (SABER_TRIALS) witness.connection.teleport(-3.85, 85, 1.51, -91, 7);
            else
                switch (pass) {
                    case 0, 1, 10, 13 -> witness.connection.teleport(-1.92, 85, 2.82, -119, 12);
                    case 4, 7, 11 -> witness.connection.teleport(-2.58, 85, 1.88, -100, 8);
                    case 8 -> witness.connection.teleport(8.5, 86.25, -.8, 58, -12);
                    case 9 -> witness.connection.teleport(4.35, 85, -.8, 58, 5);
                    default -> witness.connection.teleport(3.88, 85, -.63, 58, 9);
                }
        }
        p.setHealth(p.getMaxHealth());
        if (victim != null) victim.discard();
        String[] sample = CASES[Math.max(0, pass)];
        String name =
                SABER_TRIALS
                        ? "minecraft:husk"
                        : pass == 8
                                ? "twilightforest:giant_miner"
                                : pass == 6 ? "twilightforest:minotaur" : "minecraft:husk";
        victim =
                (Mob) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(name)).create(level);
        victim.setNoAi(true);
        victim.setPersistenceRequired();
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
        victim.setHealth(!earlySaberKill() ? 300 : pass == 6 ? 10 : 30);
        place();
        level.addFreshEntity(victim);
        ItemStack stack =
                new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(sample[1])));
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        p.setItemInHand(
                InteractionHand.OFF_HAND,
                sample[0].startsWith("dual_") ? stack.copy() : ItemStack.EMPTY);
        if (ExecutionBeats.quantum(sample[0])) {
            var energy = Class.forName("com.machinera.mhera.power.FeItems");
            var charge = energy.getMethod("charge", ItemStack.class, long.class);
            for (int i = 0; i < 20; i++) charge.invoke(null, stack, 100000L);
            p.gameMode.useItem(p, level, stack, InteractionHand.MAIN_HAND);
            if (SABER_TRIALS && sample.length == 4)
                p.setItemInHand(
                        InteractionHand.OFF_HAND,
                        sample[3].equals("red") ? CatStudioProbe.redSaber(p, stack) : stack.copy());
            if (SABER_TRIALS ? sample[2].equals("red") : RED_SABER)
                p.setItemInHand(InteractionHand.MAIN_HAND, CatStudioProbe.redSaber(p, stack));
            Fighters.LOG.info(
                    "[AIF_TRIAL] saber={} main={} off={}",
                    pass,
                    SaberLight.of(p.getMainHandItem()),
                    SaberLight.of(p.getOffhandItem()));
        }
        patch.toEpicFightMode(true);
        active = false;
        guarded = false;
    }

    private static void place() {
        victim.moveTo(pass < 0 ? .62 : 1.19, 85, !SABER_TRIALS && pass == 8 ? 3.8 : 2.08, 175, 0);
        victim.setDeltaMovement(Vec3.ZERO);
        victim.yRotO = 175;
        victim.setYRot(175);
        victim.yBodyRot = 175;
        victim.yBodyRotO = 175;
        victim.yHeadRot = 175;
        victim.yHeadRotO = 175;
    }

    static void tick(MinecraftServer s) {
        if (elapsed < 0) return;
        ServerPlayer p = s.getPlayerList().getPlayerByName("AifTester");
        if (p == null) {
            elapsed = -1;
            return;
        }
        try {
            var patch = EpicFightCapabilities.getEntityPatch(p, ServerPlayerPatch.class);
            int t = elapsed++;
            if (testingSound) {
                if (SaberSoundProbe.frame(p, patch, t)) {
                    testingSound = false;
                    elapsed = 0;
                }
                return;
            }
            if (testingKnife) {
                throwKnife(p, patch, t);
                return;
            }
            if (t == 0) setup(p, patch);
            if (pass < 0) {
                if (t == 10) {
                    for (String id :
                            new String[] {
                                "minecraft:wither",
                                "minecraft:ender_dragon",
                                "aether:sun_spirit",
                                "cataclysm:ignis",
                                "twilightforest:naga"
                            }) {
                        var boss = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id));
                        if (boss != null
                                && boss.create(p.serverLevel()) instanceof Mob m
                                && PoiseTargets.eligible(m, p)) throw new AssertionError(id);
                    }
                    Fighters.LOG.info("[AIF_TRIAL] excluded 5 bosses");
                }
                if (t >= 25 && t <= 90 && (t - 25) % 13 == 0) {
                    // Real clients apply the combo's forward step. Keep this calibration
                    // target in front of the new position, never warp the player back mid-combo.
                    place();
                    victim.moveTo(p.getX() + .12, 85, p.getZ() + 1.58, 175, 0);
                    patch.setAttackTarget(victim);
                    ProbeEvents.basic(patch);
                }
                if (t >= 34 && t <= 99 && (t - 34) % 13 == 0) {
                    var st = PoiseCombat.state(victim);
                    int swing = (t - 34) / 13;
                    int[] expected = {86, 68, 30, 16, 0, 0};
                    if (st == null
                            || st.current != expected[swing]
                            || PoiseCombat.held(p) != (swing == 5))
                        throw new AssertionError(
                                "combo "
                                        + (swing + 1)
                                        + " at player="
                                        + p.position()
                                        + " target="
                                        + victim.position());
                    Fighters.LOG.info(
                            "[AIF_TRIAL] swing={} remaining={} health={} mode={} grounded={} execution={}",
                            (t - 34) / 13 + 1,
                            st == null ? -1 : st.current,
                            victim.getHealth(),
                            patch.isEpicFightMode(),
                            p.onGround(),
                            PoiseCombat.held(p));
                }
                if (t == 123) {
                    pass = 0;
                    elapsed = 0;
                }
                return;
            }
            String kind = CASES[pass][0];
            if (t == 6 && !kind.equals("glass"))
                PoiseCombat.reduce(victim, p, !SABER_TRIALS && pass == 8 ? 82 : 32);
            if (t == 21 && !kind.equals("glass")) PoiseCombat.reduce(victim, p, 300);
            if (t == 32) {
                patch.setAttackTarget(victim);
                first = lastHealth = victim.getHealth();
                landed = 0;
                java.util.Arrays.fill(strikes, 0);
                if (ExecutionBeats.quantum(kind)) {
                    energy = combinedEnergy(p);
                    ignitionTick = p.level().getGameTime();
                }
                ProbeEvents.basic(patch);
                active =
                        PoiseCombat.held(p)
                                && ExecutionMotions.playing(p)
                                && PoiseWeapon.kind(p) != null
                                && PoiseWeapon.kind(p).equals(kind);
            }
            if (t == 36) {
                float hp = p.getHealth();
                p.invulnerableTime = 0;
                guarded = !p.hurt(p.damageSources().generic(), 5) && p.getHealth() == hp;
            }
            if (kind.equals("glass")
                    && t == 32 + ExecutionMotions.hitTick(kind) - 1
                    && (p.getMainHandItem().isEmpty()
                            || victim.getHealth() != first
                            || !PoiseCombat.held(p)))
                throw new AssertionError("Glass shattered before the snap");
            if (earlySaberKill()
                    && t == 32 + ExecutionBeats.forWeapon(kind).contacts().get(pass - 6).tick() + 7
                    && PoiseCombat.held(p))
                throw new AssertionError("Lethal saber cut kept the lock");
            if (t > 32 && victim.getHealth() < lastHealth) {
                if (ExecutionBeats.quantum(kind) && landed < strikes.length)
                    strikes[landed] = lastHealth - victim.getHealth();
                landed++;
                lastHealth = victim.getHealth();
            }
            if (t == 32 + ExecutionMotions.duration(kind) + 5) {
                boolean early = earlySaberKill();
                int contacts = early ? pass - 5 : ExecutionBeats.forWeapon(kind).contacts().size();
                int wear =
                        p.getMainHandItem().getDamageValue() + p.getOffhandItem().getDamageValue();
                Fighters.LOG.info(
                        "[AIF_TRIAL] kind={} contacts={}/{} wear={}", kind, landed, contacts, wear);
                var st = PoiseCombat.state(victim);
                float executionDamage = first - victim.getHealth();
                boolean success =
                        active
                                && guarded
                                && !PoiseCombat.held(p)
                                && victim.getHealth() < first
                                && landed == contacts
                                && (!kind.endsWith("sword") || wear == 1)
                                && (early
                                        ? !victim.isAlive()
                                        : kind.equals("glass")
                                                ? p.getMainHandItem().isEmpty()
                                                : st != null && st.spent && st.current == 0);
                if (ExecutionBeats.quantum(kind)) {
                    long used = energy - combinedEnergy(p);
                    long idle =
                            (p.level().getGameTime() / 16 - ignitionTick / 16)
                                    * 256
                                    * (kind.equals("dual_quantum") ? 2 : 1);
                    Fighters.LOG.info(
                            "[AIF_TRIAL] energy used={} idle={} strike={}",
                            used,
                            idle,
                            used - idle);
                    success &= used - idle == 1600 && wear == 0;
                    Fighters.LOG.info(
                            "[AIF_TRIAL] saber strikes={}", java.util.Arrays.toString(strikes));
                    if (!early) {
                        float total = executionDamage;
                        for (int i = 0; i < strikes.length; i++) {
                            float fraction =
                                    ExecutionBeats.forWeapon(kind).contacts().get(i).percent()
                                            / 100f;
                            success &= Math.abs(strikes[i] - total * fraction) < .01f;
                        }
                    }
                    if (SABER_TRIALS && pass == 0) {
                        long prior = combinedEnergy(p);
                        victim.invulnerableTime = 0;
                        p.attack(victim);
                        long ordinary = prior - combinedEnergy(p);
                        Fighters.LOG.info("[AIF_TRIAL] normal strike FE={}", ordinary);
                        success &= ordinary == 1600;
                    }
                }
                if (success) good++;
                Fighters.LOG.info(
                        "[AIF_TRIAL] kind={} actual={} active={} immune={} damage={} released={} spent={} success={}",
                        kind,
                        PoiseWeapon.kind(p),
                        active,
                        guarded,
                        executionDamage,
                        !PoiseCombat.held(p),
                        st != null && st.spent,
                        success);
                if ((!SABER_TRIALS && RED_SABER) || ++pass >= TRIAL_COUNT) {
                    victim.discard();
                    victim = null;
                    elapsed = -1;
                    Fighters.LOG.info(
                            "[AIF_TRIAL] finished {}/{}",
                            good,
                            !SABER_TRIALS && RED_SABER ? 1 : TRIAL_COUNT);
                } else elapsed = 0;
            }
        } catch (Throwable ex) {
            elapsed = -1;
            Fighters.LOG.error("[AIF_TRIAL] failed stage {}", pass, ex);
        }
    }
}
