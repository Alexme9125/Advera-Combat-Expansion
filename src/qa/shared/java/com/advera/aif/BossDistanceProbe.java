package com.advera.aif;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Opt-in Aether range checks on the disposable AifTester lane. */
final class BossDistanceProbe {
    private enum Trial {
        NEAR,
        MIDDLE,
        DODGE,
        CLOSE_IN,
        RELOCATE,
        COUNTER,
        FAR,
        WALL,
        HEIGHT,
        STAGGER,
        RESET
    }

    private static BossDistanceProbe active;

    private record Return(
            ServerPlayer p,
            GameType mode,
            Vec3 position,
            Vec3 motion,
            float yaw,
            float pitch,
            boolean invulnerable,
            float hp,
            float absorb,
            int immunity) {
        Return(ServerPlayer p) {
            this(
                    p,
                    p.gameMode.getGameModeForPlayer(),
                    p.position(),
                    p.getDeltaMovement(),
                    p.getYRot(),
                    p.getXRot(),
                    p.isInvulnerable(),
                    p.getHealth(),
                    p.getAbsorptionAmount(),
                    p.invulnerableTime);
        }

        void restore(ServerLevel level) {
            if (p.isRemoved()) return;
            p.setGameMode(mode);
            p.setInvulnerable(invulnerable);
            if (!p.isAlive() || p.level() != level) return;
            p.connection.teleport(position.x, position.y, position.z, yaw, pitch);
            p.setDeltaMovement(motion);
            p.setHealth(hp);
            p.setAbsorptionAmount(absorb);
            p.invulnerableTime = immunity;
        }
    }

    private final Return actor, viewer;
    private final ServerPlayer p;
    private final ServerLevel level;
    private final List<BlockPos> floor = new ArrayList<>(), wall = new ArrayList<>();
    private int index, tick = -1, started, hits, firstHit, passed, failed;
    private boolean cancelled;
    private Mob queen;
    private float hp;
    private double range;
    private Trial trial;

    private BossDistanceProbe(ServerPlayer player, ServerPlayer witness) {
        actor = new Return(player);
        p = player;
        level = p.serverLevel();
        viewer = witness == null || witness.level() != level ? null : new Return(witness);
    }

    static int begin(MinecraftServer s) {
        ServerPlayer p = s.getPlayerList().getPlayerByName("AifTester");
        if (!Boolean.getBoolean("aif.poiseTest")
                || active != null
                || p == null
                || !p.isAlive()
                || p.isPassenger()
                || PoiseCombat.held(p)) return 0;
        active = new BossDistanceProbe(p, s.getPlayerList().getPlayerByName("AifWitness"));
        Fighters.LOG.info("[AIF_DISTANCE] started witness={}", active.viewer != null);
        return 1;
    }

    static void tick(MinecraftServer s) {
        var test = active;
        if (test == null) return;
        try {
            if (test.p.getServer() != s
                    || test.p.level() != test.level
                    || test.p.isRemoved()
                    || !test.p.isAlive()) throw new IllegalStateException("tester unavailable");
            test.advance();
        } catch (Throwable ex) {
            Fighters.LOG.error("[AIF_DISTANCE] abort trial={} tick={}", test.trial, test.tick, ex);
            cancel();
        }
    }

    static void cancel() {
        var test = active;
        active = null;
        if (test == null) return;
        test.clean();
        test.remove(test.floor);
        test.actor.restore(test.level);
        if (test.viewer != null) test.viewer.restore(test.level);
    }

    private void remove(List<BlockPos> blocks) {
        for (var pos : blocks)
            if (level.getBlockState(pos).is(Blocks.BEDROCK))
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        blocks.clear();
    }

    private void solid(List<BlockPos> blocks, BlockPos pos) {
        if (!level.getBlockState(pos).isAir()) return;
        if (!level.setBlockAndUpdate(pos, Blocks.BEDROCK.defaultBlockState()))
            throw new IllegalStateException("obstructed lane");
        blocks.add(pos);
    }

    private void clean() {
        if (queen != null) queen.discard();
        queen = null;
        remove(wall);
    }

