package com.advera.aif;

import java.lang.reflect.Method;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Deterministic native actions on an isolated flat test lane. Never included in a distribution. */
final class BossAttackProbe {
    private static BossAttackProbe current;
    private static final int[] ORDER = {10, 11, 3, 31, 32, 33, 34, 20, 23};
    private final ServerPlayer p;
    private final GameType mode;
    private final Vec3 start;
    private final float yaw, pitch, health, absorb;
    private final boolean invincible;
    private final ItemStack hand;
    private Mob m;
    private int number, t, id, passed, failed;
    private Goal thunder, teleport;
    private final Set<Integer> clawImpacts = new LinkedHashSet<>();
    private net.minecraft.world.entity.ai.goal.WrappedGoal slam;
    private float before;
    private final Set<Integer> seen = new TreeSet<>();
    private final Set<Entity> shots = new HashSet<>();
    private final Set<UUID> thunderShots = new HashSet<>();

    private BossAttackProbe(ServerPlayer player) {
        p = player;
        start = p.position();
        mode = p.gameMode.getGameModeForPlayer();
        yaw = p.getYRot();
        pitch = p.getXRot();
        health = p.getHealth();
        absorb = p.getAbsorptionAmount();
        invincible = p.isInvulnerable();
        hand = p.getMainHandItem().copy();
    }

    static int begin(MinecraftServer s) {
        var p = s.getPlayerList().getPlayerByName("AifTester");
        if (!Boolean.getBoolean("aif.poiseTest") || current != null || p == null || !p.isAlive())
            return 0;
        current = new BossAttackProbe(p);
        Fighters.LOG.info("[AIF_ART] started");
        return 1;
    }

    static void tick(MinecraftServer s) {
        if (current == null) return;
        if (current.p.getServer() != s || current.p.isRemoved()) {
            cancel();
            return;
        }
        try {
            current.step();
        } catch (Exception ex) {
            Fighters.LOG.error("[AIF_ART] abort boss=" + current.id + " tick=" + current.t, ex);
            cancel();
        }
    }