    private void stand(double x) {
        p.connection.teleport(x, 85, .5f, 0, 0);
        p.setDeltaMovement(Vec3.ZERO);
    }

    private void setup() throws Exception {
        trial = Trial.values()[index];
        started = firstHit = -1;
        hits = 0;
        cancelled = false;
        if (index == 0) {
            for (int x = -2; x <= 3; x++)
                for (int z = -2; z <= 11; z++) solid(floor, new BlockPos(x, 84, z));
            if (viewer != null) {
                viewer.p.setGameMode(GameType.SPECTATOR);
                viewer.p.connection.teleport(-5.5, 86, 2.5f, -90, 2);
            }
        }
        p.setGameMode(GameType.SURVIVAL);
        p.setInvulnerable(false);
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        p.setAbsorptionAmount(0);
        hp = p.getHealth();
        stand(.5);
        range =
                switch (trial) {
                    case NEAR -> 2.04;
                    case COUNTER -> 3.28;
                    case FAR -> 9.0;
                    default -> 4.5;
                };
        if (trial == Trial.WALL)
            for (int x = -1; x <= 1; x++)
                for (int y = 85; y <= 87; y++) solid(wall, new BlockPos(x, y, 2));
        if (trial == Trial.HEIGHT)
            for (int y = 85; y <= 86; y++) solid(wall, new BlockPos(0, y, 5));
        var type =
                BuiltInRegistries.ENTITY_TYPE
                        .getOptional(ResourceLocation.parse("aether:valkyrie_queen"))
                        .orElseThrow();
        queen = (Mob) type.create(level);
        queen.setNoAi(true);
        queen.setPersistenceRequired();
        queen.moveTo(.5, trial == Trial.HEIGHT ? 87 : 85, .5 + range, 180, 0);
        queen.setOnGround(true);
        queen.yBodyRot = queen.yHeadRot = queen.yBodyRotO = queen.yHeadRotO = queen.yRotO = 180;
        queen.getClass().getMethod("setReady", boolean.class).invoke(queen, true);
        queen.getClass().getMethod("setBossFight", boolean.class).invoke(queen, true);
        queen.setTarget(p);
        if (!level.addFreshEntity(queen)) throw new IllegalStateException("cannot spawn queen");
        BossBattle.watch(queen, p);
        Fighters.LOG.info("[AIF_DISTANCE] trial={} queen={} range={}", trial, queen.getId(), range);
    }

    private void check(boolean ok, String label) {
        if (ok) passed++;
        else failed++;
        Fighters.LOG.info(
                "[AIF_DISTANCE] {} trial={} t={} {} key={} start={} hits={} first={} hp={}"
                        + " queen={}",
                ok ? "pass" : "FAIL",
                trial,
                tick,
                label,
                BossAction.key(queen),
                started,
                hits,
                firstHit,
                p.getHealth(),
                queen.position());
    }

    private void counter() {
        var sky = BossRealm.of(queen).sky;
        var source = p.damageSources().playerAttack(p);
        if (tick == 12) {
            queen.setTarget(p);
            sky.queenHit(queen, p, source);
            sky.queenHit(queen, p, source);
            queen.setNoAi(false);
        }
        if (started < 0 && sky.stance(queen) == 2) {
            double old = queen.getHealth();
            queen.setNoAi(true);
            queen.hurt(source, 1);
            started = tick;
            range = queen.getZ();
            check(
                    queen.getHealth() == old && BossAction.key(queen) == AetherMoves.RIPOSTE,
                    "front strike intercepted");
        }
        if (started < 0) {
            if (tick > 48) {
                check(false, "no live guard");
                next();
            }
            return;
        }
        int age = tick - started;
        if (age == 5)
            check(
                    p.getHealth() == hp && range - queen.getZ() > .45 && range - queen.getZ() < .54,
                    "counter step completed before damage");
        if (age == 8) {
            check(
                    p.getHealth() < hp && p.getLastHurtByMob() == queen,
                    "counter lands only after the step");
            next();
        }
    }

    private void advance() throws Exception {
        if (++tick == 0) {
            setup();
            return;
        }
        if (trial == Trial.COUNTER) {
            if (tick >= 12) counter();
            return;
        }
        if (tick == 12) {
            queen.setTarget(p);
            if (trial == Trial.MIDDLE || trial == Trial.FAR) queen.setNoAi(false);
            else {
                boolean immediate = queen.doHurtTarget(p);
                check(!immediate && p.getHealth() == hp, "no immediate damage");
            }
        }
        if (tick < 12) return;
        int key = BossAction.key(queen);
        if (started < 0 && (key == AetherMoves.CUT || key == AetherMoves.THRUST)) {
            started = tick;
            check(
                    key == (trial == Trial.NEAR ? AetherMoves.CUT : AetherMoves.THRUST),
                    "selected by range");
            if (trial == Trial.MIDDLE)
                check(
                        !queen.isNoAi()
                                && queen.goalSelector.getAvailableGoals().stream()
                                        .anyMatch(
                                                g ->
                                                        g.isRunning()
                                                                && g.getGoal()
                                                                        instanceof AetherQueenGoal),
                        "AI initiated thrust");
        }
        int age = tick - started;
        if (p.getHealth() < hp - .001f) {
            hits++;
            // The two end-of-tick listeners can observe the loss one poll apart.
            if (firstHit < 0 && p.getLastHurtByMob() == queen)
                firstHit = age - (p.tickCount - p.getLastHurtByMobTimestamp());
            p.invulnerableTime = 0;
        }
        hp = p.getHealth();
        if (trial == Trial.FAR || trial == Trial.WALL || trial == Trial.HEIGHT) {
            if (tick == (trial == Trial.FAR ? 16 : 29)) {
                check(started < 0 && hits == 0, "no blind or out-of-range strike");
                next();
            }
            return;
        }
        if (started < 0) {
            if (tick > 33) {
                check(false, "attack timeout");
                next();
            }
            return;
        }
        if (age == 4) {
            if (trial == Trial.DODGE) stand(2.8);
            if (trial == Trial.RELOCATE) queen.setPos(.5, 85, queen.getZ() + 4);
            if (trial == Trial.CLOSE_IN) {
                p.setDeltaMovement(Vec3.ZERO);
                p.connection.teleport(.5, 85, queen.getZ() - 1.85, 0, 0);
            }
            if (trial == Trial.STAGGER) BossBattle.bonus(queen, p, .36f, 0);
            if (trial == Trial.RESET) {
                queen.setTarget(null);
                queen.getClass().getMethod("setBossFight", boolean.class).invoke(queen, false);
            }
        }
        if (age == 6 && (trial == Trial.STAGGER || trial == Trial.RESET)) {
            cancelled =
                    key == 0
                            && (trial == Trial.RESET
                                    ? !BossBattle.active(queen)
                                    : BossBattle.held(queen));
            check(cancelled, "interrupted windup");
        }
        if (age == 7 && trial == Trial.RELOCATE)
            check(key == 0, "external displacement cancels the old lane");
        int impact = trial == Trial.NEAR ? 6 : 13;
        if (age == impact - 1) {
            check(hits == 0, "safe during telegraph");
            if (trial == Trial.CLOSE_IN)
                check(
                        Math.abs(5 - queen.getZ() - .48) < .03
                                && Math.abs(BossAction.variant(queen) - 48) <= 3,
                        "shortened step updates client stride without restarting attack");
            if (trial == Trial.MIDDLE)
                check(
                        queen.position().subtract(p.position()).horizontalDistance() < 2.48,
                        "within sword reach before contact");
        }
        if (age == impact + 7) {
            if (trial == Trial.NEAR || trial == Trial.MIDDLE || trial == Trial.CLOSE_IN) {
                check(hits == 1 && firstHit == impact, "one native hit at impact");
                if (trial == Trial.MIDDLE) check(queen.getZ() < 3.5, "physical travel");
            } else check(hits == 0, "dodge or interruption avoids damage");
            next();
        }
    }

    private void next() {
        clean();
        index++;
        tick = -1;
        if (index == Trial.values().length) {
            cancel();
            Fighters.LOG.info(
                    "[AIF_DISTANCE] finished checks={} failures={}", passed + failed, failed);
        }
    }
}