    static void cancel() {
        var r = current;
        current = null;
        if (r == null) return;
        r.clean();
        var player = r.p;
        if (!player.isRemoved()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, r.hand);
            player.setInvulnerable(r.invincible);
            player.setHealth(r.health);
            player.setAbsorptionAmount(r.absorb);
            player.setGameMode(r.mode);
            player.clearFire();
            player.connection.teleport(r.start.x, r.start.y, r.start.z, r.yaw, r.pitch);
        }
    }

    private void clean() {
        if (m != null) m.discard();
        for (var shot : shots) if (!shot.isRemoved()) shot.discard();
        shots.clear();
        seen.clear();
        thunderShots.clear();
        thunder = teleport = null;
        clawImpacts.clear();
        m = null;
    }

    private void check(boolean ok, String label) {
        if (ok) passed++;
        else failed++;
        Fighters.LOG.info(
                "[AIF_ART] {} boss={} t={} {} hp={} cues={}",
                ok ? "pass" : "FAIL",
                id,
                t,
                label,
                p.getHealth(),
                seen);
    }

    private void set(String name, Class<?> type, Object arg) throws Exception {
        m.getClass().getMethod(name, type).invoke(m, arg);
    }

    private void pose(String name) throws Exception {
        Object action = Objects.requireNonNull(BossAccess.get(m, name), name);
        set("setAnimationTick", int.class, 0);
        for (Method method : m.getClass().getMethods())
            if (method.getName().equals("setAnimation")
                    && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isInstance(action)) {
                method.invoke(m, action);
                return;
            }
        throw new NoSuchMethodException(name);
    }

    private void stand(double z) {
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(.5, 85, z, 0, id >= 31 ? -12 : 0);
    }

    private void spawn() throws Exception {
        id = ORDER[number];
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(id != 10);
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.invulnerableTime = 0;
        p.setAbsorptionAmount(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        stand(id >= 31 && id <= 33 ? -4.5 : -1.54);
        var witness = p.getServer().getPlayerList().getPlayerByName("AifWitness");
        if (witness != null) {
            witness.setGameMode(GameType.SPECTATOR);
            witness.connection.teleport(-6, 86, .5, -90, 3);
        }
        var type =
                BuiltInRegistries.ENTITY_TYPE
                        .getOptional(ResourceLocation.parse(BossArenaProbe.TYPES[id]))
                        .orElseThrow();
        m = (Mob) type.create(p.serverLevel());
        m.setNoAi(true);
        m.setPersistenceRequired();
        m.setNoGravity(true);
        if (id >= 31 && id <= 33) {
            set("setAgeInDays", int.class, 82);
            if (BossAccess.get(m, "getVariant") instanceof String)
                set("setVariant", String.class, id == 31 ? "red" : id == 32 ? "blue" : "electric");
        }
        if (id == 3)
            slam =
                    m.goalSelector.getAvailableGoals().stream()
                            .filter(
                                    g ->
                                            g.getGoal()
                                                    .getClass()
                                                    .getSimpleName()
                                                    .equals("GroundAttackGoal"))
                            .findFirst()
                            .orElseThrow();
        if (id == 10) {
            set("setReady", boolean.class, true);
            for (var g : m.goalSelector.getAvailableGoals())
                if (g.getGoal().getClass().getSimpleName().equals("ThunderCrystalAttackGoal"))
                    thunder = g.getGoal();
            for (var g : m.goalSelector.getAvailableGoals())
                if (g.getGoal().getClass().getSimpleName().equals("ValkyrieTeleportGoal"))
                    teleport = g.getGoal();
            if (thunder == null || teleport == null)
                throw new IllegalStateException("missing native queen goal");
        }
        if (id == 10 || id == 11) set("setBossFight", boolean.class, true);
        if (id == 20) set("setIsAwaken", boolean.class, true);
        double z = id >= 31 && id <= 33 ? 5.75 : id == 11 ? 3.5 : id == 10 ? .5 : 1.75;
        m.moveTo(.5, id == 11 ? 85.74 : 85, z, 180, 0);
        m.yBodyRot = m.yHeadRot = m.yBodyRotO = m.yHeadRotO = m.yRotO = 180;
        m.setTarget(p);
        p.serverLevel().addFreshEntity(m);
        BossBattle.watch(m, p);
        Fighters.LOG.info("[AIF_ART] spawn={} mob={}", id, m.getId());
    }

    private void queen() throws Exception {
        if (t == 22 || t == 49 || t == 113) {
            m.setTarget(p);
            stand(-1.54);
            p.invulnerableTime = 0;
            before = p.getHealth();
            m.swing(InteractionHand.MAIN_HAND);
            boolean struck = m.doHurtTarget(p);
            check(
                    !struck && p.getHealth() == before && BossAction.key(m) == AetherMoves.CUT,
                    "windup instead of immediate damage");
        }
        if (t == 24) {
            var timer = teleport.getClass().getDeclaredField("teleportTimer");
            timer.setAccessible(true);
            timer.setInt(teleport, 450);
            Vec3 old = m.position();
            teleport.tick();
            check(
                    timer.getInt(teleport) == 450
                            && m.position().equals(old)
                            && BossAction.key(m) == AetherMoves.CUT,
                    "periodic teleport stays due during cut");
        }
        if (t == 40) check(!AetherMoves.deferTeleport(m), "release teleport after recovery");
        if (t == 27) check(p.getHealth() == before, "unhurt through tick 5");
        if (t == 29) check(p.getHealth() < before, "native contact at tick 6");
        if (t == 51) {
            stand(-5.05);
            var field = thunder.getClass().getDeclaredField("attackTime");
            field.setAccessible(true);
            int nearRelease = BossAccess.num(thunder, "attackInterval") - 1;
            field.setInt(thunder, nearRelease);
            thunder.tick();
            check(
                    field.getInt(thunder) == nearRelease && BossAction.key(m) == AetherMoves.CUT,
                    "thunder cannot replace committed cut");
        }
        if (t == 57) check(p.getHealth() == before, "step away avoids damage");
        if (t == 65) {
            p.setHealth(p.getMaxHealth());
            var field = thunder.getClass().getDeclaredField("attackTime");
            field.setAccessible(true);
            field.setInt(thunder, BossAccess.num(thunder, "attackInterval") - 24);
        }
        if (t >= 65 && t <= 93 && (t < 76 || t >= 79)) thunder.tick();
        if (t == 79) {
            check(
                    BossAccess.num(thunder, "attackInterval")
                                    - BossAccess.num(thunder, "attackTime")
                            == 14,
                    "interrupted spell regains the full warning");
        }
        if (t == 83)
            check(
                    BossAction.key(m) == AetherMoves.THUNDER && thunderShots.isEmpty(),
                    "precast before actual projectile");
        if (t == 92) check(thunderShots.isEmpty(), "interrupted cast does not release early");
        if (t == 97) check(thunderShots.size() == 1, "one native thunder projectile");
        if (t == 106) {
            p.setHealth(p.getMaxHealth());
            p.clearFire();
        }
        if (t == 115) BossBattle.bonus(m, p, 1, 0);
        if (t == 121)
            check(
                    BossAction.key(m) == 0 && p.getHealth() == before,
                    "break cancels pending contact");
    }

    private void step() throws Exception {
        if (t == 0) spawn();
        if (m.isAlive() && id >= 31 && id <= 33) {
            m.setTarget(p);
            var move = m.getClass().getField("groundAttack");
            for (Object type : move.getType().getEnumConstants()) {
                if (((Enum<?>) type).name().equals("BITE")) {
                    move.set(m, type);
                    break;
                }
            }
            m.getClass().getField("usingGroundAttack").setBoolean(m, true);
        }
        for (Entity e : p.serverLevel().getEntities(m, m.getBoundingBox().inflate(30))) {
            if (e instanceof Projectile shot && shot.getOwner() == m) {
                shots.add(e);
                if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains("thunder"))
                    thunderShots.add(e.getUUID());
            }
        }
        if (BossAction.key(m) != 0) seen.add(BossAction.key(m));
        if (id == 23 && BossAction.key(m) == HuntMoves.QUAKE)
            clawImpacts.add(BossAction.variant(m));
        int last =
                switch (id) {
                    case 10 -> 130;
                    case 11 -> 84;
                    case 3 -> 103;
                    case 23 -> 94;
                    case 31 -> 126;
                    case 32, 33 -> 84;
                    default -> 72;
                };
        if (id == 10) queen();
        if (id == 11) {
            if (t == 10 || t == 40 || t == 70)
                check(
                        BossAction.key(m) == (t == 40 ? AetherMoves.ICE : AetherMoves.FIRE),
                        "elemental windup");
        }
        if (id == 3) {
            if (t == 18) {
                var goal = slam.getGoal();
                var target = goal.getClass().getDeclaredField("attackTarget");
                target.setAccessible(true);
                target.set(goal, p);
                slam.start();
                var ticks = goal.getClass().getDeclaredField("attackTick");
                ticks.setAccessible(true);
                ticks.setInt(goal, 24);
            }
            if (t >= 20 && t <= 68 && t % 2 == 0) slam.tick();
            if (t == 38)
                check(BossAction.key(m) == ForestMoves.QUAKE, "slam telegraph before contact");
            if (t == 40) BossBattle.bonus(m, p, 0, BossBattle.maximum(m) + 1);
            if (t == 58)
                check(
                        BossBattle.current(m) == 0
                                && !BossBattle.open(m)
                                && BossAction.key(m) == ForestMoves.QUAKE,
                        "pending break retains native windup");
            if (t == 69) slam.stop();
            if (t == 70)
                check(
                        !BossBattle.open(m)
                                && BossAction.key(m) == ForestMoves.QUAKE
                                && BossAction.variant(m) == 1,
                        "pending slam keeps its hoof contact");
            if (t == 80)
                check(
                        BossBattle.open(m) && BossAction.key(m) == 0,
                        "full break follows the ground contact");
        }
        if (t == 26) {
            switch (id) {
                case 31 -> pose("ANIMATION_BITE");
                case 32 -> pose("ANIMATION_FIRECHARGE");
                case 33 -> pose("ANIMATION_TAILWHACK");
                case 34 -> pose("ANIMATION_STOMP");
                case 20 -> pose("ANIMATION_EARTHQUAKE");
                case 23 -> pose("CRAB_SMASH_THREE");
            }
        }
        if (t == 67 && id == 31) pose("ANIMATION_WINGBLAST");
        if (++t < last) return;
        switch (id) {
            case 10 -> check(seen.containsAll(List.of(4, 6)), "queen sword and cast");
            case 11 -> check(seen.containsAll(List.of(10, 11)), "fire and ice alternate");
            case 3 -> check(seen.contains(ForestMoves.QUAKE), "ground slam");
            case 31 -> check(seen.containsAll(List.of(50, 52)), "bite and wing attack");
            case 32 -> check(seen.contains(53), "frost charge");
            case 33 -> check(seen.contains(51), "lightning tail");
            case 34 -> check(seen.contains(HuntMoves.STOMP), "cyclops stomp");
            case 20 -> check(seen.contains(HuntMoves.QUAKE), "native earthquake");
            case 23 ->
                    check(
                            List.copyOf(clawImpacts).equals(List.of(2, 3, 4)),
                            "all three native claw impacts in order");
        }
        clean();
        t = 0;
        if (++number == ORDER.length) {
            Fighters.LOG.info("[AIF_ART] finished passed={} failed={}", passed, failed);
            cancel();
        }
    }
}
